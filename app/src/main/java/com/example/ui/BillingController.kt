package com.example.ui

import android.app.Activity
import android.util.Log
import com.example.data.billing.BillingBackendClient
import com.example.data.billing.BillingBackendException
import com.example.data.billing.BillingCatalog
import com.example.data.billing.NormalizedSubscriptionState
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
import com.example.data.network.PlayVerifyPurchaseResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val BILLING_CTRL_TAG = "BillingCtrl"

/**
 * In-memory holder for a purchase whose backend verification failed transiently.
 * Retains the original [PlayPurchaseRecord] (including `basePlanId = null` on restore) and [isRestore]
 * context so retries preserve the exact request payload and UI feedback without persisting tokens.
 */
data class PendingBillingVerification(
    val record: PlayPurchaseRecord,
    val isRestore: Boolean,
)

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
    data object InvalidPurchase : BillingFeedback
    data object ObfuscatedAccountMismatch : BillingFeedback
    data object TokenOwnedByOtherAccount : BillingFeedback
    data object Unauthorized : BillingFeedback
    data object AppCheckFailed : BillingFeedback
    data object EmailNotVerified : BillingFeedback
    data object GooglePlayApiError : BillingFeedback
    data object Timeout : BillingFeedback
    data object NetworkError : BillingFeedback
    data object ServiceUnavailable : BillingFeedback
    data object AccountRegistrationRequired : BillingFeedback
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
    val isAccountMappingRegistered: Boolean = false,
    val canRetryVerification: Boolean = false,
    val selectedBasePlanId: String = BillingCatalog.BASE_PLAN_ANNUAL,
    val monthlyOffer: PlayProductOffer? = null,
    val annualOffer: PlayProductOffer? = null,
    val annualSavingsPercent: Int? = null,
    val subscription: NormalizedSubscriptionState = NormalizedSubscriptionState(),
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
        get() = subscription.hasPremium

    val activePlanTier: PlanTier
        get() = subscription.planTier

    val subscriptionStatus: SubscriptionLifecycleStatus
        get() = subscription.subscriptionStatus

    val activeBasePlanId: String?
        get() = subscription.basePlanId

    val autoRenewEnabled: Boolean
        get() = subscription.autoRenewEnabled

    val cancelAtPeriodEnd: Boolean
        get() = subscription.cancelAtPeriodEnd

    val expiryTime: String?
        get() = subscription.expiryTime

    val aiDailyLimit: Int?
        get() = if (subscription.isAuthoritative) subscription.dailyAiLimit else null

    val isAuthoritative: Boolean
        get() = subscription.isAuthoritative

    val isTestPurchase: Boolean
        get() = subscription.isTestPurchase

    val isEmailVerified: Boolean
        get() = subscription.emailVerified != false

    val isCurrentSelectionActive: Boolean
        get() = hasActivePremium &&
            !cancelAtPeriodEnd &&
            subscriptionStatus in setOf(SubscriptionLifecycleStatus.ACTIVE, SubscriptionLifecycleStatus.IN_GRACE_PERIOD) &&
            activeBasePlanId == selectedBasePlanId

    val canStartPurchase: Boolean
        get() = isBackendConfigured &&
            isAccountMappingRegistered &&
            isEmailVerified &&
            selectedOffer != null &&
            !isBusy &&
            !isCurrentSelectionActive
}

/**
 * Pure Kotlin state controller for native Google Play Billing aligned with Sprint 4C.1 backend contracts.
 *
 * Authority & security rules:
 * - Backend `entitled` (verify) and `hasPremium` (status) are the SINGLE source of truth for Premium.
 * - Registers `googlePlayAccounts/{sha256(uid)}` via `GET /api/v1/billing/status` after sign-in and email
 *   verification, and blocks purchases until that registration succeeds.
 * - Post-purchase & restore sequence: `POST /api/v1/billing/google-play/verify` -> `GET /api/v1/billing/status`
 *   -> `onEntitlementUpdated()` (`GET /api/v1/assistant/usage`).
 * - NEVER grants Premium from local state, `PENDING` purchases, `incomplete` server status, or network errors.
 * - Never persists Premium or purchase tokens to DataStore and never calls client-side `acknowledgePurchase`.
 * - Scoped strictly to one Firebase `uid`; torn down and recreated on account switch.
 */
class BillingController(
    private val firebaseUid: String,
    private val billingGateway: PlayBillingGateway,
    private val billingBackend: BillingBackendClient,
    private val scope: CoroutineScope,
    private val onEntitlementUpdated: () -> Unit = {},
    autoRegisterOnInit: Boolean = true,
) {
    private val _uiState = MutableStateFlow(
        BillingUiState(isBackendConfigured = billingBackend.isConfigured)
    )
    val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

    /**
     * Transient in-memory holder for purchases whose backend verification failed due to network/timeout/5xx.
     * Never persisted to DataStore and never logged. Cleared on successful verification, terminal 4xx, or release().
     */
    private var pendingRetryVerifications: List<PendingBillingVerification> = emptyList()

    init {
        scope.launch {
            billingGateway.purchaseUpdates.collect { update ->
                handlePurchaseUpdate(update)
            }
        }
        if (autoRegisterOnInit && billingBackend.isConfigured && firebaseUid.isNotBlank()) {
            scope.launch {
                refreshStatusInternal(showUnverifiedFeedback = false)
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

    /** Refreshes Play Store product offers and authoritative backend billing status (and account mapping). */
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
                    isAccountMappingRegistered = false,
                    subscription = it.subscription.copy(isAuthoritative = false),
                )
            }
            return
        }
        if (firebaseUid.isBlank()) {
            _uiState.update {
                it.copy(
                    isLoadingStatus = false,
                    isAccountMappingRegistered = false,
                    feedback = BillingFeedback.Unauthorized,
                )
            }
            return
        }
        if (_uiState.value.isLoadingStatus) return
        scope.launch {
            refreshStatusInternal(showUnverifiedFeedback = true)
        }
    }

    private suspend fun refreshStatusInternal(showUnverifiedFeedback: Boolean) {
        if (!billingBackend.isConfigured || firebaseUid.isBlank()) return
        if (!billingBackend.isEmailVerified()) {
            _uiState.update {
                it.copy(
                    isBackendConfigured = true,
                    isLoadingStatus = false,
                    isAccountMappingRegistered = false,
                    subscription = it.subscription.copy(emailVerified = false),
                    feedback = if (showUnverifiedFeedback) BillingFeedback.EmailNotVerified else it.feedback,
                )
            }
            return
        }

        _uiState.update { it.copy(isLoadingStatus = true, isBackendConfigured = true) }
        billingBackend.fetchStatus()
            .onSuccess { resp ->
                applyStatusResponse(resp, forceNotifyEntitlement = false)
            }
            .onFailure { error ->
                val mapped = mapBackendError(error)
                _uiState.update {
                    it.copy(
                        isLoadingStatus = false,
                        isAccountMappingRegistered = false,
                        subscription = if (error is BillingBackendException.EmailNotVerified) {
                            it.subscription.copy(emailVerified = false)
                        } else {
                            it.subscription
                        },
                        feedback = mapped,
                    )
                }
            }
    }

    fun launchSelectedPurchase(activity: Activity) {
        val current = _uiState.value
        if (current.isBusy) return
        if (firebaseUid.isBlank()) {
            _uiState.update { it.copy(feedback = BillingFeedback.Unauthorized) }
            return
        }
        if (!billingBackend.isConfigured) {
            _uiState.update { it.copy(feedback = BillingFeedback.BackendNotConfigured) }
            return
        }
        if (!billingBackend.isEmailVerified() || current.subscription.emailVerified == false) {
            _uiState.update {
                it.copy(
                    isAccountMappingRegistered = false,
                    subscription = it.subscription.copy(emailVerified = false),
                    feedback = BillingFeedback.EmailNotVerified,
                )
            }
            return
        }
        if (!current.isAccountMappingRegistered) {
            val preservedFeedback = current.feedback?.takeIf {
                it is BillingFeedback.ServiceUnavailable ||
                    it is BillingFeedback.NetworkError ||
                    it is BillingFeedback.Timeout ||
                    it is BillingFeedback.GooglePlayApiError ||
                    it is BillingFeedback.Unauthorized ||
                    it is BillingFeedback.AppCheckFailed ||
                    it is BillingFeedback.EmailNotVerified
            } ?: BillingFeedback.AccountRegistrationRequired
            _uiState.update { it.copy(feedback = preservedFeedback) }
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

    /** Retries backend verification for purchases retained in memory after a transient network/5xx error. */
    fun retryPendingVerification() {
        val toRetry = pendingRetryVerifications
        if (toRetry.isEmpty() || _uiState.value.isBusy) return
        scope.launch {
            verifyPendingItems(toRetry)
        }
    }

    fun restorePurchases() {
        if (_uiState.value.isBusy) return
        if (firebaseUid.isBlank()) {
            _uiState.update { it.copy(feedback = BillingFeedback.Unauthorized) }
            return
        }
        if (!billingBackend.isConfigured) {
            _uiState.update { it.copy(feedback = BillingFeedback.BackendNotConfigured) }
            return
        }
        if (!billingBackend.isEmailVerified()) {
            _uiState.update {
                it.copy(
                    isAccountMappingRegistered = false,
                    subscription = it.subscription.copy(emailVerified = false),
                    feedback = BillingFeedback.EmailNotVerified,
                )
            }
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
                        subscription = if (it.hasActivePremium) {
                            it.subscription
                        } else {
                            it.subscription.copy(subscriptionStatus = SubscriptionLifecycleStatus.PENDING)
                        },
                        feedback = BillingFeedback.PurchasePending,
                    )
                }
                return@launch
            }

            if (purchasedItems.isEmpty()) {
                // Confirm authoritative status from backend (handles previously expired/revoked subs).
                billingBackend.fetchStatus()
                    .onSuccess { resp ->
                        applyStatusResponse(resp, forceNotifyEntitlement = true)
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

            verifyReceivedPurchases(purchasedItems, isRestore = true)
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
                            subscription = if (it.hasActivePremium) {
                                it.subscription
                            } else {
                                it.subscription.copy(subscriptionStatus = SubscriptionLifecycleStatus.PENDING)
                            },
                            feedback = BillingFeedback.PurchasePending,
                        )
                    }
                    return
                }

                if (purchased.isNotEmpty()) {
                    verifyReceivedPurchases(purchased, isRestore = false)
                } else {
                    _uiState.update { it.copy(isPurchasing = false, isVerifying = false) }
                }
            }
        }
    }

    /**
     * Authoritative Sprint 4C.2 verification sequence:
     * 1. `POST /api/v1/billing/google-play/verify`
     * 2. `GET  /api/v1/billing/status` (synchronizes account mapping and full server snapshot)
     * 3. `onEntitlementUpdated()` -> triggers `GET /api/v1/assistant/usage`
     *
     * Never grants Premium on error, `PENDING`, or `incomplete`. Retains transient failures in memory only
     * so the user can retry verification without repeating checkout or calling client-side acknowledge.
     */
    private suspend fun verifyReceivedPurchases(
        records: List<PlayPurchaseRecord>,
        isRestore: Boolean,
    ) {
        verifyPendingItems(records.map { PendingBillingVerification(record = it, isRestore = isRestore) })
    }

    private suspend fun verifyPendingItems(items: List<PendingBillingVerification>) {
        if (items.isEmpty()) return
        val isRestoreContext = items.all { it.isRestore }

        if (!billingBackend.isConfigured) {
            _uiState.update {
                it.copy(
                    isPurchasing = false,
                    isVerifying = false,
                    isRestoring = false,
                    feedback = BillingFeedback.BackendNotConfigured,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isPurchasing = false,
                isVerifying = !isRestoreContext,
                isRestoring = isRestoreContext,
                feedback = null,
            )
        }
        try {
            var lastError: Throwable? = null
            var anyVerifiedSuccess = false
            var grantedPremium = false
            var sawPendingOrIncomplete = false
            val retryableFailures = mutableListOf<PendingBillingVerification>()

            for (item in items) {
                val record = item.record
                billingBackend.verifyPurchase(
                    purchaseToken = record.purchaseToken,
                    productId = record.productId,
                    basePlanId = record.basePlanId,
                ).onSuccess { verifyResp ->
                    anyVerifiedSuccess = true
                    applyVerifyResponse(verifyResp)
                    if (_uiState.value.hasActivePremium) {
                        grantedPremium = true
                    } else if (
                        _uiState.value.subscriptionStatus == SubscriptionLifecycleStatus.PENDING ||
                        _uiState.value.subscriptionStatus == SubscriptionLifecycleStatus.INCOMPLETE
                    ) {
                        sawPendingOrIncomplete = true
                    }
                }.onFailure { error ->
                    lastError = error
                    if ((error as? BillingBackendException)?.isTransientVerificationFailure == true) {
                        retryableFailures += item
                    }
                }
            }

            if (anyVerifiedSuccess) {
                // Step 2: Fetch authoritative GET /api/v1/billing/status after verify.
                billingBackend.fetchStatus()
                    .onSuccess { statusResp ->
                        applyStatusResponse(statusResp, forceNotifyEntitlement = false)
                        grantedPremium = _uiState.value.hasActivePremium
                        if (!grantedPremium && (
                                _uiState.value.subscriptionStatus == SubscriptionLifecycleStatus.PENDING ||
                                    _uiState.value.subscriptionStatus == SubscriptionLifecycleStatus.INCOMPLETE
                                )
                        ) {
                            sawPendingOrIncomplete = true
                        }
                    }
                    .onFailure {
                        Log.w(BILLING_CTRL_TAG, "Post-verify status sync failed: ${it.javaClass.simpleName}")
                    }

                // Step 3: Refresh AI usage quota after billing verification.
                onEntitlementUpdated()
            }

            pendingRetryVerifications = retryableFailures.toList()

            _uiState.update {
                it.copy(
                    isVerifying = false,
                    isRestoring = false,
                    canRetryVerification = pendingRetryVerifications.isNotEmpty(),
                    feedback = when {
                        grantedPremium -> if (isRestoreContext) BillingFeedback.RestoreSuccess else BillingFeedback.PurchaseSuccess
                        sawPendingOrIncomplete -> BillingFeedback.PurchasePending
                        lastError != null -> mapBackendError(lastError)
                        isRestoreContext -> BillingFeedback.RestoreNothingFound
                        else -> BillingFeedback.VerificationRejected
                    },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(BILLING_CTRL_TAG, "Unexpected verification error: ${e.javaClass.simpleName}")
            pendingRetryVerifications = items
            _uiState.update {
                it.copy(
                    isVerifying = false,
                    isRestoring = false,
                    canRetryVerification = pendingRetryVerifications.isNotEmpty(),
                    feedback = BillingFeedback.VerificationRejected,
                )
            }
        }
    }

    private fun applyVerifyResponse(response: PlayVerifyPurchaseResponse) {
        val normalized = NormalizedSubscriptionState.fromVerifyResponse(response)
        _uiState.update {
            it.copy(
                isLoadingStatus = false,
                isAccountMappingRegistered = response.ok,
                subscription = normalized,
            )
        }
    }

    private fun applyStatusResponse(
        response: PlayBillingStatusResponse,
        forceNotifyEntitlement: Boolean,
    ) {
        val previous = _uiState.value.subscription
        val normalized = NormalizedSubscriptionState.fromStatusResponse(response)
        val registered = response.ok && response.emailVerified

        _uiState.update {
            val nextFeedback = when {
                !response.emailVerified -> BillingFeedback.EmailNotVerified
                it.feedback is BillingFeedback.AccountRegistrationRequired ||
                    it.feedback is BillingFeedback.ServiceUnavailable ||
                    it.feedback is BillingFeedback.NetworkError ||
                    it.feedback is BillingFeedback.Timeout ||
                    it.feedback is BillingFeedback.GooglePlayApiError ||
                    it.feedback is BillingFeedback.EmailNotVerified -> null
                else -> it.feedback
            }
            it.copy(
                isLoadingStatus = false,
                isAccountMappingRegistered = registered,
                subscription = normalized,
                feedback = nextFeedback,
            )
        }

        val entitlementChanged = previous.hasPremium != normalized.hasPremium ||
            previous.planTier != normalized.planTier ||
            previous.dailyAiLimit != normalized.dailyAiLimit
        if (forceNotifyEntitlement || entitlementChanged) {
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
        is BillingBackendException.BadRequest -> BillingFeedback.InvalidPurchase
        is BillingBackendException.ObfuscatedAccountMismatch -> BillingFeedback.ObfuscatedAccountMismatch
        is BillingBackendException.TokenAlreadyOwnedByOtherAccount -> BillingFeedback.TokenOwnedByOtherAccount
        is BillingBackendException.Unauthorized -> BillingFeedback.Unauthorized
        is BillingBackendException.AppCheckFailed -> BillingFeedback.AppCheckFailed
        is BillingBackendException.EmailNotVerified -> BillingFeedback.EmailNotVerified
        is BillingBackendException.GooglePlayApiError -> BillingFeedback.GooglePlayApiError
        is BillingBackendException.ServiceUnavailable -> BillingFeedback.ServiceUnavailable
        is BillingBackendException.Timeout -> BillingFeedback.Timeout
        is BillingBackendException.NetworkError -> BillingFeedback.NetworkError
        else -> BillingFeedback.VerificationRejected
    }

    fun release() {
        pendingRetryVerifications = emptyList()
        billingGateway.endConnection()
    }
}
