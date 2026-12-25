package com.sf12.telstrapp

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sf12.telstrapp.data.PaginationRequest
import com.sf12.telstrapp.data.PayphoneApi
import com.sf12.telstrapp.data.PayphoneDatabase
import com.sf12.telstrapp.data.PayphoneEntity
import com.sf12.telstrapp.data.PayphoneSearchRequest
import com.sf12.telstrapp.data.SearchPoint
import com.sf12.telstrapp.data.phoneSearchDigits
import com.sf12.telstrapp.data.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class PayphoneUiState(
    val results: List<PayphoneEntity> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val lastUpdated: String? = null,
    val searchLabel: String? = null,
    val hasMore: Boolean = false,
    val cachedCount: Int = 0,
    val isPhoneSearch: Boolean = false
)

class PayphoneViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = PayphoneDatabase.getInstance(application).payphoneDao()
    private val service = PayphoneApi.service

    private val _state = MutableStateFlow(PayphoneUiState())
    val state: StateFlow<PayphoneUiState> = _state.asStateFlow()

    private var activePoint: SearchPoint? = null
    private var activeRadius = 10_000
    private var nextOffset = 0

    init {
        refreshCachedCount()
    }

    private fun refreshCachedCount() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { dao.count() }
            _state.update { it.copy(cachedCount = count) }
        }
    }

    fun searchLocation(query: String, radiusMeters: Int) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            _state.update { it.copy(error = "Enter a suburb, postcode, street address or coordinates.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, results = emptyList(), hasMore = false) }
            try {
                val point = resolveSearchPoint(cleanQuery)
                    ?: throw IllegalArgumentException("Couldn't find that location. Try a suburb, postcode or coordinates.")
                activePoint = point
                activeRadius = radiusMeters
                nextOffset = 0
                fetchPage(append = false, label = cleanQuery)
            } catch (error: Exception) {
                _state.update { it.copy(isLoading = false, error = error.message ?: "Location search failed.") }
            }
        }
    }

    fun searchCurrentLocation(radiusMeters: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, results = emptyList(), hasMore = false) }
            try {
                val point = currentLocationPoint()
                    ?: throw IllegalStateException("No recent location is available. Turn on Location and try again.")
                activePoint = point
                activeRadius = radiusMeters
                nextOffset = 0
                fetchPage(append = false, label = "Current location")
            } catch (error: Exception) {
                _state.update { it.copy(isLoading = false, error = error.message ?: "Current-location search failed.") }
            }
        }
    }

    fun searchPhoneNumber(query: String) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            _state.update { it.copy(error = "Enter a phone number, address or cabinet ID.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, isPhoneSearch = true, hasMore = false) }
            try {
                val digits = cleanQuery.phoneSearchDigits()
                val found = withContext(Dispatchers.IO) { dao.search(digits, cleanQuery) }
                val cachedCount = withContext(Dispatchers.IO) { dao.count() }
                _state.update {
                    it.copy(
                        results = found,
                        isLoading = false,
                        error = if (found.isEmpty()) "No matching payphones in the local cache. Search by location first to collect records." else null,
                        searchLabel = "Local lookup: $cleanQuery",
                        cachedCount = cachedCount,
                        lastUpdated = null
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(isLoading = false, error = error.message ?: "Local lookup failed.") }
            }
        }
    }

    fun loadMore() {
        if (_state.value.isLoading || !_state.value.hasMore || activePoint == null) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            fetchPage(append = true, label = _state.value.searchLabel ?: "Nearby")
        }
    }

    private suspend fun fetchPage(append: Boolean, label: String) {
        val point = activePoint ?: throw IllegalStateException("Choose a location first.")
        val offset = if (append) nextOffset else 0
        try {
            val response = withContext(Dispatchers.IO) {
                service.listPayphones(
                    PayphoneSearchRequest(
                        point = point,
                        radius = activeRadius,
                        pagination = PaginationRequest(size = 50, from = offset)
                    )
                )
            }
            val features = response.results?.features.orEmpty()
            val entities = features.map { it.toEntity(response.checkServiceInfoDate.orEmpty()) }
            withContext(Dispatchers.IO) {
                if (entities.isNotEmpty()) dao.upsertAll(entities)
            }
            val pageCount = response.pagination?.count ?: entities.size
            nextOffset = offset + pageCount
            val total = response.pagination?.total
            val more = entities.isNotEmpty() && (total?.let { nextOffset < it } ?: (pageCount >= 50))
            val merged = if (append) _state.value.results + entities else entities
            val cachedCount = withContext(Dispatchers.IO) { dao.count() }
            _state.update {
                it.copy(
                    results = merged.distinctBy { row -> row.cabinetId to row.fnn },
                    isLoading = false,
                    error = null,
                    lastUpdated = response.checkServiceInfoDate,
                    searchLabel = label,
                    hasMore = more,
                    cachedCount = cachedCount,
                    isPhoneSearch = false
                )
            }
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    isLoading = false,
                    error = error.message ?: "Telstra's payphone service could not be reached."
                )
            }
        }
    }

    private suspend fun resolveSearchPoint(query: String): SearchPoint? {
        val parts = query.split(",").map { it.trim() }
        if (parts.size == 2) {
            val lat = parts[0].toDoubleOrNull()
            val lon = parts[1].toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                return SearchPoint(lat, lon)
            }
        }
        return withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            Geocoder(getApplication<Application>(), Locale.getDefault())
                .getFromLocationName(query, 1)
                ?.firstOrNull()
                ?.let { SearchPoint(it.latitude, it.longitude) }
        }
    }

    @Suppress("MissingPermission")
    private suspend fun currentLocationPoint(): SearchPoint? {
        val app = getApplication<Application>()
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) throw SecurityException("Location permission is required.")

        val manager = app.getSystemService(Application.LOCATION_SERVICE) as LocationManager
        val lastKnown = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).firstNotNullOfOrNull { provider ->
            runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull()
        }
        val location = lastKnown ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        ) {
            suspendCancellableCoroutine<Location?> { continuation ->
                manager.getCurrentLocation(
                    LocationManager.NETWORK_PROVIDER,
                    null,
                    app.mainExecutor
                ) { result ->
                    if (continuation.isActive) continuation.resume(result)
                }
            }
        } else null

        return location?.let { SearchPoint(it.latitude, it.longitude) }
    }
}
