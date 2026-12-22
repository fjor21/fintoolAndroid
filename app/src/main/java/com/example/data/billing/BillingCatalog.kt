package com.example.data.billing

import com.example.data.model.PlanTier

/**
 * Google Play Billing–compliant product definitions and monetization policy layer.
 *
 * IMPORTANT:
 * - Digital subscriptions and one-time unlocks in Android apps distributed on Google Play
 *   MUST use Google Play Billing Library (never redirect in-app digital unlocks to Stripe).
 * - Real payments remain strictly INACTIVE until product IDs are registered in Google Play Console
 *   and purchase verification is connected on the backend.
 */
enum class BillingProductType {
    FREE,
    SUBSCRIPTION,
    ONE_TIME_INAPP,
}

data class FinanToolProduct(
    val productId: String,
    val tier: PlanTier,
    val title: String,
    val priceDisplay: String,
    val billingPeriodLabel: String,
    val type: BillingProductType,
    val badge: String? = null,
    val features: List<String>,
)

sealed interface BillingAvailabilityState {
    data object PlayBillingPendingSetup : BillingAvailabilityState
}

object BillingCatalog {
    const val PRODUCT_ID_PREMIUM_MONTHLY = "finantool_premium_monthly"
    const val PRODUCT_ID_HOMEBUYER_KIT = "finantool_homebuyer_kit"

    val availabilityState: BillingAvailabilityState = BillingAvailabilityState.PlayBillingPendingSetup

    val products: List<FinanToolProduct> = listOf(
        FinanToolProduct(
            productId = "finantool_free",
            tier = PlanTier.FREE,
            title = "Free",
            priceDisplay = "€0",
            billingPeriodLabel = "Forever",
            type = BillingProductType.FREE,
            features = listOf(
                "Home financial dashboard & cashflow summary",
                "Income & expense ledger with categories",
                "Standard Spanish mortgage payment calculator",
                "Up to 3 active savings goals",
            ),
        ),
        FinanToolProduct(
            productId = PRODUCT_ID_PREMIUM_MONTHLY,
            tier = PlanTier.PREMIUM,
            title = "FinanTool Premium",
            priceDisplay = "€7.99",
            billingPeriodLabel = "per month",
            type = BillingProductType.SUBSCRIPTION,
            badge = "MOST POPULAR",
            features = listOf(
                "Unlimited savings goals & compound projections",
                "Monthly category budgets & spending analytics",
                "Unlimited saved mortgage comparisons",
                "Priority AI Financial Assistant insights",
                "Cloud sync across Android devices",
            ),
        ),
        FinanToolProduct(
            productId = PRODUCT_ID_HOMEBUYER_KIT,
            tier = PlanTier.HOMEBUYER_KIT,
            title = "Homebuyer Kit",
            priceDisplay = "€29.99",
            billingPeriodLabel = "one-time purchase",
            type = BillingProductType.ONE_TIME_INAPP,
            badge = "SPAIN EDITION",
            features = listOf(
                "17-region ITP / IVA / IGIC / AJD breakdown",
                "Notary, Registry, Gestoría & valuation estimator",
                "Banco de España 35% DTI affordability report",
                "AI mortgage offer comparison checklist",
            ),
        ),
    )

    fun hasActiveFeature(activeTier: PlanTier, requiredTier: PlanTier): Boolean = when (requiredTier) {
        PlanTier.FREE -> true
        PlanTier.PREMIUM -> activeTier == PlanTier.PREMIUM || activeTier == PlanTier.BUNDLE
        PlanTier.HOMEBUYER_KIT -> activeTier == PlanTier.HOMEBUYER_KIT || activeTier == PlanTier.BUNDLE
        PlanTier.BUNDLE -> activeTier == PlanTier.BUNDLE
    }
}
