package com.example.data.firebase

import android.util.Log
import com.example.data.ai.AiUsagePolicy
import com.example.data.model.AiChatMessage
import com.example.data.network.AssistantApiErrorBody
import com.example.data.network.AssistantChatRequest
import com.example.data.network.AssistantConsentRequest
import com.example.data.network.AssistantConsentResponse
import com.example.data.network.AssistantFinancialContextDto
import com.example.data.network.AssistantHistoryTurnDto
import com.example.data.network.AssistantQuotaDto
import com.example.data.network.AssistantUsageResponse
import com.example.data.network.BackendApiFactory
import com.example.data.network.BackendEnvironmentConfig
import com.example.data.network.FinanToolBackendApi
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.UUID

private const val TAG = "AiAssistantRepo"

/** Client-side payload guardrails aligned with the FinanTool backend contract. */
object AiPayloadLimits {
    const val MAX_OUTPUT_TOKENS = 1024
    const val MAX_HISTORY_MESSAGES = 10
    const val MAX_HISTORY_MESSAGE_CHARS = 1_500
    const val MAX_USER_PROMPT_CHARS = 2_000
    const val MAX_CONTEXT_SNAPSHOT_CHARS = 3_000

    private val moshi: Moshi by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }
    private val contextAdapter by lazy {
        moshi.adapter(AssistantFinancialContextDto::class.java)
    }

    fun trimHistory(history: List<AiChatMessage>): List<AiChatMessage> =
        history
            .filter { it.content.isNotBlank() }
            .takeLast(MAX_HISTORY_MESSAGES)
            .map { msg ->
                if (msg.content.length > MAX_HISTORY_MESSAGE_CHARS) {
                    msg.copy(content = msg.content.take(MAX_HISTORY_MESSAGE_CHARS))
                } else {
                    msg
                }
            }

    fun trimPrompt(prompt: String): String =
        prompt.trim().take(MAX_USER_PROMPT_CHARS)

    fun trimContext(snapshot: String): String =
        snapshot.trim().take(MAX_CONTEXT_SNAPSHOT_CHARS)

    /** Ensures the serialized JSON financial context never exceeds [MAX_CONTEXT_SNAPSHOT_CHARS]. */
    fun fitFinancialContext(context: AssistantFinancialContextDto?): AssistantFinancialContextDto? {
        if (context == null) return null
        var candidate = context
        if (serializedSize(candidate) <= MAX_CONTEXT_SNAPSHOT_CHARS) return candidate
        candidate = candidate.copy(mortgageScenariosSummary = candidate.mortgageScenariosSummary.take(2))
        if (serializedSize(candidate) <= MAX_CONTEXT_SNAPSHOT_CHARS) return candidate
        candidate = candidate.copy(goalsSummary = candidate.goalsSummary.take(2))
        if (serializedSize(candidate) <= MAX_CONTEXT_SNAPSHOT_CHARS) return candidate
        candidate = candidate.copy(mortgageScenariosSummary = emptyList(), goalsSummary = emptyList())
        if (serializedSize(candidate) <= MAX_CONTEXT_SNAPSHOT_CHARS) return candidate
        candidate = candidate.copy(topCategories = candidate.topCategories.take(2))
        return if (serializedSize(candidate) <= MAX_CONTEXT_SNAPSHOT_CHARS) candidate else null
    }

    fun serializedSize(context: AssistantFinancialContextDto): Int =
        contextAdapter.toJson(context).length

    fun normalizeContextTag(raw: String): String = when (raw.trim().uppercase(Locale.ROOT)) {
        "MORTGAGE" -> "MORTGAGE"
        "BUDGET" -> "BUDGET"
        "SAVINGS" -> "SAVINGS"
        else -> "GENERAL"
    }

    fun normalizeLanguage(raw: String): String =
        if (raw.trim().lowercase(Locale.ROOT).startsWith("en")) "en" else "es"
}

/** Structured domain errors returned by the backend AI repository without leaking sensitive details. */
sealed class AiBackendException(message: String) : Exception(message) {
    data object BackendNotConfigured : AiBackendException("Backend URL not configured")
    data object EmailNotVerified : AiBackendException("Email verification required")
    data object Unauthorized : AiBackendException("Authentication required")
    data object AppCheckFailed : AiBackendException("App Check verification failed")
    data object ConsentRequired : AiBackendException("GDPR consent required")
    data class Forbidden(val code: String?) : AiBackendException("Access forbidden")
    data object ConflictInFlight : AiBackendException("Request already in progress")
    data class QuotaExceeded(val retryAfterSeconds: Int?) : AiBackendException("Daily quota exceeded")
    data class CooldownActive(val retryAfterSeconds: Int?) : AiBackendException("Cooldown active")
    data object ServiceDisabled : AiBackendException("AI service disabled")
    data class BadRequest(val code: String?) : AiBackendException("Invalid request")
    data object EmptyResponse : AiBackendException("Empty assistant response")
    data object Timeout : AiBackendException("Assistant request timed out")
    data object NetworkError : AiBackendException("Network unavailable")
    data class ServerError(val httpCode: Int) : AiBackendException("Server error")

    val isRetryable: Boolean
        get() = this is Timeout || this is NetworkError || this is ConflictInFlight || this is ServerError
}

data class AiChatRequestPayload(
    val conversationId: String,
    val idempotencyKey: String = UUID.randomUUID().toString(),
    val userPrompt: String,
    val contextTag: String = "GENERAL",
    val preferredLanguageCode: String = "es",
    val historyMessages: List<AiChatMessage> = emptyList(),
    val financialContext: AssistantFinancialContextDto? = null,
)

data class AiChatResult(
    val requestId: String,
    val conversationId: String,
    val reply: String,
    val model: String? = null,
    val quota: AssistantQuotaDto? = null,
)

/**
 * Backend-only AI assistant contract.
 * Direct calls from Android to Gemini / Firebase AI Logic have been removed in Sprint 3C.
 */
interface AiChatClient {
    val isConfigured: Boolean
    fun isEmailVerified(): Boolean
    suspend fun fetchUsage(): Result<AssistantUsageResponse>
    suspend fun updateConsent(accepted: Boolean): Result<AssistantConsentResponse>
    suspend fun sendChatMessage(request: AiChatRequestPayload): Result<AiChatResult>
}

/**
 * Retrofit-backed AI assistant repository targeting the FinanTool backend:
 * - `GET  /api/v1/assistant/usage`
 * - `POST /api/v1/assistant/consent`
 * - `POST /api/v1/assistant/chat`
 *
 * Security guarantees:
 * - Zero direct Gemini SDK usage and zero API keys in the APK.
 * - Attaches Firebase ID Token, Firebase App Check Token, and unique `Idempotency-Key` per logical send.
 * - Single forced token refresh retry on HTTP 401 reusing the exact same `Idempotency-Key`.
 * - Never logs prompts, financial context, replies, or tokens.
 */
class AiAssistantRepository(
    private val api: FinanToolBackendApi?,
    private val tokenProvider: AuthTokenProvider,
    private val configured: Boolean,
) : AiChatClient {

    constructor(
        config: BackendEnvironmentConfig = BackendEnvironmentConfig.fromBuildConfig(),
        tokenProvider: AuthTokenProvider = FirebaseAuthTokenProvider(),
    ) : this(
        api = if (config.isConfigured) BackendApiFactory.create(config.baseUrl) else null,
        tokenProvider = tokenProvider,
        configured = config.isConfigured,
    )

    private val errorAdapter by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            .adapter(AssistantApiErrorBody::class.java)
    }

    override val isConfigured: Boolean
        get() = configured && api != null

    override fun isEmailVerified(): Boolean = tokenProvider.isEmailVerified()

    override suspend fun fetchUsage(): Result<AssistantUsageResponse> {
        val service = api ?: return Result.failure(AiBackendException.BackendNotConfigured)
        if (!configured) return Result.failure(AiBackendException.BackendNotConfigured)
        return executeWithAuthRetry { bearer, appCheck ->
            service.getAssistantUsage(
                bearerToken = bearer,
                appCheckToken = appCheck,
            )
        }
    }

    override suspend fun updateConsent(accepted: Boolean): Result<AssistantConsentResponse> {
        val service = api ?: return Result.failure(AiBackendException.BackendNotConfigured)
        if (!configured) return Result.failure(AiBackendException.BackendNotConfigured)
        val body = AssistantConsentRequest(
            accepted = accepted,
            policyVersion = AiUsagePolicy.CONSENT_VERSION,
        )
        return executeWithAuthRetry { bearer, appCheck ->
            service.updateAssistantConsent(
                bearerToken = bearer,
                appCheckToken = appCheck,
                request = body,
            )
        }
    }

    override suspend fun sendChatMessage(request: AiChatRequestPayload): Result<AiChatResult> {
        val service = api ?: return Result.failure(AiBackendException.BackendNotConfigured)
        if (!configured) return Result.failure(AiBackendException.BackendNotConfigured)
        if (!tokenProvider.isEmailVerified()) {
            return Result.failure(AiBackendException.EmailNotVerified)
        }

        val trimmedPrompt = AiPayloadLimits.trimPrompt(request.userPrompt)
        if (trimmedPrompt.isBlank()) {
            return Result.failure(AiBackendException.BadRequest("EMPTY_MESSAGE"))
        }

        val trimmedHistory = AiPayloadLimits.trimHistory(request.historyMessages).map { msg ->
            AssistantHistoryTurnDto(
                role = if (msg.role == "MODEL") "model" else "user",
                content = msg.content,
            )
        }

        val sanitizedContext = AiPayloadLimits.fitFinancialContext(request.financialContext)
        val body = AssistantChatRequest(
            conversationId = request.conversationId.trim().take(64).ifBlank { "default" },
            message = trimmedPrompt,
            contextTag = AiPayloadLimits.normalizeContextTag(request.contextTag),
            preferredLanguage = AiPayloadLimits.normalizeLanguage(request.preferredLanguageCode),
            history = trimmedHistory,
            financialContext = sanitizedContext,
        )

        val responseResult = executeWithAuthRetry { bearer, appCheck ->
            service.sendAssistantChat(
                bearerToken = bearer,
                appCheckToken = appCheck,
                idempotencyKey = request.idempotencyKey,
                request = body,
            )
        }

        return responseResult.mapCatching { resp ->
            val replyText = resp.reply.trim()
            if (replyText.isEmpty()) {
                throw AiBackendException.EmptyResponse
            }
            AiChatResult(
                requestId = resp.requestId,
                conversationId = resp.conversationId.ifBlank { body.conversationId },
                reply = replyText,
                model = resp.model,
                quota = resp.quota,
            )
        }
    }

    private suspend fun <T> executeWithAuthRetry(
        call: suspend (bearerToken: String, appCheckToken: String?) -> Response<T>,
    ): Result<T> {
        return try {
            val firstIdToken = tokenProvider.getIdToken(forceRefresh = false)
                ?: return Result.failure(AiBackendException.Unauthorized)
            val firstAppCheck = tokenProvider.getAppCheckToken(forceRefresh = false)

            var response = call("Bearer $firstIdToken", firstAppCheck)
            if (response.code() == 401) {
                val refreshedIdToken = tokenProvider.getIdToken(forceRefresh = true)
                    ?: return Result.failure(AiBackendException.Unauthorized)
                val refreshedAppCheck = tokenProvider.getAppCheckToken(forceRefresh = true)
                response = call("Bearer $refreshedIdToken", refreshedAppCheck)
            }

            if (response.isSuccessful) {
                val body = response.body()
                    ?: return Result.failure(AiBackendException.EmptyResponse)
                Result.success(body)
            } else {
                Result.failure(mapHttpError(response))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            Log.w(TAG, "Backend assistant request timed out")
            Result.failure(AiBackendException.Timeout)
        } catch (_: IOException) {
            Log.w(TAG, "Backend assistant network error")
            Result.failure(AiBackendException.NetworkError)
        } catch (e: AiBackendException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected backend assistant error: ${e.javaClass.simpleName}")
            Result.failure(AiBackendException.ServerError(500))
        }
    }

    private fun <T> mapHttpError(response: Response<T>): AiBackendException {
        val code = response.code()
        val parsed = try {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { errorAdapter.fromJson(it) }
        } catch (_: Exception) {
            null
        }
        val errCode = (parsed?.code ?: parsed?.error)?.uppercase(Locale.ROOT)
        val retryAfterHeader = response.headers()["Retry-After"]?.trim()?.toIntOrNull()
        val retryAfter = parsed?.retryAfterSeconds ?: retryAfterHeader

        Log.w(TAG, "Backend assistant HTTP error status=$code code=${errCode ?: "UNKNOWN"}")

        return when (code) {
            400 -> AiBackendException.BadRequest(errCode)
            401 -> AiBackendException.Unauthorized
            403 -> when {
                errCode == "EMAIL_NOT_VERIFIED" || errCode == "EMAIL_VERIFICATION_REQUIRED" ->
                    AiBackendException.EmailNotVerified
                errCode == "CONSENT_REQUIRED" || errCode == "GDPR_CONSENT_REQUIRED" ->
                    AiBackendException.ConsentRequired
                errCode?.contains("APP_CHECK") == true ->
                    AiBackendException.AppCheckFailed
                else -> AiBackendException.Forbidden(errCode)
            }
            409 -> AiBackendException.ConflictInFlight
            429 -> if (errCode?.contains("COOLDOWN") == true) {
                AiBackendException.CooldownActive(retryAfter)
            } else {
                AiBackendException.QuotaExceeded(retryAfter)
            }
            503 -> AiBackendException.ServiceDisabled
            in 500..599 -> AiBackendException.ServerError(code)
            else -> AiBackendException.ServerError(code)
        }
    }
}
