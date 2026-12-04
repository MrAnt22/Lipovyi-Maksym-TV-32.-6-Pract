package com.example.batterystorage.rgr.data.remote

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

/** Пакет телеметрії для вивантаження на сервер моніторингу. */
data class TelemetryBatchDto(
    @SerializedName("siteId") val siteId: String,
    @SerializedName("sentAt") val sentAt: Long,
    @SerializedName("points") val points: List<TelemetryPointDto>
)

data class TelemetryPointDto(
    @SerializedName("unit") val unitId: Int,
    @SerializedName("ts") val timestamp: Long,
    @SerializedName("soc") val soc: Double,
    @SerializedName("u") val voltage: Double,
    @SerializedName("i") val current: Double,
    @SerializedName("p") val powerKw: Double,
    @SerializedName("t") val temperature: Double
)

/** Відповідь сервера на POST: ідентифікатор створеного ресурсу. */
data class UploadResponseDto(@SerializedName("id") val id: Int?)

/**
 * REST-інтерфейс сервера моніторингу. У прототипі як сервер використано тестовий
 * REST API JSONPlaceholder: ресурс /posts приймає довільне JSON-тіло і відповідає
 * 201 Created з полем id, чого досить для перевірки протоколу вивантаження.
 */
interface EssApiService {
    @POST("posts")
    suspend fun uploadTelemetry(@Body batch: TelemetryBatchDto): UploadResponseDto
}

object EssApi {
    const val DEFAULT_BASE_URL = "https://jsonplaceholder.typicode.com/"

    fun create(baseUrl: String = DEFAULT_BASE_URL, client: OkHttpClient = defaultClient()): EssApiService =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(EssApiService::class.java)

    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
}
