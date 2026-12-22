package com.example.data.ai

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PlanTier
import com.example.data.network.AssistantQuotaDto
import com.example.data.network.AssistantUsageResponse
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.aiConsentDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "finantool_ai_consent_prefs"
)

/** Explicit RGPD consent status before sending any financial summary to Gemini via the backend. */
enum class AiConsentStatus {
    UNKNOWN,
    GRANTED,
    DECLINED,
}

/**
 * Local consent cache interface for unit testability.
 * Server state from `GET /api/v1/assistant/usage` and `POST /api/v1/assistant/consent` is authoritative.
 */
interface AiConsentStore {
    fun observeConsent(): Flow<AiConsentStatus>
    suspend fun getConsent(): AiConsentStatus
    suspend fun setConsent(status: AiConsentStatus)
}

/**
 * Reference AI quota constants mirrored on the backend.
 *
 * SECURITY NOTE (Sprint 3C):
 * Quotas are enforced EXCLUSIVELY on the FinanTool backend (`GET /api/v1/assistant/usage` and
 * `POST /api/v1/assistant/chat`). Client-side values are NEVER used as an authoritative gate.
 */
object AiUsagePolicy {
    const val FREE_DAILY_LIMIT = 5
    const val HOMEBUYER_KIT_DAILY_LIMIT = 15
    const val PREMIUM_DAILY_LIMIT = 50
    const val BUNDLE_DAILY_LIMIT = 75

    const val MIN_INTERVAL_BETWEEN_REQUESTS_MS = 3_000L
    const val CONSENT_VERSION = "2026-12-v1"

    fun dailyLimitFor(tier: PlanTier): Int = when (tier) {
        PlanTier.FREE -> FREE_DAILY_LIMIT
        PlanTier.HOMEBUYER_KIT -> HOMEBUYER_KIT_DAILY_LIMIT
        PlanTier.PREMIUM -> PREMIUM_DAILY_LIMIT
        PlanTier.BUNDLE -> BUNDLE_DAILY_LIMIT
    }

    fun currentUtcDateKey(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(nowMillis))
    }
}

/**
 * Authoritative usage snapshot populated from the FinanTool backend.
 */
data class AiUsageSnapshot(
    val usedToday: Int,
    val dailyLimit: Int,
    val reservedToday: Int = 0,
    val lastRequestAtMillis: Long = 0L,
    val dateKeyUtc: String = AiUsagePolicy.currentUtcDateKey(),
    val planTier: String = PlanTier.FREE.name,
    val remainingTodayOverride: Int? = null,
    val resetsAtUtc: String = "",
    val cooldownSeconds: Int = 0,
    val aiEnabled: Boolean = true,
    val isAuthoritative: Boolean = false,
    val isLoading: Boolean = false,
) {
    val remainingToday: Int
        get() = (remainingTodayOverride ?: (dailyLimit - usedToday - reservedToday)).coerceAtLeast(0)

    val isLimitReached: Boolean
        get() = isAuthoritative && remainingToday <= 0

    fun isInCooldown(nowMillis: Long = System.currentTimeMillis()): Boolean =
        cooldownSeconds > 0 ||
            (lastRequestAtMillis > 0L && (nowMillis - lastRequestAtMillis) < AiUsagePolicy.MIN_INTERVAL_BETWEEN_REQUESTS_MS)

    companion object {
        fun unconfigured(planTier: PlanTier = PlanTier.FREE): AiUsageSnapshot = AiUsageSnapshot(
            usedToday = 0,
            dailyLimit = AiUsagePolicy.dailyLimitFor(planTier),
            planTier = planTier.name,
            remainingTodayOverride = 0,
            aiEnabled = false,
            isAuthoritative = false,
            isLoading = false,
        )

        fun loading(previous: AiUsageSnapshot): AiUsageSnapshot = previous.copy(isLoading = true)

        fun fromServer(response: AssistantUsageResponse): AiUsageSnapshot {
            val usage = response.usage
            val safeLimit = (usage?.dailyLimit ?: 0).coerceAtLeast(0)
            val safeUsed = (usage?.usedToday ?: 0).coerceAtLeast(0)
            val safeReserved = (usage?.reservedToday ?: 0).coerceAtLeast(0)
            val safeRemaining = (usage?.remainingToday ?: (safeLimit - safeUsed - safeReserved)).coerceAtLeast(0)
            val resolvedTier = (usage?.planTier?.takeIf { it.isNotBlank() } ?: response.planTier)
                .ifBlank { PlanTier.FREE.name }
                .uppercase(Locale.ROOT)
            return AiUsageSnapshot(
                usedToday = safeUsed,
                dailyLimit = safeLimit,
                reservedToday = safeReserved,
                dateKeyUtc = usage?.dateKey?.takeIf { it.isNotBlank() } ?: AiUsagePolicy.currentUtcDateKey(),
                planTier = resolvedTier,
                remainingTodayOverride = safeRemaining,
                resetsAtUtc = usage?.resetAt.orEmpty(),
                cooldownSeconds = 0,
                aiEnabled = response.assistantEnabled,
                isAuthoritative = true,
                isLoading = false,
            )
        }

        fun fromQuotaDto(quota: AssistantQuotaDto, previous: AiUsageSnapshot): AiUsageSnapshot {
            val limit = (quota.dailyLimit ?: previous.dailyLimit).coerceAtLeast(0)
            val used = (quota.usedToday ?: previous.usedToday).coerceAtLeast(0)
            val reserved = (quota.reservedToday ?: previous.reservedToday).coerceAtLeast(0)
            val remaining = (quota.remainingToday ?: (limit - used - reserved)).coerceAtLeast(0)
            return previous.copy(
                planTier = quota.planTier?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT) ?: previous.planTier,
                usedToday = used,
                dailyLimit = limit,
                reservedToday = reserved,
                remainingTodayOverride = remaining,
                resetsAtUtc = quota.resetAt ?: quota.resetsAtUtc ?: previous.resetsAtUtc,
                cooldownSeconds = (quota.cooldownSeconds ?: 0).coerceAtLeast(0),
                aiEnabled = quota.aiEnabled ?: previous.aiEnabled,
                isAuthoritative = true,
                isLoading = false,
            )
        }
    }
}

sealed interface AiSendGateResult {
    data object Allowed : AiSendGateResult
    data object LimitReached : AiSendGateResult
    data class Cooldown(val secondsLeft: Int) : AiSendGateResult
}

/**
 * Pure reference evaluator retained for backwards compatibility with unit tests.
 * Production quota enforcement happens exclusively on the FinanTool backend.
 */
object AiUsageEvaluator {
    fun evaluate(
        usedToday: Int,
        planTier: PlanTier,
        lastRequestAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): AiSendGateResult {
        val limit = AiUsagePolicy.dailyLimitFor(planTier)
        if (usedToday >= limit) return AiSendGateResult.LimitReached
        val elapsed = nowMillis - lastRequestAtMillis
        if (lastRequestAtMillis > 0L && elapsed < AiUsagePolicy.MIN_INTERVAL_BETWEEN_REQUESTS_MS) {
            val remainingMs = AiUsagePolicy.MIN_INTERVAL_BETWEEN_REQUESTS_MS - elapsed
            val seconds = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(1)
            return AiSendGateResult.Cooldown(seconds)
        }
        return AiSendGateResult.Allowed
    }
}

/**
 * DataStore-backed local cache for RGPD consent preference keyed per UID.
 * Local quota counting has been intentionally removed as a source of authority in Sprint 3C.
 */
class AiUsageTracker(
    private val context: Context,
    private val userId: String,
) : AiConsentStore {
    private fun consentKey() = stringPreferencesKey("ai_rgpd_consent_$userId")

    override fun observeConsent(): Flow<AiConsentStatus> = context.aiConsentDataStore.data.map { prefs ->
        when (prefs[consentKey()]) {
            AiConsentStatus.GRANTED.name -> AiConsentStatus.GRANTED
            AiConsentStatus.DECLINED.name -> AiConsentStatus.DECLINED
            else -> AiConsentStatus.UNKNOWN
        }
    }

    override suspend fun getConsent(): AiConsentStatus = observeConsent().first()

    override suspend fun setConsent(status: AiConsentStatus) {
        context.aiConsentDataStore.edit { prefs ->
            prefs[consentKey()] = status.name
        }
    }
}
