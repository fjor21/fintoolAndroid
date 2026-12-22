package com.example.data.billing

import android.os.Build
import androidx.annotation.RequiresApi
import com.example.data.model.PlanTier
import com.example.data.network.PlayBillingStatusResponse
import com.example.data.network.PlayVerifyPurchaseResponse
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Google Play Billing subscription catalog and normalized internal state for FinanTool Android.
 *
 * Commercial model (Sprint 4C.2):
 * - Single subscription product: `finantool_premium`
 * - Two auto-renewing base plans: `monthly` (7,99 €/mes) and `annual` (59,99 €/año) with identical Premium access.
 * - Displayed store prices MUST come from Google Play `ProductDetails` (`formattedPrice`).
 * - Authoritative Premium decision comes EXCLUSIVELY from backend `entitled` (verify) or `hasPremium` (status).
 * - Legacy tiers (`HOMEBUYER_KIT`, `BUNDLE`) are preserved non-destructively without granting Android Premium
 *   unless explicitly entitled by the backend.
 */
enum class SubscriptionLifecycleStatus {
    FREE,
    ACTIVE,
    IN_GRACE_PERIOD,
    CANCELED,
    PENDING,
    INCOMPLETE,
    ON_HOLD,
    PAUSED,
    EXPIRED,
    REVOKED;

    companion object {
        fun fromRaw(raw: String?): SubscriptionLifecycleStatus {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT)
                ?.removePrefix("SUBSCRIPTION_STATE_")
                ?: return FREE
            return when (normalized) {
                "ACTIVE" -> ACTIVE
                "IN_GRACE_PERIOD", "GRACE_PERIOD" -> IN_GRACE_PERIOD
                "CANCELED", "CANCELLED" -> CANCELED
                "PENDING" -> PENDING
                "INCOMPLETE", "INCOMPLETE_EXPIRED" -> INCOMPLETE
                "ON_HOLD", "ACCOUNT_HOLD" -> ON_HOLD
                "PAUSED" -> PAUSED
                "EXPIRED" -> EXPIRED
                "REVOKED" -> REVOKED
                else -> FREE
            }
        }
    }
}

/**
 * ISO-8601 date/time parser backed by `java.time.Instant` (API 26+) with a safe UTC fallback for API 24–25.
 * Never depends on `expiryTimeMillis`.
 */
object IsoDateTimeParser {
    private val legacyPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
    )

    @RequiresApi(Build.VERSION_CODES.O)
    fun parseInstant(isoString: String?): Instant? {
        val trimmed = isoString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            Instant.parse(trimmed)
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(trimmed).toInstant()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun parseEpochMillis(isoString: String?): Long? {
        val trimmed = isoString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            parseInstant(trimmed)?.toEpochMilli()
        } else {
            parseLegacyIsoMillis(trimmed)
        }
    }

    fun isExpiredAt(isoString: String?, nowEpochMillis: Long = System.currentTimeMillis()): Boolean? {
        val expiryMillis = parseEpochMillis(isoString) ?: return null
        return expiryMillis <= nowEpochMillis
    }

    private fun parseLegacyIsoMillis(raw: String): Long? {
        for (pattern in legacyPatterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = sdf.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next ISO-8601 format
            }
        }
        return null
    }
}

/**
 * Normalized internal subscription state derived strictly from Sprint 4C.1 backend responses.
 *
 * Security invariants:
 * - `hasPremium` is decided strictly by backend `entitled` (verify) or `hasPremium` (status).
 * - `subscriptionStatus = incomplete` and `googlePlaySubscription.status = pending` NEVER grant Premium.
 * - Never deduces Premium locally from dates or Google Play states alone.
 */
data class NormalizedSubscriptionState(
    val hasPremium: Boolean = false,
    val planTier: PlanTier = PlanTier.FREE,
    val rawPlanTier: String = PlanTier.FREE.name,
    val subscriptionStatus: SubscriptionLifecycleStatus = SubscriptionLifecycleStatus.FREE,
    val googlePlayState: String? = null,
    val productId: String? = null,
    val basePlanId: String? = null,
    val autoRenewEnabled: Boolean = false,
    val cancelAtPeriodEnd: Boolean = false,
    val expiryTime: String? = null,
    val expiryEpochMillis: Long? = null,
    val dailyAiLimit: Int = BillingCatalog.AI_DAILY_LIMIT_FREE,
    val acknowledged: Boolean = false,
    val isTestPurchase: Boolean = false,
    val emailVerified: Boolean? = null,
    val source: String = "",
    val isAuthoritative: Boolean = false,
) {
    fun isExpiryInPast(nowEpochMillis: Long = System.currentTimeMillis()): Boolean? =
        expiryEpochMillis?.let { it <= nowEpochMillis }

    companion object {
        fun fromVerifyResponse(response: PlayVerifyPurchaseResponse): NormalizedSubscriptionState {
            val gp = response.googlePlaySubscription
            val topStatus = SubscriptionLifecycleStatus.fromRaw(response.subscriptionStatus)
            val gpStatus = gp?.status?.let { SubscriptionLifecycleStatus.fromRaw(it) }
            val effectiveStatus = when {
                topStatus == SubscriptionLifecycleStatus.INCOMPLETE -> SubscriptionLifecycleStatus.INCOMPLETE
                gpStatus == SubscriptionLifecycleStatus.PENDING -> SubscriptionLifecycleStatus.PENDING
                topStatus != SubscriptionLifecycleStatus.FREE -> topStatus
                gpStatus != null -> gpStatus
                else -> SubscriptionLifecycleStatus.FREE
            }
            val blockedByIncompleteOrPending =
                topStatus == SubscriptionLifecycleStatus.INCOMPLETE ||
                    topStatus == SubscriptionLifecycleStatus.PENDING ||
                    gpStatus == SubscriptionLifecycleStatus.PENDING ||
                    gpStatus == SubscriptionLifecycleStatus.INCOMPLETE

            val effectivePremium = response.entitled && !blockedByIncompleteOrPending
            val normalizedIsoExpiry = firstNonBlank(gp?.expiryTime, response.currentPeriodEnd, gp?.currentPeriodEnd)
            val parsedTier = parsePlanTier(response.planTier, effectivePremium)
            val ack = response.acknowledged ||
                gp?.acknowledgementState?.uppercase(Locale.ROOT)?.contains("ACKNOWLEDGED") == true

            return NormalizedSubscriptionState(
                hasPremium = effectivePremium,
                planTier = parsedTier,
                rawPlanTier = response.planTier.trim().ifBlank { PlanTier.FREE.name }.uppercase(Locale.ROOT),
                subscriptionStatus = effectiveStatus,
                googlePlayState = gp?.googlePlayState?.takeIf { it.isNotBlank() },
                productId = gp?.productId?.takeIf { it.isNotBlank() },
                basePlanId = gp?.basePlanId?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT),
                autoRenewEnabled = gp?.autoRenewEnabled ?: false,
                cancelAtPeriodEnd = response.cancelAtPeriodEnd || (gp?.cancelAtPeriodEnd ?: false),
                expiryTime = normalizedIsoExpiry,
                expiryEpochMillis = IsoDateTimeParser.parseEpochMillis(normalizedIsoExpiry),
                dailyAiLimit = response.dailyAiLimit.coerceAtLeast(0),
                acknowledged = ack,
                isTestPurchase = gp?.isTestPurchase ?: false,
                emailVerified = true,
                source = response.source,
                isAuthoritative = true,
            )
        }

        fun fromStatusResponse(response: PlayBillingStatusResponse): NormalizedSubscriptionState {
            val gp = response.googlePlaySubscription
            val topStatus = SubscriptionLifecycleStatus.fromRaw(response.subscriptionStatus)
            val gpStatus = gp?.status?.let { SubscriptionLifecycleStatus.fromRaw(it) }
            val effectiveStatus = when {
                topStatus == SubscriptionLifecycleStatus.INCOMPLETE -> SubscriptionLifecycleStatus.INCOMPLETE
                gpStatus == SubscriptionLifecycleStatus.PENDING -> SubscriptionLifecycleStatus.PENDING
                topStatus != SubscriptionLifecycleStatus.FREE -> topStatus
                gpStatus != null -> gpStatus
                else -> SubscriptionLifecycleStatus.FREE
            }
            val blockedByIncompleteOrPending =
                topStatus == SubscriptionLifecycleStatus.INCOMPLETE ||
                    topStatus == SubscriptionLifecycleStatus.PENDING ||
                    gpStatus == SubscriptionLifecycleStatus.PENDING ||
                    gpStatus == SubscriptionLifecycleStatus.INCOMPLETE

            val effectivePremium = response.hasPremium && !blockedByIncompleteOrPending
            val normalizedIsoExpiry = firstNonBlank(gp?.expiryTime, response.currentPeriodEnd, gp?.currentPeriodEnd)
            val parsedTier = parsePlanTier(response.planTier, effectivePremium)
            val ack = gp?.acknowledgementState?.uppercase(Locale.ROOT)?.contains("ACKNOWLEDGED") == true

            return NormalizedSubscriptionState(
                hasPremium = effectivePremium,
                planTier = parsedTier,
                rawPlanTier = response.planTier.trim().ifBlank { PlanTier.FREE.name }.uppercase(Locale.ROOT),
                subscriptionStatus = effectiveStatus,
                googlePlayState = gp?.googlePlayState?.takeIf { it.isNotBlank() },
                productId = gp?.productId?.takeIf { it.isNotBlank() },
                basePlanId = gp?.basePlanId?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT),
                autoRenewEnabled = gp?.autoRenewEnabled ?: false,
                cancelAtPeriodEnd = response.cancelAtPeriodEnd || (gp?.cancelAtPeriodEnd ?: false),
                expiryTime = normalizedIsoExpiry,
                expiryEpochMillis = IsoDateTimeParser.parseEpochMillis(normalizedIsoExpiry),
                dailyAiLimit = response.dailyAiLimit.coerceAtLeast(0),
                acknowledged = ack,
                isTestPurchase = gp?.isTestPurchase ?: false,
                emailVerified = response.emailVerified,
                source = response.source,
                isAuthoritative = true,
            )
        }

        private fun parsePlanTier(rawTier: String, hasPremium: Boolean): PlanTier {
            val normalized = rawTier.trim().uppercase(Locale.ROOT)
            val parsed = PlanTier.entries.firstOrNull { it.name == normalized } ?: PlanTier.FREE
            return when {
                hasPremium && parsed == PlanTier.FREE -> PlanTier.PREMIUM
                !hasPremium && parsed == PlanTier.PREMIUM -> PlanTier.FREE
                else -> parsed // Preserves legacy HOMEBUYER_KIT / BUNDLE without fabricating Android Premium
            }
        }

        private fun firstNonBlank(vararg values: String?): String? =
            values.firstOrNull { !it.isNullOrBlank() }?.trim()
    }
}

object BillingCatalog {
    const val PRODUCT_ID_PREMIUM = "finantool_premium"
    const val BASE_PLAN_MONTHLY = "monthly"
    const val BASE_PLAN_ANNUAL = "annual"

    const val AI_DAILY_LIMIT_FREE = 5
    const val AI_DAILY_LIMIT_PREMIUM = 50

    val ALLOWED_BASE_PLANS: Set<String> = setOf(BASE_PLAN_MONTHLY, BASE_PLAN_ANNUAL)

    const val PLAY_SUBSCRIPTIONS_BASE_URL = "https://play.google.com/store/account/subscriptions"

    /** Builds the official Google Play Store subscription management URL (never cancels in-app). */
    fun manageSubscriptionsUrl(
        productId: String = PRODUCT_ID_PREMIUM,
        packageName: String = "com.aistudio.finantool.kxrvpm",
    ): String = "$PLAY_SUBSCRIPTIONS_BASE_URL?sku=$productId&package=$packageName"

    /**
     * Computes annual percentage savings strictly from Google Play `priceAmountMicros`.
     * Returns `null` when either real store price is missing or non-positive.
     */
    fun computeAnnualSavingsPercent(
        monthlyPriceAmountMicros: Long?,
        annualPriceAmountMicros: Long?,
    ): Int? {
        if (monthlyPriceAmountMicros == null || annualPriceAmountMicros == null) return null
        if (monthlyPriceAmountMicros <= 0L || annualPriceAmountMicros <= 0L) return null
        val yearlyIfMonthly = monthlyPriceAmountMicros * 12.0
        val savingsRatio = 1.0 - (annualPriceAmountMicros / yearlyIfMonthly)
        val pct = (savingsRatio * 100.0).roundToInt()
        return pct.takeIf { it in 1..99 }
    }

    /**
     * Preserves read-only compatibility checks for legacy tiers without granting Android Premium
     * solely from legacy values without an explicit product rule.
     */
    fun hasActiveFeature(activeTier: PlanTier, requiredTier: PlanTier): Boolean = when (requiredTier) {
        PlanTier.FREE -> true
        PlanTier.PREMIUM -> activeTier == PlanTier.PREMIUM
        PlanTier.HOMEBUYER_KIT -> activeTier == PlanTier.HOMEBUYER_KIT || activeTier == PlanTier.BUNDLE
        PlanTier.BUNDLE -> activeTier == PlanTier.BUNDLE
    }
}
