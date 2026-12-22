package com.example.data.billing

import com.example.data.model.PlanTier
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Google Play Billing subscription catalog for FinanTool Android.
 *
 * Commercial model (Sprint 4B-2):
 * - Single subscription product: `finantool_premium`
 * - Two auto-renewing base plans: `monthly` and `annual` (same Premium entitlement).
 * - Prices displayed to users MUST come from Google Play `ProductDetails` (`formattedPrice`),
 *   never hardcoded as confirmed store prices.
 * - Legacy tiers (`HOMEBUYER_KIT`, `BUNDLE`) are preserved strictly for backwards compatibility
 *   with existing user records and are never deleted or downgraded destructively.
 */
enum class SubscriptionLifecycleStatus {
    FREE,
    ACTIVE,
    IN_GRACE_PERIOD,
    CANCELED,
    PENDING,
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
                "IN_GRACE_PERIOD" -> IN_GRACE_PERIOD
                "CANCELED", "CANCELLED" -> CANCELED
                "PENDING" -> PENDING
                "ON_HOLD" -> ON_HOLD
                "PAUSED" -> PAUSED
                "EXPIRED" -> EXPIRED
                "REVOKED" -> REVOKED
                else -> FREE
            }
        }
    }

    val grantsPremiumWhenActive: Boolean
        get() = this == ACTIVE || this == IN_GRACE_PERIOD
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

    /** Preserves read-only feature checks including legacy `HOMEBUYER_KIT` and `BUNDLE` tiers. */
    fun hasActiveFeature(activeTier: PlanTier, requiredTier: PlanTier): Boolean = when (requiredTier) {
        PlanTier.FREE -> true
        PlanTier.PREMIUM -> activeTier == PlanTier.PREMIUM || activeTier == PlanTier.BUNDLE
        PlanTier.HOMEBUYER_KIT -> activeTier == PlanTier.HOMEBUYER_KIT || activeTier == PlanTier.BUNDLE
        PlanTier.BUNDLE -> activeTier == PlanTier.BUNDLE
    }
}
