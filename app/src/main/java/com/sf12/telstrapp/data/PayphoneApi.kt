package com.sf12.telstrapp.data

import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

data class SearchPoint(
    val lat: Double,
    val lon: Double
)

data class PaginationRequest(
    val size: Int = 50,
    @SerializedName("from") val from: Int = 0
)

data class PayphoneSearchRequest(
    val point: SearchPoint,
    val radius: Int,
    val pagination: PaginationRequest = PaginationRequest()
)

data class PayphoneApiResponse(
    val product: String?,
    val description: String?,
    val checkServiceInfoDate: String?,
    val results: PayphoneResults?,
    val pagination: PayphonePagination?,
    val correlationId: String?
)

data class PayphoneResults(
    val view: String?,
    val features: List<PayphoneFeature>?
)

data class PayphonePagination(
    val total: Int?,
    val count: Int?,
    val size: Int?,
    @SerializedName("from") val from: Int?
)

data class PayphoneFeature(
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    val state: String?,
    val postcode: Int?,
    @SerializedName("phone_attributes") val phoneAttributes: String?,
    @SerializedName("cabinet_id") val cabinetId: String?,
    val fnn: String?,
    val cli: String?,
    val type: String?,
    val distance: Int?
)

interface TelstraPayphoneService {
    @Headers(
        "Accept: application/json, text/plain, */*",
        "source: tcom"
    )
    @POST("tcom-ext/v1/geo/payphones/list")
    suspend fun listPayphones(@Body request: PayphoneSearchRequest): PayphoneApiResponse
}

object PayphoneApi {
    private const val BASE_URL = "https://prod.okapi.ogw.evolve.okapi.telstra.com/"

    val service: TelstraPayphoneService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TelstraPayphoneService::class.java)
    }
}
