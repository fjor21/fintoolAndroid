package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume

private const val BILLING_TAG = "PlayBillingMgr"

/**
 * Immutable snapshot of a Google Play subscription offer backed by real `ProductDetails`.
 * Never stores fabricated store prices.
 */
data class PlayProductOffer(
    val productId: String,
    val basePlanId: String,
    val offerToken: String,
    val formattedPrice: String,
    val priceAmountMicros: Long,
    val priceCurrencyCode: String,
    val billingPeriodIso: String,
    val freeTrialPeriodIso: String? = null,
)

/**
 * Minimal Play purchase record passed to the backend verifier.
 * Security rule: NEVER log `purchaseToken`.
 */
data class PlayPurchaseRecord(
    val purchaseToken: String,
    val productId: String,
    val basePlanId: String? = null,
    val purchaseState: PlayPurchaseState,
    val isAcknowledged: Boolean = false,
)

enum class PlayPurchaseState {
    PURCHASED,
    PENDING,
    UNSPECIFIED,
}

enum class PlayBillingErrorCode {
    PLAY_UNAVAILABLE,
    SERVICE_DISCONNECTED,
    NETWORK_ERROR,
    PRODUCT_UNAVAILABLE,
    ITEM_ALREADY_OWNED,
    USER_CANCELED,
    DEVELOPER_ERROR,
    UNKNOWN,
}

sealed interface PlayPurchaseUpdate {
    data class PurchasesReceived(val purchases: List<PlayPurchaseRecord>) : PlayPurchaseUpdate
    data object UserCanceled : PlayPurchaseUpdate
    data class Error(val code: PlayBillingErrorCode) : PlayPurchaseUpdate
}

/**
 * Abstraction over Google Play `BillingClient` so billing flows stay fully unit-testable in JVM tests.
 */
interface PlayBillingGateway {
    val purchaseUpdates: SharedFlow<PlayPurchaseUpdate>
    suspend fun querySubscriptionOffers(): Result<List<PlayProductOffer>>
    suspend fun launchPurchase(
        activity: Activity,
        offer: PlayProductOffer,
        firebaseUid: String,
    ): Result<Unit>
    suspend fun queryExistingPurchases(): Result<List<PlayPurchaseRecord>>
    fun endConnection()
}

/**
 * Non-reversible SHA-256 hash of the Firebase UID used for `obfuscatedAccountId`.
 * Matches backend `hashFirebaseUid(uid)` (`sha256(utf8)` -> 64 lowercase hex chars).
 * Prevents cross-account purchase-token theft without sending raw UID or PII to Play Billing.
 */
fun hashObfuscatedAccountId(firebaseUid: String): String {
    require(firebaseUid.isNotBlank()) { "Firebase UID must not be blank" }
    val digest = MessageDigest.getInstance("SHA-256").digest(firebaseUid.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(Locale.US, it) }
}

/**
 * Native Google Play Billing Library wrapper (PBL 9.x).
 *
 * Security & lifecycle design:
 * - Uses `enableAutoServiceReconnection()` and `PendingPurchasesParams`.
 * - Does NOT call `acknowledgePurchase` client-side because the FinanTool backend verifies and
 *   acknowledges purchases server-side via Google Play Developer API.
 * - Never logs `purchaseToken` or `obfuscatedAccountId`.
 */
class PlayBillingManager(
    context: Context,
) : PlayBillingGateway {

    private val _purchaseUpdates = MutableSharedFlow<PlayPurchaseUpdate>(extraBufferCapacity = 8)
    override val purchaseUpdates: SharedFlow<PlayPurchaseUpdate> = _purchaseUpdates.asSharedFlow()

    private var cachedProductDetails: ProductDetails? = null

    /**
     * Temporary basePlanId captured exclusively when [launchPurchase] starts a checkout in this session.
     * Always `null` initially and cleared after handling the callback or ending the connection so cold
     * or restored Play callbacks are never mislabeled as `monthly`.
     */
    @Volatile
    private var pendingCheckoutBasePlanId: String? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        val activeSelection = pendingCheckoutBasePlanId
        pendingCheckoutBasePlanId = null
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val matching = purchases.orEmpty()
                    .filter { it.products.contains(BillingCatalog.PRODUCT_ID_PREMIUM) }
                val mapped = matching.map { purchase ->
                    resolveCallbackPurchaseRecord(
                        purchaseToken = purchase.purchaseToken,
                        purchaseState = mapPurchaseState(purchase.purchaseState),
                        isAcknowledged = purchase.isAcknowledged,
                        activeCheckoutBasePlanId = activeSelection,
                        matchingPurchaseCount = matching.size,
                    )
                }
                if (mapped.isNotEmpty()) {
                    _purchaseUpdates.tryEmit(PlayPurchaseUpdate.PurchasesReceived(mapped))
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _purchaseUpdates.tryEmit(PlayPurchaseUpdate.UserCanceled)
            }
            else -> {
                val err = mapResponseCode(billingResult.responseCode)
                Log.w(BILLING_TAG, "Play purchase update error code=${billingResult.responseCode}")
                _purchaseUpdates.tryEmit(PlayPurchaseUpdate.Error(err))
            }
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    private suspend fun ensureConnected(): BillingResult {
        if (billingClient.isReady) {
            return BillingResult.newBuilder()
                .setResponseCode(BillingClient.BillingResponseCode.OK)
                .build()
        }
        return suspendCancellableCoroutine { cont ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result)
                }

                override fun onBillingServiceDisconnected() {
                    // enableAutoServiceReconnection() handles reconnecting automatically on subsequent calls.
                    Log.w(BILLING_TAG, "Billing service disconnected")
                }
            })
        }
    }

    override suspend fun querySubscriptionOffers(): Result<List<PlayProductOffer>> {
        val connResult = ensureConnected()
        if (connResult.responseCode != BillingClient.BillingResponseCode.OK) {
            return Result.failure(PlayBillingException(mapResponseCode(connResult.responseCode)))
        }

        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingCatalog.PRODUCT_ID_PREMIUM)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        return suspendCancellableCoroutine { cont ->
            billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsResult ->
                if (!cont.isActive) return@queryProductDetailsAsync
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(BILLING_TAG, "queryProductDetailsAsync failed code=${billingResult.responseCode}")
                    cont.resume(Result.failure(PlayBillingException(mapResponseCode(billingResult.responseCode))))
                    return@queryProductDetailsAsync
                }

                val productDetails = productDetailsResult.productDetailsList
                    .firstOrNull { it.productId == BillingCatalog.PRODUCT_ID_PREMIUM }

                if (productDetails == null) {
                    Log.w(
                        BILLING_TAG,
                        "Subscription product unavailable unfetched=${productDetailsResult.unfetchedProductList.size}"
                    )
                    cont.resume(Result.failure(PlayBillingException(PlayBillingErrorCode.PRODUCT_UNAVAILABLE)))
                    return@queryProductDetailsAsync
                }

                cachedProductDetails = productDetails
                val offers = extractBasePlanOffers(productDetails)
                if (offers.isEmpty()) {
                    cont.resume(Result.failure(PlayBillingException(PlayBillingErrorCode.PRODUCT_UNAVAILABLE)))
                } else {
                    cont.resume(Result.success(offers))
                }
            }
        }
    }

    override suspend fun launchPurchase(
        activity: Activity,
        offer: PlayProductOffer,
        firebaseUid: String,
    ): Result<Unit> {
        val details = cachedProductDetails
            ?: return Result.failure(PlayBillingException(PlayBillingErrorCode.PRODUCT_UNAVAILABLE))

        val connResult = ensureConnected()
        if (connResult.responseCode != BillingClient.BillingResponseCode.OK) {
            return Result.failure(PlayBillingException(mapResponseCode(connResult.responseCode)))
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offer.offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .setObfuscatedAccountId(hashObfuscatedAccountId(firebaseUid))
            .build()

        pendingCheckoutBasePlanId = offer.basePlanId.takeIf { it in BillingCatalog.ALLOWED_BASE_PLANS }
        val result = billingClient.launchBillingFlow(activity, flowParams)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) {
            Result.success(Unit)
        } else {
            pendingCheckoutBasePlanId = null
            Log.w(BILLING_TAG, "launchBillingFlow failed code=${result.responseCode}")
            Result.failure(PlayBillingException(mapResponseCode(result.responseCode)))
        }
    }

    override suspend fun queryExistingPurchases(): Result<List<PlayPurchaseRecord>> {
        val connResult = ensureConnected()
        if (connResult.responseCode != BillingClient.BillingResponseCode.OK) {
            return Result.failure(PlayBillingException(mapResponseCode(connResult.responseCode)))
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        return suspendCancellableCoroutine { cont ->
            billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
                if (!cont.isActive) return@queryPurchasesAsync
                if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(BILLING_TAG, "queryPurchasesAsync failed code=${billingResult.responseCode}")
                    cont.resume(Result.failure(PlayBillingException(mapResponseCode(billingResult.responseCode))))
                    return@queryPurchasesAsync
                }

                val mapped = purchases
                    .filter { it.products.contains(BillingCatalog.PRODUCT_ID_PREMIUM) }
                    .map { purchase ->
                        PlayPurchaseRecord(
                            purchaseToken = purchase.purchaseToken,
                            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                            // Play Billing `Purchase` does not expose basePlanId on restore;
                            // omit it (`null`) so the backend resolves the authoritative basePlanId.
                            basePlanId = null,
                            purchaseState = mapPurchaseState(purchase.purchaseState),
                            isAcknowledged = purchase.isAcknowledged,
                        )
                    }
                cont.resume(Result.success(mapped))
            }
        }
    }

    override fun endConnection() {
        pendingCheckoutBasePlanId = null
        try {
            billingClient.endConnection()
        } catch (_: Exception) {
            // Safe teardown
        }
    }

    private fun extractBasePlanOffers(details: ProductDetails): List<PlayProductOffer> {
        val rawOffers = details.subscriptionOfferDetails.orEmpty()
        return BillingCatalog.ALLOWED_BASE_PLANS.mapNotNull { targetBasePlan ->
            val offer = rawOffers
                .filter { it.basePlanId == targetBasePlan }
                // Prefer the standard base-plan offer (no offerId) when multiple offers exist.
                .sortedBy { if (it.offerId == null) 0 else 1 }
                .firstOrNull()
                ?: return@mapNotNull null

            val phases = offer.pricingPhases.pricingPhaseList
            val recurringPhase = phases.lastOrNull() ?: return@mapNotNull null
            val trialPhase = phases.firstOrNull { it.priceAmountMicros == 0L }

            PlayProductOffer(
                productId = details.productId,
                basePlanId = offer.basePlanId,
                offerToken = offer.offerToken,
                formattedPrice = recurringPhase.formattedPrice,
                priceAmountMicros = recurringPhase.priceAmountMicros,
                priceCurrencyCode = recurringPhase.priceCurrencyCode,
                billingPeriodIso = recurringPhase.billingPeriod,
                freeTrialPeriodIso = trialPhase?.billingPeriod,
            )
        }
    }

    private fun mapPurchaseState(state: Int): PlayPurchaseState = when (state) {
        Purchase.PurchaseState.PURCHASED -> PlayPurchaseState.PURCHASED
        Purchase.PurchaseState.PENDING -> PlayPurchaseState.PENDING
        else -> PlayPurchaseState.UNSPECIFIED
    }

    private fun mapResponseCode(code: Int): PlayBillingErrorCode = when (code) {
        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
        BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED,
        -> PlayBillingErrorCode.PLAY_UNAVAILABLE
        BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
        -> PlayBillingErrorCode.SERVICE_DISCONNECTED
        BillingClient.BillingResponseCode.NETWORK_ERROR -> PlayBillingErrorCode.NETWORK_ERROR
        BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> PlayBillingErrorCode.PRODUCT_UNAVAILABLE
        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PlayBillingErrorCode.ITEM_ALREADY_OWNED
        BillingClient.BillingResponseCode.USER_CANCELED -> PlayBillingErrorCode.USER_CANCELED
        BillingClient.BillingResponseCode.DEVELOPER_ERROR -> PlayBillingErrorCode.DEVELOPER_ERROR
        else -> PlayBillingErrorCode.UNKNOWN
    }
}

class PlayBillingException(val code: PlayBillingErrorCode) : Exception(code.name)

/**
 * Pure mapper used by `PurchasesUpdatedListener` so active checkout callbacks attach the verified
 * `basePlanId` ONLY when a single purchase matches an in-flight checkout; cold deliveries (e.g. a
 * previously PENDING purchase confirmed after process restart) or ambiguous multi-purchase callbacks
 * always pass `basePlanId = null` so the backend resolves the authoritative base plan.
 */
internal fun resolveCallbackPurchaseRecord(
    purchaseToken: String,
    purchaseState: PlayPurchaseState,
    isAcknowledged: Boolean,
    activeCheckoutBasePlanId: String?,
    matchingPurchaseCount: Int,
): PlayPurchaseRecord {
    val reliableBasePlanId = if (
        matchingPurchaseCount == 1 &&
        activeCheckoutBasePlanId != null &&
        activeCheckoutBasePlanId in BillingCatalog.ALLOWED_BASE_PLANS
    ) {
        activeCheckoutBasePlanId
    } else {
        null
    }
    return PlayPurchaseRecord(
        purchaseToken = purchaseToken,
        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
        basePlanId = reliableBasePlanId,
        purchaseState = purchaseState,
        isAcknowledged = isAcknowledged,
    )
}
