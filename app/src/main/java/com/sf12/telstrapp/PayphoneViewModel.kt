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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

private data class ScanArea(val label: String, val lat: Double, val lon: Double)

/**
 * Regional scan anchors in every Australian state and territory.
 * Each anchor queries a 20 km radius. This is a useful national collection
 * pass, not a guarantee that every remote or unlisted payphone is covered.
 */
private val AUSTRALIAN_SCAN_AREAS = listOf(
    // New South Wales and ACT
    ScanArea("Sydney CBD, NSW", -33.8688, 151.2093),
    ScanArea("Parramatta, NSW", -33.8150, 151.0010),
    ScanArea("Liverpool, NSW", -33.9200, 150.9250),
    ScanArea("Penrith, NSW", -33.7510, 150.6940),
    ScanArea("Chatswood, NSW", -33.7969, 151.1830),
    ScanArea("Campbelltown, NSW", -34.0640, 150.8140),
    ScanArea("Gosford, NSW", -33.4250, 151.3420),
    ScanArea("Newcastle, NSW", -32.9283, 151.7817),
    ScanArea("Wollongong, NSW", -34.4278, 150.8931),
    ScanArea("Bathurst, NSW", -33.4190, 149.5800),
    ScanArea("Orange, NSW", -33.2830, 149.1000),
    ScanArea("Dubbo, NSW", -32.2569, 148.6011),
    ScanArea("Wagga Wagga, NSW", -35.1080, 147.3590),
    ScanArea("Albury, NSW", -36.0737, 146.9135),
    ScanArea("Tamworth, NSW", -31.0927, 150.9320),
    ScanArea("Armidale, NSW", -30.5130, 151.6670),
    ScanArea("Coffs Harbour, NSW", -30.2960, 153.1140),
    ScanArea("Port Macquarie, NSW", -31.4330, 152.9080),
    ScanArea("Taree, NSW", -31.9110, 152.4630),
    ScanArea("Nowra, NSW", -34.8760, 150.6000),
    ScanArea("Goulburn, NSW", -34.7550, 149.7170),
    ScanArea("Griffith, NSW", -34.2810, 146.0360),
    ScanArea("Broken Hill, NSW", -31.9560, 141.4670),
    ScanArea("Moree, NSW", -29.4620, 149.8410),
    ScanArea("Canberra, ACT", -35.2809, 149.1300),

    // Victoria
    ScanArea("Melbourne CBD, VIC", -37.8136, 144.9631),
    ScanArea("Dandenong, VIC", -37.9870, 145.2150),
    ScanArea("Frankston, VIC", -38.1440, 145.1230),
    ScanArea("Ringwood, VIC", -37.8150, 145.2290),
    ScanArea("Geelong, VIC", -38.1499, 144.3617),
    ScanArea("Ballarat, VIC", -37.5622, 143.8503),
    ScanArea("Bendigo, VIC", -36.7570, 144.2794),
    ScanArea("Shepparton, VIC", -36.3833, 145.4000),
    ScanArea("Mildura, VIC", -34.1850, 142.1620),
    ScanArea("Warrnambool, VIC", -38.3830, 142.4830),
    ScanArea("Traralgon, VIC", -38.1950, 146.5400),
    ScanArea("Wodonga, VIC", -36.1210, 146.8880),
    ScanArea("Horsham, VIC", -36.7120, 142.1990),
    ScanArea("Bairnsdale, VIC", -37.8230, 147.6300),

    // Queensland
    ScanArea("Brisbane CBD, QLD", -27.4698, 153.0251),
    ScanArea("Ipswich, QLD", -27.6140, 152.7600),
    ScanArea("Logan, QLD", -27.6390, 153.1090),
    ScanArea("Gold Coast, QLD", -28.0167, 153.4000),
    ScanArea("Sunshine Coast, QLD", -26.6500, 153.0667),
    ScanArea("Gympie, QLD", -26.1900, 152.6650),
    ScanArea("Toowoomba, QLD", -27.5598, 151.9507),
    ScanArea("Bundaberg, QLD", -24.8661, 152.3509),
    ScanArea("Hervey Bay, QLD", -25.2880, 152.8400),
    ScanArea("Rockhampton, QLD", -23.3780, 150.5100),
    ScanArea("Gladstone, QLD", -23.8420, 151.2550),
    ScanArea("Mackay, QLD", -21.1411, 149.1861),
    ScanArea("Townsville, QLD", -19.2589, 146.8169),
    ScanArea("Cairns, QLD", -16.9186, 145.7781),
    ScanArea("Mount Isa, QLD", -20.7250, 139.4920),
    ScanArea("Roma, QLD", -26.5730, 148.7870),
    ScanArea("Emerald, QLD", -23.5260, 148.1610),
    ScanArea("Longreach, QLD", -23.4420, 144.2490),

    // South Australia
    ScanArea("Adelaide CBD, SA", -34.9285, 138.6007),
    ScanArea("Mount Gambier, SA", -37.8318, 140.7792),
    ScanArea("Whyalla, SA", -33.0320, 137.5640),
    ScanArea("Port Augusta, SA", -32.4900, 137.7650),
    ScanArea("Port Lincoln, SA", -34.7280, 135.8580),
    ScanArea("Murray Bridge, SA", -35.1190, 139.2730),
    ScanArea("Berri, SA", -34.2810, 140.6000),

    // Western Australia
    ScanArea("Perth CBD, WA", -31.9505, 115.8605),
    ScanArea("Joondalup, WA", -31.7440, 115.7670),
    ScanArea("Fremantle, WA", -32.0560, 115.7430),
    ScanArea("Rockingham, WA", -32.2760, 115.7300),
    ScanArea("Mandurah, WA", -32.5260, 115.7210),
    ScanArea("Bunbury, WA", -33.3271, 115.6414),
    ScanArea("Busselton, WA", -33.6530, 115.3460),
    ScanArea("Albany, WA", -35.0275, 117.8840),
    ScanArea("Geraldton, WA", -28.7783, 114.6145),
    ScanArea("Kalgoorlie, WA", -30.7480, 121.4660),
    ScanArea("Broome, WA", -17.9610, 122.2360),
    ScanArea("Karratha, WA", -20.7370, 116.8470),
    ScanArea("Port Hedland, WA", -20.3100, 118.6060),

    // Tasmania and Northern Territory
    ScanArea("Hobart, TAS", -42.8821, 147.3272),
    ScanArea("Launceston, TAS", -41.4332, 147.1449),
    ScanArea("Devonport, TAS", -41.1785, 146.3517),
    ScanArea("Burnie, TAS", -41.0520, 145.9060),
    ScanArea("Queenstown, TAS", -42.0800, 145.5560),
    ScanArea("Darwin, NT", -12.4634, 130.8456),
    ScanArea("Palmerston, NT", -12.4860, 130.9840),
    ScanArea("Katherine, NT", -14.4650, 132.2630),
    ScanArea("Tennant Creek, NT", -19.6550, 134.1890),
    ScanArea("Alice Springs, NT", -23.6980, 133.8807),
    ScanArea("Nhulunbuy, NT", -12.1810, 136.7780)
)

data class PayphoneUiState(
    val results: List<PayphoneEntity> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val lastUpdated: String? = null,
    val searchLabel: String? = null,
    val hasMore: Boolean = false,
    val cachedCount: Int = 0,
    val isPhoneSearch: Boolean = false,
    val scanIsRunning: Boolean = false,
    val scanCompletedAreas: Int = 0,
    val scanTotalAreas: Int = AUSTRALIAN_SCAN_AREAS.size,
    val scanArea: String? = null,
    val scanMessage: String? = null
)

class PayphoneViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = PayphoneDatabase.getInstance(application).payphoneDao()
    private val service = PayphoneApi.service
    private val scanPreferences = application.getSharedPreferences("directory_scan", 0)

    private val _state = MutableStateFlow(
        PayphoneUiState(
            scanCompletedAreas = scanPreferences.getInt("next_area_index", 0)
                .coerceIn(0, AUSTRALIAN_SCAN_AREAS.size)
        )
    )
    val state: StateFlow<PayphoneUiState> = _state.asStateFlow()

    private var activePoint: SearchPoint? = null
    private var activeRadius = 10_000
    private var nextOffset = 0
    private var nationalScanJob: Job? = null

    init {
        refreshCachedCount()
    }

    private fun refreshCachedCount() {
        viewModelScope.launch {
            val count = withContext(Dispatchers.IO) { dao.count() }
            _state.update { it.copy(cachedCount = count) }
        }
    }

    /** Scan 20 km circles around major cities and regional centres. */
    fun startNationwideScan() {
        if (nationalScanJob?.isActive == true) return

        val savedIndex = scanPreferences.getInt("next_area_index", 0)
            .coerceIn(0, AUSTRALIAN_SCAN_AREAS.size)
        val startIndex = if (savedIndex >= AUSTRALIAN_SCAN_AREAS.size) {
            scanPreferences.edit().putInt("next_area_index", 0).apply()
            0
        } else savedIndex

        _state.update {
            it.copy(
                scanIsRunning = true,
                scanCompletedAreas = startIndex,
                scanArea = null,
                scanMessage = if (startIndex == 0) {
                    "Starting the regional scan. Existing directory entries will be kept."
                } else {
                    "Resuming from the last completed area."
                }
            )
        }

        nationalScanJob = viewModelScope.launch {
            try {
                for (index in startIndex until AUSTRALIAN_SCAN_AREAS.size) {
                    val area = AUSTRALIAN_SCAN_AREAS[index]
                    _state.update { it.copy(scanArea = area.label, scanMessage = "Scanning ${area.label}…") }

                    var offset = 0
                    var pages = 0
                    while (true) {
                        val response = withContext(Dispatchers.IO) {
                            service.listPayphones(
                                PayphoneSearchRequest(
                                    point = SearchPoint(area.lat, area.lon),
                                    radius = 20_000,
                                    pagination = PaginationRequest(size = 50, from = offset)
                                )
                            )
                        }

                        val features = response.results?.features.orEmpty()
                        val entities = features
                            .map { it.toEntity(response.checkServiceInfoDate.orEmpty()) }
                            .distinctBy { it.cabinetId }
                        if (entities.isNotEmpty()) {
                            withContext(Dispatchers.IO) { dao.upsertAll(entities) }
                        }

                        val pageCount = response.pagination?.count ?: features.size
                        if (pageCount <= 0) break
                        offset += pageCount
                        pages += 1

                        val total = response.pagination?.total
                        val hasMore = total?.let { offset < it } ?: (pageCount >= 50)
                        if (!hasMore || pageCount < 50 || pages >= 200) break
                        delay(900)
                    }

                    scanPreferences.edit().putInt("next_area_index", index + 1).apply()
                    val count = withContext(Dispatchers.IO) { dao.count() }
                    _state.update {
                        it.copy(
                            scanCompletedAreas = index + 1,
                            cachedCount = count,
                            scanMessage = "Saved ${area.label} · $pages page(s)"
                        )
                    }

                    if (index < AUSTRALIAN_SCAN_AREAS.lastIndex) delay(900)
                }

                val finalCount = withContext(Dispatchers.IO) { dao.count() }
                _state.update {
                    it.copy(
                        scanIsRunning = false,
                        scanArea = null,
                        scanCompletedAreas = AUSTRALIAN_SCAN_AREAS.size,
                        cachedCount = finalCount,
                        scanMessage = "Regional sweep complete. $finalCount unique payphones are saved on this device. Remote and unlisted areas may still be missing."
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        scanIsRunning = false,
                        scanMessage = "Stopped at ${it.scanArea ?: "the current area"}: ${error.message ?: "network error"}. Resume to retry this area."
                    )
                }
            } finally {
                if (_state.value.scanIsRunning) {
                    _state.update { it.copy(scanIsRunning = false) }
                }
            }
        }
    }

    fun pauseNationwideScan() {
        nationalScanJob?.cancel()
        nationalScanJob = null
        _state.update {
            it.copy(
                scanIsRunning = false,
                scanMessage = "Paused. Resume starts again at the current area; saved records are retained."
            )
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
        if (_state.value.isLoading || _state.value.scanIsRunning || !_state.value.hasMore || activePoint == null) return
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
                    results = merged.distinctBy { row -> row.cabinetId },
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
