package com.example.ui

import android.app.Activity
import android.util.Log
import com.example.data.billing.BillingBackendClient
import com.example.data.billing.BillingBackendException
import com.example.data.billing.BillingCatalog
import com.example.data.billing.PlayBillingErrorCode
import com.example.data.billing.PlayBillingException
import com.example.data.billing.PlayBillingGateway
import com.example.data.billing.PlayProductOffer
import com.example.data.billing.PlayPurchaseRecord
import com.example.data.billing.PlayPurchaseState
import com.example.data.billing.PlayPurchaseUpdate
import com.example.data.billing.SubscriptionLifecycleStatus
import com.example.data.model.PlanTier
import com.example.data.network.PlayBillingStatusResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

private const val BILLING_CTRL_TAG = "BillingCtrl"

sealed interface BillingFeedback {
    data object BackendNotConfigured : BillingFeedback
    data object PurchaseSuccess : BillingFeedback
    data object PurchasePending : BillingFeedback
    data object PurchaseCanceled : BillingFeedback
    data object RestoreSuccess : BillingFeedback
    data object RestoreNothingFound : BillingFeedback
    data object PlayUnavailable : BillingFeedback
    data object ProductUnavailable : BillingFeedback
    data object AlreadyOwned : BillingFeedback
    data object TokenOwnedByOtherAccount : BillingFeedback
    data object Unauthorized : BillingFeedback
    data object AppCheckFailed : BillingFeedback
    data object EmailNotVerified : BillingFeedback
    data object NetworkError : BillingFeedback
    data object ServiceUnavailable : BillingFeedback
    data object VerificationRejected : BillingFeedback
}

data class BillingUiState(
    val isBackendConfigured: Boolean = false,
    val isPlayStoreAvailable: Boolean = false,
    val isLoadingOffers: Boolean = false,
    val isLoadingStatus: Boolean = false,
    val isPurchasing: Boolean = false,
    val isVerifying: Boolean = false,
    val isRestoring: Boolean = false,
    val selectedBasePlanId: String = BillingCatalog.BASE_PLAN_ANNUAL,
    val monthlyOffer: PlayProductOffer? = null,
    val annualOffer: PlayProductOffer? = null,
    val annualSavingsPercent: Int? = null,
    val subscriptionStatus: SubscriptionLifecycleStatus = SubscriptionLifecycleStatus.FREE,
    val activePlanTier: PlanTier = PlanTier.FREE,
    val activeBasePlanId: String? = null,
    val autoRenewing: Boolean? = null,
    val expiryTime: String? = null,
    val aiDailyLimit: Int? = null,
    val isAuthoritative: Boolean = false,
    val feedback: BillingFeedback? = null,
) {
    val isBusy: Boolean
        get() = isPurchasing || isVerifying || isRestoring

    val selectedOffer: PlayProductOffer?
        get() = when (selectedBasePlanId) {
            BillingCatalog.BASE_PLAN_ANNUAL -> annualOffer
            else -> monthlyOffer
        }

    val hasActivePremium: Boolean
        get() = activePlanTier == PlanTier.PREMIUM || activePlanTier == PlanTier.BUNDLE

    val isCurrentSelectionActive: Boolean
        get() = hasActivePremium &&
            subscriptionStatus in setOf(SubscriptionLifecycleStatus.ACTIVE, SubscriptionLifecycleStatus.IN_GRACE_PERIOD) &&
            activeBasePlanId == selectedBasePlanId
}

/**
 * Pure Kotlin state controller for native Google Play Billing (Sprint 4B-2).
 *
 * Authority rules:
 * - Backend responses from `GET /api/v1/billing/status` and `POST /api/v1/billing/google-play/verify`
 *   are the SINGLE source of truth for `activePlanTier` and `subscriptionStatus`.
 * - NEVER grants Premium from local booleans, `PENDING` purchases, or unverified Play callbacks.
 * - Never persists Premium state in DataStore.
 * - Scoped strictly to one Firebase `uid`; torn down and recreated on account switch.
 */
class BillingController(
    private val firebaseUid: String,
    private val billingGateway: PlayBillingGateway,
    private val billingBackend: BillingBackendClient,
    private val scope: CoroutineScope,
    private val onEntitlementUpdated: () -> Unit = {},
) {
    private val _uiState = MutableStateFlow(
        BillingUiState(isBackendConfigured = billingBackend.isConfigured)
    )
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            billingGateway.purchaseUpdates.collect { update ->
                handlePurchaseUpdate(update)
            }
        }
    }

    fun selectBasePlan(basePlanId: String) {
        if (basePlanId !in BillingCatalog.ALLOWED_BASE_PLANS) return
        _uiState.update { it.copy(selectedBasePlanId = basePlanId, feedback = null) }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(feedback = null) }
    }

    /** Refreshes Play Store product offers and authoritative backend billing status. */
    fun refreshAll() {
        refreshOffers()
        refreshStatus()
    }

    fun refreshOffers() {
        if (_uiState.value.isLoadingOffers) return
        _uiState.update { it.copy(isLoadingOffers = true) }
        scope.launch {
            billingGateway.querySubscriptionOffers()
                .onSuccess { offers ->
                    val monthly = offers.firstOrNull { it.basePlanId == BillingCatalog.BASE_PLAN_MONTHLY }
                    val annual = offers.firstOrNull { it.basePlanId == BillingCatalog.BASE_PLAN_ANNUAL }
                    val savings = BillingCatalog.computeAnnualSavingsPercent(
                        monthlyPriceAmountMicros = monthly?.priceAmountMicros,
                        annualPriceAmountMicros = annual?.priceAmountMicros,
                    )
                    _uiState.update {
                        it.copy(
                            isPlayStoreAvailable = offers.isNotEmpty(),
                            isLoadingOffers = false,
                            monthlyOffer = monthly,
                            annualOffer = annual,
                            annualSavingsPercent = savings,
                        )
                    }
                }
                .onFailure { error ->
                    val code = (error as? PlayBillingException)?.code ?: PlayBillingErrorCode.PLAY_UNAVAILABLE
                    _uiState.update {
                        it.copy(
                            isPlayStoreAvailable = false,
                            isLoadingOffers = false,
                            monthlyOffer = null,
                            annualOffer = null,
                            annualSavingsPercent = null,
                            feedback = if (it.isBackendConfigured) mapPlayError(code) else it.feedback,
                        )
                    }
                }
        }
    }

    fun refreshStatus() {
        if (!billingBackend.isConfigured) {
            _uiState.update {
                it.copy(
                    isBackendConfigured = false,
                    isLoadingStatus = false,
                    isAuthoritative = false,
                )
            }
            return
        }
        if (_uiState.value.isLoadingStatus) return
        _uiState.update { it.copy(isLoadingStatus = true, isBackendConfigured = true) }
        scope.launch {
            billingBackend.fetchStatus()
                .onSuccess { resp -> applyAuthoritativeStatus(resp, notifyEntitlement = false) }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingStatus = false,
                            feedback = mapBackendError(error),
                        )
                    }
                }
        }
    }

    fun launchSelectedPurchase(activity: Activity) {
        val current = _uiState.value
        if (current.isBusy) return
        if (!billingBackend.isConfigured) {
            _uiState.update { it.copy(feedback = BillingFeedback.BackendNotConfigured) }
            return
        }
        val offer = current.selectedOffer
        if (offer == null) {
            _uiState.update { it.copy(feedback = BillingFeedback.ProductUnavailable) }
            return
        }
        if (current.isCurrentSelectionActive) {
            _uiState.update { it.copy(feedback = BillingFeedback.AlreadyOwned) }
            return
        }

        _uiState.update { it.copy(isPurchasing = true, feedback = null) }
        scope.launch {
            billingGateway.launchPurchase(activity, offer, firebaseUid)
                .onFailure { error ->
                    val code = (error as? PlayBillingException)?.code ?: PlayBillingErrorCode.UNKNOWN
                    _uiState.update {
                        it.copy(
                            isPurchasing = false,
                            feedback = mapPlayError(code),
                        )
                    }
                }
        }
    }

    fun restorePurchases() {
        if (_uiState.value.isBusy) return
        if (!billingBackend.isConfigured) {
            _uiState.update { it.copy(feedback = BillingFeedback.BackendNotConfigured) }
            return
        }

        _uiState.update { it.copy(isRestoring = true, feedback = null) }
        scope.launch {
            val purchasesResult = billingGateway.queryExistingPurchases()
            purchasesResult.onFailure { error ->
                val code = (error as? PlayBillingException)?.code ?: PlayBillingErrorCode.PLAY_UNAVAILABLE
                _uiState.update { it.copy(isRestoring = false, feedback = mapPlayError(code)) }
                return@launch
            }

            val existing = purchasesResult.getOrNull().orEmpty()
            val purchasedItems = existing.filter { it.purchaseState == PlayPurchaseState.PURCHASED }
            val hasPendingOnly = purchasedItems.isEmpty() && existing.any { it.purchaseState == PlayPurchaseState.PENDING }

            if (hasPendingOnly) {
                _uiState.update {
                    it.copy(
                        isRestoring = false,
                        subscriptionStatus = SubscriptionLifecycleStatus.PENDING,
                        feedback = BillingFeedback.PurchasePending,
                    )
                }
                return@launch
            }

            if (purchasedItems.isEmpty()) {
                // Confirm authoritative status from backend (handles previously expired/revoked subs).
                billingBackend.fetchStatus()
                    .onSuccess { resp ->
                        applyAuthoritativeStatus(resp, notifyEntitlement = true)
                        _uiState.update {
                            it.copy(
                                isRestoring = false,
                                feedback = if (it.hasActivePremium) {
                                    BillingFeedback.RestoreSuccess
                                } else {
                                    BillingFeedback.RestoreNothingFound
                                },
                            )
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(isRestoring = false, feedback = mapBackendError(error))
                        }
                    }
                return@launch
            }

            var verifiedActive = false
            var lastError: Throwable? = null
            for (record in purchasedItems) {
                val res = billingBackend.verifyPurchase(
                    purchaseToken = record.purchaseToken,
                    productId = record.productId,
                    basePlanId = record.basePlanId,
                )
                res.onSuccess { statusResp ->
                    applyAuthoritativeStatus(statusResp, notifyEntitlement = true)
                    if (_uiState.value.hasActivePremium) {
                        verifiedActive = true
                    }
                }.onFailure { error ->
                    lastError = error
                }
            }

            _uiState.update {
                it.copy(
                    isRestoring = false,
                    feedback = when {
                        verifiedActive -> BillingFeedback.RestoreSuccess
                        lastError != null -> mapBackendError(lastError)
                        else -> BillingFeedback.RestoreNothingFound
                    },
                )
            }
        }
    }

    private suspend fun handlePurchaseUpdate(update: PlayPurchaseUpdate) {
        when (update) {
            is PlayPurchaseUpdate.UserCanceled -> {
                _uiState.update {
                    it.copy(isPurchasing = false, isVerifying = false, feedback = BillingFeedback.PurchaseCanceled)
                }
            }
            is PlayPurchaseUpdate.Error -> {
                _uiState.update {
                    it.copy(isPurchasing = false, isVerifying = false, feedback = mapPlayError(update.code))
                }
            }
            is PlayPurchaseUpdate.PurchasesReceived -> {
                val purchased = update.purchases.filter { it.purchaseState == PlayPurchaseState.PURCHASED }
                val pending = update.purchases.filter { it.purchaseState == PlayPurchaseState.PENDING }

                if (purchased.isEmpty() && pending.isNotEmpty()) {
                    // Never grant Premium for PENDING purchases.
                    _uiState.update {
                        it.copy(
                            isPurchasing = false,
                            isVerifying = false,
                            subscriptionStatus = if (it.hasActivePremium) it.subscriptionStatus else SubscriptionLifecycleStatus.PENDING,
                            feedback = BillingFeedback.PurchasePending,
                        )
                    }
                    return
                }

                if (purchased.isNotEmpty()) {
                    verifyReceivedPurchases(purchased)
                } else {
                    _uiState.update { it.copy(isPurchasing = false, isVerifying = false) }
                }
            }
        }
    }

    private suspend fun verifyReceivedPurchases(records: List<PlayPurchaseRecord>) {
        if (!billingBackend.isConfigured) {
            _uiState.update {
                it.copy(isPurchasing = false, isVerifying = false, feedback = BillingFeedback.BackendNotConfigured)
            }
            return
        }

        _uiState.update { it.copy(isPurchasing = false, isVerifying = true, feedback = null) }
        try {
            var lastError: Throwable? = null
            var grantedPremium = false
            var sawPendingFromServer = false
            for (record in records) {
                billingBackend.verifyPurchase(
                    purchaseToken = record.purchaseToken,
                    productId = record.productId,
                    basePlanId = record.basePlanId,
                ).onSuccess { resp ->
                    applyAuthoritativeStatus(resp, notifyEntitlement = true)
                    if (_uiState.value.hasActivePremium) {
                        grantedPremium = true
                    } else if (_uiState.value.subscriptionStatus == SubscriptionLifecycleStatus.PENDING) {
                        sawPendingFromServer = true
                    }
                }.onFailure { error ->
                    lastError = error
                }
            }

            _uiState.update {
                it.copy(
                    isVerifying = false,
                    feedback = when {
                        grantedPremium -> BillingFeedback.PurchaseSuccess
                        sawPendingFromServer -> BillingFeedback.PurchasePending
                        lastError != null -> mapBackendError(lastError)
                        else -> BillingFeedback.VerificationRejected
                    },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(BILLING_CTRL_TAG, "Unexpected verification error: ${e.javaClass.simpleName}")
            _uiState.update { it.copy(isVerifying = false, feedback = BillingFeedback.VerificationRejected) }
        }
    }

    private fun applyAuthoritativeStatus(
        response: PlayBillingStatusResponse,
        notifyEntitlement: Boolean,
    ) {
        val rawStatus = response.status ?: response.subscriptionState
        val status = SubscriptionLifecycleStatus.fromRaw(rawStatus)
        val serverTierRaw = response.planTier.trim().uppercase(Locale.ROOT)
        val serverTier = PlanTier.entries.firstOrNull { it.name == serverTierRaw } ?: PlanTier.FREE

        // Enforce strict server entitlement rules; never keep stale Premium if server revokes/expires.
        val resolvedTier = when {
            status == SubscriptionLifecycleStatus.EXPIRED ||
                status == SubscriptionLifecycleStatus.REVOKED ||
                status == SubscriptionLifecycleStatus.ON_HOLD ||
                status == SubscriptionLifecycleStatus.PAUSED ||
                status == SubscriptionLifecycleStatus.PENDING -> {
                // Preserve non-subscription legacy entitlements ONLY if server explicitly kept them.
                if (serverTier == PlanTier.HOMEBUYER_KIT || serverTier == PlanTier.BUNDLE) serverTier else PlanTier.FREE
            }
            status == SubscriptionLifecycleStatus.CANCELED -> {
                if (response.isPremium == true || serverTier == PlanTier.PREMIUM) {
                    PlanTier.PREMIUM
                } else {
                    if (serverTier == PlanTier.HOMEBUYER_KIT || serverTier == PlanTier.BUNDLE) serverTier else PlanTier.FREE
                }
            }
            status.grantsPremiumWhenActive -> PlanTier.PREMIUM
            serverTier == PlanTier.HOMEBUYER_KIT || serverTier == PlanTier.BUNDLE -> serverTier
            response.isPremium == true || serverTier == PlanTier.PREMIUM -> PlanTier.PREMIUM
            else -> PlanTier.FREE
        }

        val previousTier = _uiState.value.activePlanTier
        _uiState.update {
            it.copy(
                isLoadingStatus = false,
                isAuthoritative = true,
                subscriptionStatus = status,
                activePlanTier = resolvedTier,
                activeBasePlanId = response.basePlanId?.takeIf { id -> id.isNotBlank() }?.lowercase(Locale.ROOT),
                autoRenewing = response.autoRenewing,
                expiryTime = response.expiryTime,
                aiDailyLimit = response.aiDailyLimit,
            )
        }

        if (notifyEntitlement || resolvedTier != previousTier) {
            onEntitlementUpdated()
        }
    }

    private fun mapPlayError(code: PlayBillingErrorCode): BillingFeedback = when (code) {
        PlayBillingErrorCode.PLAY_UNAVAILABLE,
        PlayBillingErrorCode.SERVICE_DISCONNECTED,
        -> BillingFeedback.PlayUnavailable
        PlayBillingErrorCode.NETWORK_ERROR -> BillingFeedback.NetworkError
        PlayBillingErrorCode.PRODUCT_UNAVAILABLE -> BillingFeedback.ProductUnavailable
        PlayBillingErrorCode.ITEM_ALREADY_OWNED -> BillingFeedback.AlreadyOwned
        PlayBillingErrorCode.USER_CANCELED -> BillingFeedback.PurchaseCanceled
        PlayBillingErrorCode.DEVELOPER_ERROR,
        PlayBillingErrorCode.UNKNOWN,
        -> BillingFeedback.VerificationRejected
    }

    private fun mapBackendError(error: Throwable): BillingFeedback = when (error) {
        is BillingBackendException.BackendNotConfigured -> BillingFeedback.BackendNotConfigured
        is BillingBackendException.TokenAlreadyOwnedByOtherAccount -> BillingFeedback.TokenOwnedByOtherAccount
        is BillingBackendException.Unauthorized -> BillingFeedback.Unauthorized
        is BillingBackendException.AppCheckFailed -> BillingFeedback.AppCheckFailed
        is BillingBackendException.EmailNotVerified -> BillingFeedback.EmailNotVerified
        is BillingBackendException.ServiceUnavailable -> BillingFeedback.ServiceUnavailable
        is BillingBackendException.Timeout,
        is BillingBackendException.NetworkError,
        -> BillingFeedback.NetworkError
        else -> BillingFeedback.VerificationRejected
    }

    fun release() {
        billingGateway.endConnection()
    }
}
