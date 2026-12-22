package com.example.data.network

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header

/**
 * Retrofit adapter contract prepared for reusing the existing FinanTool Express / Cloud Run backend
 * (repository `fjor21/finantool`) once its verified base URL and route contract are supplied.
 *
 * This client does NOT fabricate responses or pretend to be connected when unconfigured.
 */
@JsonClass(generateAdapter = true)
data class BackendHealthResponse(
    val status: String = "",
    val version: String? = null,
)

interface FinanToolBackendApi {
    @GET("health")
    suspend fun checkHealth(
        @Header("Authorization") bearerToken: String? = null,
    ): BackendHealthResponse
}

sealed interface BackendConnectionStatus {
    data object NotConfigured : BackendConnectionStatus
    data object Checking : BackendConnectionStatus
    data class Connected(val statusText: String) : BackendConnectionStatus
    data class Error(val message: String) : BackendConnectionStatus
}

object BackendApiFactory {
    fun create(baseUrl: String): FinanToolBackendApi? {
        val trimmed = baseUrl.trim()
        if (trimmed.isBlank() || (!trimmed.startsWith("https://") && !trimmed.startsWith("http://"))) {
            return null
        }
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(FinanToolBackendApi::class.java)
    }
}
