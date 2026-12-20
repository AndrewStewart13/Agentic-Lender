
package ie.almobile.data

import ie.almobile.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

interface MessagingService {

    @GET("api/loans/{loanId}/messages")
    suspend fun getMessages(
        @Path("loanId") loanId: String,
        @Header("Authorization") authorization: String
    ): MessagesResponse

    @POST("api/loans/{loanId}/messages")
    suspend fun sendMessage(
        @Path("loanId") loanId: String,
        @Body request: SendMessageRequest,
        @Header("Authorization") authorization: String
    ): MessageResponse
}

object MessagingApi {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun create(): MessagingService =
        Retrofit.Builder()
            .baseUrl(BuildConfig.AL_CORE_API_BASE_URL)
            .addConverterFactory(
                MoshiConverterFactory.create(moshi)
            )
            .build()
            .create(MessagingService::class.java)
}
