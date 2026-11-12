package ie.almobile.data

import ie.almobile.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

data class ValuationRequest(
    val county: String,
    val floorAreaSqM: Double,
    val bedrooms: Int,
    val propertyType: String,
    val berRating: String
)
data class ValuationResponse(
    val estimatedValue: Double,
    val currency: String = "EUR",
    val confidence: Double? = null,
    val modelVersion: String? = null
)

interface ValuationService {
    @POST("v1/valuation")
    suspend fun estimate(
        @Body request: ValuationRequest,
        @Header("Authorization") authorization: String
    ): ValuationResponse
}

object ValuationApi {
    fun create(): ValuationService = Retrofit.Builder()
        .baseUrl(BuildConfig.VALUATION_API_BASE_URL)
        .addConverterFactory(MoshiConverterFactory.create())
        .build().create(ValuationService::class.java)
}
