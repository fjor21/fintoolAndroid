package com.example.ui

import android.util.Log
import com.example.data.ai.AiConsentStatus
import com.example.data.ai.AiConsentStore
import com.example.data.ai.AiUsagePolicy
import com.example.data.ai.AiUsageSnapshot
import com.example.data.firebase.AiBackendException
import com.example.data.firebase.AiChatClient
import com.example.data.firebase.AiChatRequestPayload
import com.example.data.model.AiChatMessage
import com.example.data.model.PlanTier
import com.example.data.network.AssistantFinancialContextDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

private const val AI_CTRL_TAG = "AiAssistantCtrl"

/** Minimal interface so chat persistence can be substituted in pure JVM unit tests. */
interface AiHistoryPersistence {
    suspend fun saveAiMessage(role: String, content: String, contextTag: String): Result<Unit>
    suspend fun clearAiMessages(messageIds: List<String>): Result<Unit>
}

data class PendingAiAttempt(
    val idempotencyKey: String,
    val conversationId: String,
    val prompt: String,
    val contextTag: String,
    val languageCode: String,
    val userMessagePersisted: Boolean,
)

/**
 * Pure Kotlin state controller for the backend-integrated AI assistant:
 * - Fetches authoritative quota & consent status from `GET /api/v1/assistant/usage`.
 * - Persists GDPR consent transitions through `POST /api/v1/assistant/consent`.
 * - Sends chat turns via `POST /api/v1/assistant/chat` with unique `Idempotency-Key`.
 * - Retries failed retryable requests using the exact same `Idempotency-Key` without duplicating USER messages.
 * - Never falls back to local quota authority or direct client-side Gemini calls.
 */
class AiAssistantController(
    private val aiClient: AiChatClient,
    private val persistence: AiHistoryPersistence,
    private val consentStore: AiConsentStore?,
    private val scope: CoroutineScope,
    private val onEvent: (SnackbarEvent) -> Unit,
    private val uuidFactory: () -> String = { UUID.randomUUID().toString() },
    private val conversationId: String = "primary",
) {
    val isBackendConfigured: Boolean
        get() = aiClient.isConfigured

    private val _streamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val streamState: StateFlow<AiStreamState> = _streamState.asStateFlow()

    private val _usageState = MutableStateFlow(
        if (aiClient.isConfigured) {
            AiUsageSnapshot(
                usedToday = 0,
                dailyLimit = 0,
                remainingTodayOverride = 0,
                planTier = PlanTier.FREE.name,
                aiEnabled = true,
                isAuthoritative = false,
                isLoading = true,
            )
        } else {
            AiUsageSnapshot.unconfigured(PlanTier.FREE)
        }
    )
    val usageState: StateFlow<AiUsageSnapshot> = _usageState.asStateFlow()

    private val _consentState = MutableStateFlow(AiConsentStatus.UNKNOWN)
    val consentState: StateFlow<AiConsentStatus> = _consentState.asStateFlow()

    private val _canRetryLastFailed = MutableStateFlow(false)
    val canRetryLastFailed: StateFlow<Boolean> = _canRetryLastFailed.asStateFlow()

    private var pendingAttempt: PendingAiAttempt? = null

    init {
        scope.launch {
            val cached = try {
                consentStore?.getConsent() ?: AiConsentStatus.UNKNOWN
            } catch (_: Exception) {
                AiConsentStatus.UNKNOWN
            }
            if (_consentState.value == AiConsentStatus.UNKNOWN && cached != AiConsentStatus.UNKNOWN) {
                _consentState.value = cached
            }
            if (aiClient.isConfigured) {
                refreshUsageInternal()
            }
        }
    }

    fun refreshUsage() {
        if (!aiClient.isConfigured) {
            _usageState.value = AiUsageSnapshot.unconfigured()
            return
        }
        scope.launch { refreshUsageInternal() }
    }

    private fun resolveServerConsentStatus(
        accepted: Boolean?,
        policyVersion: String?,
    ): AiConsentStatus = when {
        accepted == false -> AiConsentStatus.DECLINED
        accepted == true && policyVersion?.trim() == AiUsagePolicy.CONSENT_VERSION -> AiConsentStatus.GRANTED
        else -> AiConsentStatus.UNKNOWN
    }

    private suspend fun refreshUsageInternal() {
        _usageState.value = AiUsageSnapshot.loading(_usageState.value)
        aiClient.fetchUsage()
            .onSuccess { resp ->
                _usageState.value = AiUsageSnapshot.fromServer(resp)
                val status = resolveServerConsentStatus(
                    accepted = resp.consent?.accepted,
                    policyVersion = resp.consent?.policyVersion,
                )
                _consentState.value = status
                if (status != AiConsentStatus.GRANTED) {
                    pendingAttempt = null
                    _canRetryLastFailed.value = false
                }
                try {
                    consentStore?.setConsent(status)
                } catch (_: Exception) {
                    // Local cache write failure must not override authoritative server state.
                }
            }
            .onFailure { error ->
                _usageState.value = _usageState.value.copy(isLoading = false)
                if (error is AiBackendException.ServiceDisabled) {
                    _usageState.value = _usageState.value.copy(aiEnabled = false)
                }
                Log.w(AI_CTRL_TAG, "Usage refresh failed: ${error.javaClass.simpleName}")
            }
    }

    fun setConsent(accepted: Boolean) {
        if (!aiClient.isConfigured) {
            _streamState.value = AiStreamState.Error(AiErrorKind.BackendNotConfigured)
            onEvent(SnackbarEvent.AiConsentSyncFailed)
            return
        }
        scope.launch {
            aiClient.updateConsent(accepted)
                .onSuccess { resp ->
                    val serverAccepted = resp.resolvedAccepted
                    if (serverAccepted == null) {
                        Log.w(AI_CTRL_TAG, "Consent update response missing accepted field")
                        _streamState.value = AiStreamState.Error(AiErrorKind.EmptyResponse)
                        onEvent(SnackbarEvent.AiConsentSyncFailed)
                        return@onSuccess
                    }
                    val next = resolveServerConsentStatus(
                        accepted = serverAccepted,
                        policyVersion = resp.resolvedPolicyVersion,
                    )
                    _consentState.value = next
                    try {
                        consentStore?.setConsent(next)
                    } catch (_: Exception) {
                        // Keep server-confirmed state in memory.
                    }
                    if (next != AiConsentStatus.GRANTED) {
                        pendingAttempt = null
                        _canRetryLastFailed.value = false
                    }
                    if (_streamState.value is AiStreamState.Error) {
                        _streamState.value = AiStreamState.Idle
                    }
                    refreshUsageInternal()
                }
                .onFailure { error ->
                    Log.w(AI_CTRL_TAG, "Consent update failed: ${error.javaClass.simpleName}")
                    // Do NOT locally pretend consent acceptance or revocation succeeded on the server.
                    _streamState.value = AiStreamState.Error(mapExceptionToErrorKind(error))
                    onEvent(SnackbarEvent.AiConsentSyncFailed)
                }
        }
    }

    fun sendMessage(
        prompt: String,
        contextTag: String,
        languageCode: String,
        historyMessages: List<AiChatMessage>,
        financialContext: AssistantFinancialContextDto?,
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return
        if (_streamState.value is AiStreamState.Loading || _streamState.value is AiStreamState.Streaming) {
            return
        }

        if (!aiClient.isConfigured) {
            _streamState.value = AiStreamState.Error(AiErrorKind.BackendNotConfigured)
            return
        }

        if (_consentState.value != AiConsentStatus.GRANTED) {
            _streamState.value = AiStreamState.Idle
            onEvent(SnackbarEvent.AiConsentRequired)
            return
        }

        if (!aiClient.isEmailVerified()) {
            _streamState.value = AiStreamState.Error(AiErrorKind.EmailNotVerified)
            return
        }

        val snapshot = _usageState.value
        if (snapshot.isAuthoritative && !snapshot.aiEnabled) {
            _streamState.value = AiStreamState.Error(AiErrorKind.ServiceDisabled)
            return
        }
        if (snapshot.isLimitReached) {
            _streamState.value = AiStreamState.Error(AiErrorKind.LimitReached(snapshot.dailyLimit))
            onEvent(SnackbarEvent.AiLimitReached(snapshot.dailyLimit))
            return
        }

        // Reuse the same idempotency key ONLY via retryLastFailed; new send always creates a fresh UUID.
        val attempt = PendingAiAttempt(
            idempotencyKey = uuidFactory(),
            conversationId = conversationId,
            prompt = cleanPrompt,
            contextTag = contextTag,
            languageCode = languageCode,
            userMessagePersisted = false,
        )
        pendingAttempt = attempt
        _canRetryLastFailed.value = false
        executeAttempt(attempt, historyMessages, financialContext)
    }

    fun retryLastFailed(
        historyMessages: List<AiChatMessage>,
        financialContext: AssistantFinancialContextDto?,
    ) {
        val attempt = pendingAttempt ?: return
        if (_streamState.value is AiStreamState.Loading || _streamState.value is AiStreamState.Streaming) {
            return
        }
        if (_consentState.value != AiConsentStatus.GRANTED) {
            onEvent(SnackbarEvent.AiConsentRequired)
            return
        }
        _canRetryLastFailed.value = false
        executeAttempt(attempt, historyMessages, financialContext)
    }

    private fun executeAttempt(
        initialAttempt: PendingAiAttempt,
        historyMessages: List<AiChatMessage>,
        financialContext: AssistantFinancialContextDto?,
    ) {
        _streamState.value = AiStreamState.Loading
        scope.launch {
            var currentAttempt = initialAttempt
            if (!currentAttempt.userMessagePersisted) {
                persistence.saveAiMessage("USER", currentAttempt.prompt, currentAttempt.contextTag)
                    .onSuccess {
                        currentAttempt = currentAttempt.copy(userMessagePersisted = true)
                        pendingAttempt = currentAttempt
                    }
                    .onFailure {
                        Log.w(AI_CTRL_TAG, "Failed to persist user AI message: ${it.javaClass.simpleName}")
                        onEvent(SnackbarEvent.AiSaveFailed)
                    }
            }

            try {
                val result = aiClient.sendChatMessage(
                    AiChatRequestPayload(
                        conversationId = currentAttempt.conversationId,
                        idempotencyKey = currentAttempt.idempotencyKey,
                        userPrompt = currentAttempt.prompt,
                        contextTag = currentAttempt.contextTag,
                        preferredLanguageCode = currentAttempt.languageCode,
                        historyMessages = historyMessages,
                        financialContext = financialContext,
                    )
                )

                result.onSuccess { reply ->
                    reply.quota?.let { quota ->
                        _usageState.value = AiUsageSnapshot.fromQuotaDto(quota, _usageState.value)
                    }
                    pendingAttempt = null
                    _canRetryLastFailed.value = false

                    persistence.saveAiMessage("MODEL", reply.reply, currentAttempt.contextTag)
                        .onFailure {
                            Log.w(AI_CTRL_TAG, "Failed to persist model AI message: ${it.javaClass.simpleName}")
                            onEvent(SnackbarEvent.AiSaveFailed)
                        }
                    _streamState.value = AiStreamState.Idle
                }.onFailure { error ->
                    val backendError = error as? AiBackendException
                    val errorKind = mapExceptionToErrorKind(error)

                    when (backendError) {
                        is AiBackendException.ConsentRequired -> {
                            _consentState.value = AiConsentStatus.DECLINED
                            try { consentStore?.setConsent(AiConsentStatus.DECLINED) } catch (_: Exception) {}
                        }
                        is AiBackendException.QuotaExceeded -> {
                            _usageState.value = _usageState.value.copy(
                                remainingTodayOverride = 0,
                                isAuthoritative = true,
                            )
                            onEvent(SnackbarEvent.AiLimitReached(_usageState.value.dailyLimit))
                        }
                        is AiBackendException.CooldownActive -> {
                            val sec = (backendError.retryAfterSeconds ?: 3).coerceAtLeast(1)
                            onEvent(SnackbarEvent.AiCooldown(sec))
                        }
                        is AiBackendException.ServiceDisabled -> {
                            _usageState.value = _usageState.value.copy(aiEnabled = false)
                        }
                        else -> Unit
                    }

                    val retryable = backendError?.isRetryable == true
                    if (!retryable) {
                        pendingAttempt = null
                    }
                    _canRetryLastFailed.value = retryable
                    _streamState.value = AiStreamState.Error(errorKind)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(AI_CTRL_TAG, "Unexpected AI controller error: ${e.javaClass.simpleName}")
                _canRetryLastFailed.value = true
                _streamState.value = AiStreamState.Error(AiErrorKind.Generic(null))
            }
        }
    }

    fun dismissError() {
        _streamState.value = AiStreamState.Idle
    }

    fun clearConversation(ids: List<String>) {
        if (ids.isEmpty()) return
        scope.launch {
            persistence.clearAiMessages(ids)
                .onSuccess {
                    pendingAttempt = null
                    _canRetryLastFailed.value = false
                    onEvent(SnackbarEvent.AiCleared)
                }
                .onFailure { onEvent(SnackbarEvent.FirestoreError(com.example.data.firebase.FirestoreErrorKind.UNKNOWN)) }
        }
    }

    private fun mapExceptionToErrorKind(error: Throwable): AiErrorKind = when (error) {
        is AiBackendException.BackendNotConfigured -> AiErrorKind.BackendNotConfigured
        is AiBackendException.EmailNotVerified -> AiErrorKind.EmailNotVerified
        is AiBackendException.Unauthorized -> AiErrorKind.Unauthorized
        is AiBackendException.AppCheckFailed -> AiErrorKind.AppCheckFailed
        is AiBackendException.ConsentRequired -> AiErrorKind.ConsentRequired
        is AiBackendException.Forbidden -> AiErrorKind.Forbidden
        is AiBackendException.ConflictInFlight -> AiErrorKind.ConflictInFlight
        is AiBackendException.QuotaExceeded -> AiErrorKind.LimitReached(_usageState.value.dailyLimit)
        is AiBackendException.CooldownActive -> AiErrorKind.Cooldown(error.retryAfterSeconds ?: 3)
        is AiBackendException.ServiceDisabled -> AiErrorKind.ServiceDisabled
        is AiBackendException.BadRequest -> AiErrorKind.BadRequest
        is AiBackendException.EmptyResponse -> AiErrorKind.EmptyResponse
        is AiBackendException.Timeout -> AiErrorKind.Timeout
        is AiBackendException.NetworkError -> AiErrorKind.NetworkError
        is AiBackendException.ServerError -> AiErrorKind.Generic(null)
        else -> AiErrorKind.Generic(null)
    }
}
