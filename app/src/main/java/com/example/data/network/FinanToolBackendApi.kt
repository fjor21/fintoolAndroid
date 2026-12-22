package com.example.data.network

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import java.net.URI
import java.util.concurrent.TimeUnit

const val HEADER_AUTHORIZATION = "Authorization"
const val HEADER_APP_CHECK = "X-Firebase-AppCheck"
const val HEADER_IDEMPOTENCY_KEY = "Idempotency-Key"

enum class BackendEnvironment {
    UNCONFIGURED,
    STAGING,
    PRODUCTION;

    companion object {
        fun fromRaw(raw: String?): BackendEnvironment = when (raw?.trim()?.uppercase()) {
            "STAGING" -> STAGING
            "PRODUCTION", "PROD" -> PRODUCTION
            else -> UNCONFIGURED
        }
    }
}

/**
 * Environment-driven backend URL configuration.
 * Never embeds a hardcoded/invented Cloud Run URL or client-side API key.
 */
data class BackendEnvironmentConfig(
    val baseUrl: String,
    val environment: BackendEnvironment = BackendEnvironment.UNCONFIGURED,
) {
    val isConfigured: Boolean
        get() = BackendApiFactory.isValidHttpsBaseUrl(baseUrl)

    companion object {
        fun fromBuildConfig(): BackendEnvironmentConfig {
            val rawUrl = BuildConfig.FINANTOOL_API_BASE_URL.trim()
            val env = BackendEnvironment.fromRaw(BuildConfig.FINANTOOL_ENVIRONMENT)
            return BackendEnvironmentConfig(
                baseUrl = rawUrl,
                environment = if (BackendApiFactory.isValidHttpsBaseUrl(rawUrl)) env else BackendEnvironment.UNCONFIGURED,
            )
        }
    }
}

// --- DTOs (Moshi codegen) ---

@JsonClass(generateAdapter = true)
data class BackendHealthResponse(
    val status: String = "",
    val version: String? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantUsageResponse(
    val planTier: String = "FREE",
    val usedToday: Int = 0,
    val dailyLimit: Int = 5,
    val remainingToday: Int = 0,
    val resetsAtUtc: String = "",
    val cooldownSeconds: Int = 0,
    val aiEnabled: Boolean = false,
    val consentGranted: Boolean? = null,
    val consentVersion: String? = null,
    val emailVerified: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantConsentRequest(
    val granted: Boolean,
    val consentVersion: String,
)

@JsonClass(generateAdapter = true)
data class AssistantConsentResponse(
    val granted: Boolean = false,
    val consentVersion: String? = null,
    val updatedAtUtc: String? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantHistoryTurnDto(
    val role: String, // "user" or "model"
    val content: String,
)

@JsonClass(generateAdapter = true)
data class AssistantCategorySummaryDto(
    val categoryCode: String,
    val amountEur: Double,
)

@JsonClass(generateAdapter = true)
data class AssistantGoalSummaryDto(
    val goalType: String,
    val savedEur: Double,
    val targetEur: Double,
    val monthlyContributionEur: Double,
)

@JsonClass(generateAdapter = true)
data class AssistantMortgageSummaryDto(
    val region: String,
    val propertyPriceEur: Double,
    val annualInterestPct: Double,
    val durationYears: Int,
    val rateType: String,
    val monthlyPaymentEur: Double,
    val debtToIncomePct: Double,
)

/**
 * Strictly minimized financial context payload sent to the backend.
 * Deliberately excludes email, displayName, userId, merchant titles, personal notes, and custom labels.
 */
@JsonClass(generateAdapter = true)
data class AssistantFinancialContextDto(
    val monthKey: String,
    val region: String,
    val monthlyNetIncomeEur: Double,
    val baselineIncomeEur: Double,
    val additionalIncomeEur: Double,
    val monthlyExpensesEur: Double,
    val availableSavingsEur: Double,
    val savingsRatePct: Double,
    val topCategories: List<AssistantCategorySummaryDto> = emptyList(),
    val goalsSummary: List<AssistantGoalSummaryDto> = emptyList(),
    val mortgageScenariosSummary: List<AssistantMortgageSummaryDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AssistantChatRequest(
    val conversationId: String,
    val message: String,
    val contextTag: String,
    val preferredLanguage: String,
    val history: List<AssistantHistoryTurnDto> = emptyList(),
    val financialContext: AssistantFinancialContextDto? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantQuotaDto(
    val planTier: String? = null,
    val usedToday: Int? = null,
    val dailyLimit: Int? = null,
    val remainingToday: Int? = null,
    val resetsAtUtc: String? = null,
    val cooldownSeconds: Int? = null,
    val aiEnabled: Boolean? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantChatResponse(
    val requestId: String = "",
    val conversationId: String = "",
    val reply: String = "",
    val model: String? = null,
    val quota: AssistantQuotaDto? = null,
)

@JsonClass(generateAdapter = true)
data class AssistantApiErrorBody(
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    val retryAfterSeconds: Int? = null,
)

// --- Google Play Billing DTOs (Sprint 4B-2) ---

@JsonClass(generateAdapter = true)
data class PlayVerifyPurchaseRequest(
    val purchaseToken: String,
    val productId: String,
    val basePlanId: String,
)

/**
 * Authoritative billing status returned by:
 * - `POST /api/v1/billing/google-play/verify`
 * - `GET  /api/v1/billing/status`
 *
 * Fields are optional/defaulted to tolerate minor backend evolution while keeping server truth authoritative.
 * Never store or treat client booleans as authority over this response.
 */
@JsonClass(generateAdapter = true)
data class PlayBillingStatusResponse(
    val planTier: String = "FREE",
    val isPremium: Boolean? = null,
    val status: String? = null,
    val subscriptionState: String? = null,
    val productId: String? = null,
    val basePlanId: String? = null,
    val autoRenewing: Boolean? = null,
    val expiryTime: String? = null,
    val expiryTimeMillis: Long? = null,
    val acknowledged: Boolean? = null,
    val aiDailyLimit: Int? = null,
    val environment: String? = null,
)

// --- Retrofit Contract ---

interface FinanToolBackendApi {
    @GET("health")
    suspend fun checkHealth(
        @Header(HEADER_AUTHORIZATION) bearerToken: String? = null,
    ): BackendHealthResponse

    @GET("api/v1/assistant/usage")
    suspend fun getAssistantUsage(
        @Header(HEADER_AUTHORIZATION) bearerToken: String,
        @Header(HEADER_APP_CHECK) appCheckToken: String? = null,
    ): Response<AssistantUsageResponse>

    @POST("api/v1/assistant/consent")
    suspend fun updateAssistantConsent(
        @Header(HEADER_AUTHORIZATION) bearerToken: String,
        @Header(HEADER_APP_CHECK) appCheckToken: String? = null,
        @Body request: AssistantConsentRequest,
    ): Response<AssistantConsentResponse>

    @POST("api/v1/assistant/chat")
    suspend fun sendAssistantChat(
        @Header(HEADER_AUTHORIZATION) bearerToken: String,
        @Header(HEADER_APP_CHECK) appCheckToken: String? = null,
        @Header(HEADER_IDEMPOTENCY_KEY) idempotencyKey: String,
        @Body request: AssistantChatRequest,
    ): Response<AssistantChatResponse>

    @POST("api/v1/billing/google-play/verify")
    suspend fun verifyGooglePlayPurchase(
        @Header(HEADER_AUTHORIZATION) bearerToken: String,
        @Header(HEADER_APP_CHECK) appCheckToken: String? = null,
        @Body request: PlayVerifyPurchaseRequest,
    ): Response<PlayBillingStatusResponse>

    @GET("api/v1/billing/status")
    suspend fun getBillingStatus(
        @Header(HEADER_AUTHORIZATION) bearerToken: String,
        @Header(HEADER_APP_CHECK) appCheckToken: String? = null,
    ): Response<PlayBillingStatusResponse>
}

sealed interface BackendConnectionStatus {
    data object NotConfigured : BackendConnectionStatus
    data object Checking : BackendConnectionStatus
    data class Connected(val statusText: String) : BackendConnectionStatus
    data class Error(val message: String) : BackendConnectionStatus
}

object BackendApiFactory {

    /** Validates that [baseUrl] is a well-formed HTTPS URL with a non-blank host. */
    fun isValidHttpsBaseUrl(baseUrl: String): Boolean {
        val trimmed = baseUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    private fun buildLoggingInterceptor(): HttpLoggingInterceptor = HttpLoggingInterceptor().apply {
        // Never log bodies or sensitive auth headers in any build variant.
        level = if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor.Level.BASIC
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
        redactHeader(HEADER_AUTHORIZATION)
        redactHeader(HEADER_APP_CHECK)
        redactHeader("Cookie")
    }

    private fun buildOkHttpClient(readTimeoutSeconds: Long = 60L): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false) // Prevent duplicate POST /chat billing before idempotency check
            .addInterceptor(buildLoggingInterceptor())
            .build()

    fun create(baseUrl: String): FinanToolBackendApi? {
        val trimmed = baseUrl.trim()
        if (!isValidHttpsBaseUrl(trimmed)) return null
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"

        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(buildOkHttpClient())
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(FinanToolBackendApi::class.java)
    }

    /**
     * Strictly for local JVM unit tests backed by MockWebServer (`http://127.0.0.1` / `localhost`).
     * Never used in production builds.
     */
    internal fun createForTesting(
        baseUrl: String,
        readTimeoutSeconds: Long = 5L,
    ): FinanToolBackendApi {
        val uri = URI(baseUrl.trim())
        require(uri.host == "localhost" || uri.host == "127.0.0.1" || uri.scheme.equals("https", ignoreCase = true)) {
            "Test backend URL must use localhost, 127.0.0.1, or https"
        }
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(buildOkHttpClient(readTimeoutSeconds = readTimeoutSeconds))
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(FinanToolBackendApi::class.java)
    }
}
