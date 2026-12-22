package com.example

import android.app.Activity
import com.example.data.billing.BillingBackendClient
import com.example.data.billing.BillingBackendException
import com.example.data.billing.BillingCatalog
import com.example.data.billing.BillingRepository
import com.example.data.billing.PlayBillingErrorCode
import com.example.data.billing.PlayBillingException
import com.example.data.billing.PlayBillingGateway
import com.example.data.billing.PlayProductOffer
import com.example.data.billing.PlayPurchaseRecord
import com.example.data.billing.PlayPurchaseState
import com.example.data.billing.PlayPurchaseUpdate
import com.example.data.billing.SubscriptionLifecycleStatus
import com.example.data.billing.hashObfuscatedAccountId
import com.example.data.firebase.AuthTokenProvider
import com.example.data.model.PlanTier
import com.example.data.network.BackendApiFactory
import com.example.data.network.HEADER_APP_CHECK
import com.example.data.network.HEADER_AUTHORIZATION
import com.example.data.network.PlayBillingStatusResponse
import com.example.ui.BillingController
import com.example.ui.BillingFeedback
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Sprint4BBillingTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    // --- Test Fakes ---

    private class FakeTokenProvider(
        private val idToken: String? = "firebase-id-v1",
        private val refreshedIdToken: String? = "firebase-id-v2",
        private val appCheckToken: String? = "appcheck-v1",
        private val refreshedAppCheckToken: String? = "appcheck-v2",
        var emailVerified: Boolean = true,
    ) : AuthTokenProvider {
        var forcedIdRefreshCount = 0

        override suspend fun getIdToken(forceRefresh: Boolean): String? =
            if (forceRefresh) {
                forcedIdRefreshCount++
                refreshedIdToken
            } else {
                idToken
            }

        override suspend fun getAppCheckToken(forceRefresh: Boolean): String? =
            if (forceRefresh) refreshedAppCheckToken else appCheckToken

        override fun isEmailVerified(): Boolean = emailVerified
    }

    private class FakePlayBillingGateway(
        var offersResult: Result<List<PlayProductOffer>> = Result.success(
            listOf(
                PlayProductOffer(
                    productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                    basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
                    offerToken = "offer-monthly",
                    formattedPrice = "7,99 €",
                    priceAmountMicros = 7_990_000L,
                    priceCurrencyCode = "EUR",
                    billingPeriodIso = "P1M",
                ),
                PlayProductOffer(
                    productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                    basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
                    offerToken = "offer-annual",
                    formattedPrice = "59,99 €",
                    priceAmountMicros = 59_990_000L,
                    priceCurrencyCode = "EUR",
                    billingPeriodIso = "P1Y",
                ),
            )
        ),
        var launchResult: Result<Unit> = Result.success(Unit),
        var existingPurchasesResult: Result<List<PlayPurchaseRecord>> = Result.success(emptyList()),
    ) : PlayBillingGateway {
        private val _updates = MutableSharedFlow<PlayPurchaseUpdate>(extraBufferCapacity = 8)
        override val purchaseUpdates: SharedFlow<PlayPurchaseUpdate> = _updates.asSharedFlow()

        var lastLaunchedOffer: PlayProductOffer? = null
        var lastLaunchedUid: String? = null
        var endConnectionCalls = 0

        override suspend fun querySubscriptionOffers(): Result<List<PlayProductOffer>> = offersResult

        override suspend fun launchPurchase(
            activity: Activity,
            offer: PlayProductOffer,
            firebaseUid: String,
        ): Result<Unit> {
            lastLaunchedOffer = offer
            lastLaunchedUid = firebaseUid
            return launchResult
        }

        override suspend fun queryExistingPurchases(): Result<List<PlayPurchaseRecord>> = existingPurchasesResult

        override fun endConnection() {
            endConnectionCalls++
        }

        suspend fun emitUpdate(update: PlayPurchaseUpdate) {
            _updates.emit(update)
        }
    }

    private class FakeBillingBackendClient(
        override val isConfigured: Boolean = true,
        var statusResult: Result<PlayBillingStatusResponse> = Result.success(
            PlayBillingStatusResponse(planTier = "FREE", isPremium = false, status = "FREE", aiDailyLimit = 5)
        ),
        var verifyHandler: suspend (String, String, String) -> Result<PlayBillingStatusResponse> = { _, productId, basePlanId ->
            Result.success(
                PlayBillingStatusResponse(
                    planTier = "PREMIUM",
                    isPremium = true,
                    status = "ACTIVE",
                    productId = productId,
                    basePlanId = basePlanId,
                    autoRenewing = true,
                    expiryTime = "2027-01-22T00:00:00Z",
                    acknowledged = true,
                    aiDailyLimit = 50,
                )
            )
        },
    ) : BillingBackendClient {
        val verifyCalls = mutableListOf<Triple<String, String, String>>()
        var statusCallCount = 0

        override suspend fun fetchStatus(): Result<PlayBillingStatusResponse> {
            statusCallCount++
            return statusResult
        }

        override suspend fun verifyPurchase(
            purchaseToken: String,
            productId: String,
            basePlanId: String,
        ): Result<PlayBillingStatusResponse> {
            verifyCalls.add(Triple(purchaseToken, productId, basePlanId))
            return verifyHandler(purchaseToken, productId, basePlanId)
        }
    }

    private fun buildRepo(
        tokenProvider: FakeTokenProvider = FakeTokenProvider(),
        configured: Boolean = true,
        readTimeoutSeconds: Long = 5L,
    ): BillingRepository {
        val api = BackendApiFactory.createForTesting(
            baseUrl = server.url("/").toString(),
            readTimeoutSeconds = readTimeoutSeconds,
        )
        return BillingRepository(
            api = if (configured) api else null,
            tokenProvider = tokenProvider,
            configured = configured,
        )
    }

    private fun buildController(
        uid: String = "user-alice",
        gateway: FakePlayBillingGateway = FakePlayBillingGateway(),
        backend: FakeBillingBackendClient = FakeBillingBackendClient(),
        onEntitlementUpdated: () -> Unit = {},
        scope: kotlinx.coroutines.CoroutineScope,
    ): BillingController = BillingController(
        firebaseUid = uid,
        billingGateway = gateway,
        billingBackend = backend,
        scope = scope,
        onEntitlementUpdated = onEntitlementUpdated,
    )

    // =========================================================================
    // REPOSITORY + MOCKWEBSERVER TESTS
    // =========================================================================

    @Test
    fun repository_verifyPurchase_sendsExactContractAndHeaders() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "planTier": "PREMIUM",
                  "isPremium": true,
                  "status": "ACTIVE",
                  "productId": "finantool_premium",
                  "basePlanId": "annual",
                  "autoRenewing": true,
                  "expiryTime": "2027-12-22T00:00:00Z",
                  "acknowledged": true,
                  "aiDailyLimit": 50
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val result = repo.verifyPurchase("tok_secret_123", "finantool_premium", "annual")
        assertTrue(result.isSuccess)
        val resp = result.getOrThrow()
        assertEquals("PREMIUM", resp.planTier)
        assertEquals(true, resp.isPremium)
        assertEquals("ACTIVE", resp.status)
        assertEquals("annual", resp.basePlanId)
        assertEquals(50, resp.aiDailyLimit)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/billing/google-play/verify", req.path)
        assertEquals("Bearer firebase-id-v1", req.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v1", req.getHeader(HEADER_APP_CHECK))
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"purchaseToken\":\"tok_secret_123\""))
        assertTrue(body.contains("\"productId\":\"finantool_premium\""))
        assertTrue(body.contains("\"basePlanId\":\"annual\""))
    }

    @Test
    fun repository_http401_refreshesTokenOnceAndRetries() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":"TOKEN_EXPIRED"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"planTier":"FREE","isPremium":false,"status":"FREE","aiDailyLimit":5}"""
            )
        )

        val tokens = FakeTokenProvider()
        val repo = buildRepo(tokenProvider = tokens)
        val result = repo.fetchStatus()
        assertTrue(result.isSuccess)
        assertEquals(1, tokens.forcedIdRefreshCount)
        assertEquals(2, server.requestCount)
        server.takeRequest()
        val retryReq = server.takeRequest()
        assertEquals("Bearer firebase-id-v2", retryReq.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v2", retryReq.getHeader(HEADER_APP_CHECK))
    }

    @Test
    fun repository_maps400_401_403_409_503_andTimeout() = runTest {
        val repo = buildRepo(readTimeoutSeconds = 1L)

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"code":"INVALID_TOKEN"}"""))
        assertTrue(repo.verifyPurchase("bad", "finantool_premium", "monthly").exceptionOrNull() is BillingBackendException.BadRequest)

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.Unauthorized)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"APP_CHECK_FAILED"}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.AppCheckFailed)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"EMAIL_NOT_VERIFIED"}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.EmailNotVerified)

        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"code":"TOKEN_ALREADY_LINKED"}"""))
        assertTrue(
            repo.verifyPurchase("tok_taken", "finantool_premium", "monthly").exceptionOrNull()
                is BillingBackendException.TokenAlreadyOwnedByOtherAccount
        )

        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"code":"PLAY_API_UNAVAILABLE"}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.ServiceUnavailable)

        server.enqueue(
            MockResponse().setResponseCode(200).setBodyDelay(2, TimeUnit.SECONDS).setBody("""{"planTier":"FREE"}""")
        )
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.Timeout)
    }

    @Test
    fun repository_unconfigured_sendsZeroRequests() = runTest {
        val repo = buildRepo(configured = false)
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.BackendNotConfigured)
        assertTrue(
            repo.verifyPurchase("tok", "finantool_premium", "monthly").exceptionOrNull()
                is BillingBackendException.BackendNotConfigured
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun obfuscatedAccountId_isNonReversibleSha256AndUniquePerUid() {
        val hashAlice = hashObfuscatedAccountId("uid-alice-123")
        val hashBob = hashObfuscatedAccountId("uid-bob-456")
        assertEquals(64, hashAlice.length)
        assertFalse(hashAlice.contains("alice"))
        assertNotEquals(hashAlice, hashBob)
        assertEquals(hashAlice, hashObfuscatedAccountId("uid-alice-123"))
    }

    @Test
    fun annualSavingsPercent_calculatedStrictlyFromPlayMicros() {
        // 7.99 * 12 = 95.88; (1 - 59.99 / 95.88) * 100 = 37.43% -> 37%
        assertEquals(37, BillingCatalog.computeAnnualSavingsPercent(7_990_000L, 59_990_000L))
        assertEquals(null, BillingCatalog.computeAnnualSavingsPercent(null, 59_990_000L))
        assertEquals(null, BillingCatalog.computeAnnualSavingsPercent(0L, 59_990_000L))
    }

    // =========================================================================
    // BILLING CONTROLLER TESTS
    // =========================================================================

    @Test
    fun controller_queryOffers_loadsMonthlyAndAnnualAndComputesSavings() = runTest(UnconfinedTestDispatcher()) {
        val controller = buildController(scope = backgroundScope)
        controller.refreshOffers()

        val state = controller.uiState.value
        assertTrue(state.isPlayStoreAvailable)
        assertEquals("7,99 €", state.monthlyOffer?.formattedPrice)
        assertEquals("59,99 €", state.annualOffer?.formattedPrice)
        assertEquals(37, state.annualSavingsPercent)

        controller.selectBasePlan(BillingCatalog.BASE_PLAN_MONTHLY)
        assertEquals("monthly", controller.uiState.value.selectedBasePlanId)
        controller.selectBasePlan(BillingCatalog.BASE_PLAN_ANNUAL)
        assertEquals("annual", controller.uiState.value.selectedBasePlanId)
    }

    @Test
    fun controller_purchaseConfirmed_freeToPremiumAndRefreshesAiQuota() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient()
        var aiRefreshCount = 0
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val controller = buildController(
            uid = "uid-1",
            gateway = gateway,
            backend = backend,
            onEntitlementUpdated = { aiRefreshCount++ },
            scope = backgroundScope,
        )

        controller.refreshAll()
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)

        controller.selectBasePlan(BillingCatalog.BASE_PLAN_ANNUAL)
        controller.launchSelectedPurchase(activity)
        assertEquals("annual", gateway.lastLaunchedOffer?.basePlanId)
        assertEquals("uid-1", gateway.lastLaunchedUid)

        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(
                    PlayPurchaseRecord(
                        purchaseToken = "tok-annual-ok",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
                        purchaseState = PlayPurchaseState.PURCHASED,
                    )
                )
            )
        )

        val state = controller.uiState.value
        assertEquals(PlanTier.PREMIUM, state.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.ACTIVE, state.subscriptionStatus)
        assertEquals(50, state.aiDailyLimit)
        assertEquals(BillingFeedback.PurchaseSuccess, state.feedback)
        assertEquals(1, aiRefreshCount)
        assertEquals(1, backend.verifyCalls.size)
    }

    @Test
    fun controller_pendingPurchase_neverGrantsPremium() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient()
        val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)

        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(
                    PlayPurchaseRecord(
                        purchaseToken = "tok-pending",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
                        purchaseState = PlayPurchaseState.PENDING,
                    )
                )
            )
        )

        val state = controller.uiState.value
        assertEquals(PlanTier.FREE, state.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.PENDING, state.subscriptionStatus)
        assertEquals(BillingFeedback.PurchasePending, state.feedback)
        assertTrue(backend.verifyCalls.isEmpty())
    }

    @Test
    fun controller_canceledAndNetworkErrorAndTokenConflict_keepFree() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient(
            verifyHandler = { _, _, _ ->
                Result.failure(BillingBackendException.TokenAlreadyOwnedByOtherAccount)
            }
        )
        val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)

        gateway.emitUpdate(PlayPurchaseUpdate.UserCanceled)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.PurchaseCanceled, controller.uiState.value.feedback)

        gateway.emitUpdate(PlayPurchaseUpdate.Error(PlayBillingErrorCode.NETWORK_ERROR))
        assertEquals(BillingFeedback.NetworkError, controller.uiState.value.feedback)

        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(
                    PlayPurchaseRecord("tok-stolen", BillingCatalog.PRODUCT_ID_PREMIUM, "monthly", PlayPurchaseState.PURCHASED)
                )
            )
        )
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.TokenOwnedByOtherAccount, controller.uiState.value.feedback)
    }

    @Test
    fun controller_restorePurchases_verifiesExistingAndUpdatesQuota() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway(
            existingPurchasesResult = Result.success(
                listOf(
                    PlayPurchaseRecord(
                        purchaseToken = "tok-restored-monthly",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
                        purchaseState = PlayPurchaseState.PURCHASED,
                    )
                )
            )
        )
        val backend = FakeBillingBackendClient()
        var aiRefreshCount = 0
        val controller = buildController(
            gateway = gateway,
            backend = backend,
            onEntitlementUpdated = { aiRefreshCount++ },
            scope = backgroundScope,
        )

        controller.restorePurchases()
        assertEquals(PlanTier.PREMIUM, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.RestoreSuccess, controller.uiState.value.feedback)
        assertEquals(1, backend.verifyCalls.size)
        assertEquals(1, aiRefreshCount)
    }

    @Test
    fun controller_canceledActiveVsExpiredRevoked_transitionsCorrectly() = runTest(UnconfinedTestDispatcher()) {
        val backend = FakeBillingBackendClient(
            statusResult = Result.success(
                PlayBillingStatusResponse(
                    planTier = "PREMIUM",
                    isPremium = true,
                    status = "CANCELED",
                    basePlanId = "monthly",
                    autoRenewing = false,
                    expiryTime = "2027-01-15T00:00:00Z",
                    aiDailyLimit = 50,
                )
            )
        )
        var aiRefreshCount = 0
        val controller = buildController(backend = backend, onEntitlementUpdated = { aiRefreshCount++ }, scope = backgroundScope)

        // Canceled but still within paid period -> remains PREMIUM
        controller.refreshStatus()
        assertEquals(PlanTier.PREMIUM, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.CANCELED, controller.uiState.value.subscriptionStatus)
        assertEquals(1, aiRefreshCount)

        // Expired -> drops to FREE and triggers AI quota refresh
        backend.statusResult = Result.success(
            PlayBillingStatusResponse(planTier = "FREE", isPremium = false, status = "EXPIRED", aiDailyLimit = 5)
        )
        controller.refreshStatus()
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.EXPIRED, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)
        assertEquals(2, aiRefreshCount)

        // Grace period -> PREMIUM; Revoked -> FREE
        backend.statusResult = Result.success(
            PlayBillingStatusResponse(planTier = "PREMIUM", isPremium = true, status = "IN_GRACE_PERIOD", aiDailyLimit = 50)
        )
        controller.refreshStatus()
        assertEquals(PlanTier.PREMIUM, controller.uiState.value.activePlanTier)

        backend.statusResult = Result.success(
            PlayBillingStatusResponse(planTier = "FREE", isPremium = false, status = "REVOKED", aiDailyLimit = 5)
        )
        controller.refreshStatus()
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
    }

    @Test
    fun controller_accountSwitch_isolatesEntitlementPerFirebaseUid() = runTest(UnconfinedTestDispatcher()) {
        val aliceBackend = FakeBillingBackendClient(
            statusResult = Result.success(
                PlayBillingStatusResponse(planTier = "PREMIUM", isPremium = true, status = "ACTIVE", aiDailyLimit = 50)
            )
        )
        val aliceGateway = FakePlayBillingGateway()
        val aliceCtrl = buildController(uid = "alice", gateway = aliceGateway, backend = aliceBackend, scope = backgroundScope)
        aliceCtrl.refreshStatus()
        assertEquals(PlanTier.PREMIUM, aliceCtrl.uiState.value.activePlanTier)
        aliceCtrl.release()
        assertEquals(1, aliceGateway.endConnectionCalls)

        val bobBackend = FakeBillingBackendClient(
            statusResult = Result.success(
                PlayBillingStatusResponse(planTier = "FREE", isPremium = false, status = "FREE", aiDailyLimit = 5)
            )
        )
        val bobCtrl = buildController(uid = "bob", gateway = FakePlayBillingGateway(), backend = bobBackend, scope = backgroundScope)
        bobCtrl.refreshStatus()
        assertEquals(PlanTier.FREE, bobCtrl.uiState.value.activePlanTier)
    }

    @Test
    fun legacyHomebuyerKitAndBundle_remainPreservedNonDestructively() {
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.HOMEBUYER_KIT, PlanTier.HOMEBUYER_KIT))
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.BUNDLE, PlanTier.PREMIUM))
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.BUNDLE, PlanTier.HOMEBUYER_KIT))
        assertFalse(BillingCatalog.hasActiveFeature(PlanTier.FREE, PlanTier.PREMIUM))
    }
}
