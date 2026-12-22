package com.example

import android.app.Activity
import com.example.data.ai.AiUsageSnapshot
import com.example.data.billing.BillingBackendClient
import com.example.data.billing.BillingBackendException
import com.example.data.billing.BillingCatalog
import com.example.data.billing.BillingRepository
import com.example.data.billing.IsoDateTimeParser
import com.example.data.billing.NormalizedSubscriptionState
import com.example.data.billing.PlayBillingErrorCode
import com.example.data.billing.PlayBillingGateway
import com.example.data.billing.PlayProductOffer
import com.example.data.billing.PlayPurchaseRecord
import com.example.data.billing.PlayPurchaseState
import com.example.data.billing.PlayPurchaseUpdate
import com.example.data.billing.SubscriptionLifecycleStatus
import com.example.data.billing.hashObfuscatedAccountId
import com.example.data.billing.resolveCallbackPurchaseRecord
import com.example.data.firebase.AiAssistantRepository
import com.example.data.firebase.AuthTokenProvider
import com.example.data.model.PlanTier
import com.example.data.network.BackendApiFactory
import com.example.data.network.BackendEntitlementsDto
import com.example.data.network.GooglePlaySubscriptionDto
import com.example.data.network.HEADER_APP_CHECK
import com.example.data.network.HEADER_AUTHORIZATION
import com.example.data.network.PlayBillingStatusResponse
import com.example.data.network.PlayVerifyPurchaseResponse
import com.example.ui.BillingController
import com.example.ui.BillingFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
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

    // --- Test Fakes & Builders ---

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

        var launchCallCount = 0
        var lastLaunchedOffer: PlayProductOffer? = null
        var lastLaunchedUid: String? = null
        var endConnectionCalls = 0

        override suspend fun querySubscriptionOffers(): Result<List<PlayProductOffer>> = offersResult

        override suspend fun launchPurchase(
            activity: Activity,
            offer: PlayProductOffer,
            firebaseUid: String,
        ): Result<Unit> {
            launchCallCount++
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

    private fun sampleFreeStatus(emailVerified: Boolean = true) = PlayBillingStatusResponse(
        ok = true,
        uid = "uid-test",
        emailVerified = emailVerified,
        plan = "FREE",
        planTier = "FREE",
        dailyAiLimit = 5,
        hasPremium = false,
        subscriptionStatus = "none",
        cancelAtPeriodEnd = false,
        currentPeriodEnd = null,
        entitlements = BackendEntitlementsDto(hasPremium = false, dailyAiLimit = 5),
        googlePlaySubscription = null,
        source = "firestore",
    )

    private fun sampleActiveVerify(
        basePlanId: String = BillingCatalog.BASE_PLAN_ANNUAL,
        status: String = "active",
        googlePlayState: String = "SUBSCRIPTION_STATE_ACTIVE",
        entitled: Boolean = true,
        cancelAtPeriodEnd: Boolean = false,
        autoRenewEnabled: Boolean = true,
        expiryIso: String = "2027-12-22T00:00:00Z",
        isTestPurchase: Boolean = false,
    ) = PlayVerifyPurchaseResponse(
        ok = true,
        uid = "uid-test",
        entitled = entitled,
        acknowledged = true,
        plan = if (entitled) "PREMIUM" else "FREE",
        planTier = if (entitled) "PREMIUM" else "FREE",
        dailyAiLimit = if (entitled) 50 else 5,
        subscriptionStatus = status,
        cancelAtPeriodEnd = cancelAtPeriodEnd,
        currentPeriodEnd = expiryIso,
        entitlements = BackendEntitlementsDto(hasPremium = entitled, dailyAiLimit = if (entitled) 50 else 5),
        googlePlaySubscription = GooglePlaySubscriptionDto(
            provider = "google_play",
            packageName = "com.aistudio.finantool.kxrvpm",
            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
            basePlanId = basePlanId,
            status = status,
            googlePlayState = googlePlayState,
            active = entitled,
            autoRenewEnabled = autoRenewEnabled,
            cancelAtPeriodEnd = cancelAtPeriodEnd,
            acknowledgementState = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
            startTime = "2026-12-22T00:00:00Z",
            expiryTime = expiryIso,
            currentPeriodEnd = expiryIso,
            latestOrderId = "GPA.3300-1111-2222-33333",
            purchaseTokenHash = "a".repeat(64),
            isTestPurchase = isTestPurchase,
            lastVerifiedAt = "2026-12-22T00:01:00Z",
            lastNotificationType = null,
            lastEventTimeMillis = null,
        ),
        source = "google_play_verify",
    )

    private fun sampleActiveStatus(
        basePlanId: String = BillingCatalog.BASE_PLAN_ANNUAL,
        status: String = "active",
        googlePlayState: String = "SUBSCRIPTION_STATE_ACTIVE",
        hasPremium: Boolean = true,
        cancelAtPeriodEnd: Boolean = false,
        autoRenewEnabled: Boolean = true,
        expiryIso: String = "2027-12-22T00:00:00Z",
        emailVerified: Boolean = true,
    ) = PlayBillingStatusResponse(
        ok = true,
        uid = "uid-test",
        emailVerified = emailVerified,
        plan = if (hasPremium) "PREMIUM" else "FREE",
        planTier = if (hasPremium) "PREMIUM" else "FREE",
        dailyAiLimit = if (hasPremium) 50 else 5,
        hasPremium = hasPremium,
        subscriptionStatus = status,
        cancelAtPeriodEnd = cancelAtPeriodEnd,
        currentPeriodEnd = expiryIso,
        entitlements = BackendEntitlementsDto(hasPremium = hasPremium, dailyAiLimit = if (hasPremium) 50 else 5),
        googlePlaySubscription = GooglePlaySubscriptionDto(
            provider = "google_play",
            packageName = "com.aistudio.finantool.kxrvpm",
            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
            basePlanId = basePlanId,
            status = status,
            googlePlayState = googlePlayState,
            active = hasPremium,
            autoRenewEnabled = autoRenewEnabled,
            cancelAtPeriodEnd = cancelAtPeriodEnd,
            acknowledgementState = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
            startTime = "2026-12-22T00:00:00Z",
            expiryTime = expiryIso,
            currentPeriodEnd = expiryIso,
            latestOrderId = "GPA.3300-1111-2222-33333",
            purchaseTokenHash = "a".repeat(64),
            isTestPurchase = false,
            lastVerifiedAt = "2026-12-22T00:01:00Z",
            lastNotificationType = "SUBSCRIPTION_RENEWED",
            lastEventTimeMillis = 1797897660000L,
        ),
        source = "google_play_firestore",
    )

    private inner class FakeBillingBackendClient(
        override val isConfigured: Boolean = true,
        var emailVerified: Boolean = true,
        var statusHandler: suspend () -> Result<PlayBillingStatusResponse> = { Result.success(sampleFreeStatus()) },
        var verifyHandler: suspend (String, String, String?) -> Result<PlayVerifyPurchaseResponse> = { _, _, basePlanId ->
            Result.success(sampleActiveVerify(basePlanId = basePlanId ?: BillingCatalog.BASE_PLAN_ANNUAL))
        },
    ) : BillingBackendClient {
        val verifyCalls = mutableListOf<Triple<String, String, String?>>()
        val callSequence = mutableListOf<String>()
        var statusCallCount = 0

        override fun isEmailVerified(): Boolean = emailVerified

        override suspend fun fetchStatus(): Result<PlayBillingStatusResponse> {
            statusCallCount++
            callSequence += "status"
            return statusHandler()
        }

        override suspend fun verifyPurchase(
            purchaseToken: String,
            productId: String,
            basePlanId: String?,
        ): Result<PlayVerifyPurchaseResponse> {
            verifyCalls.add(Triple(purchaseToken, productId, basePlanId))
            callSequence += "verify"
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

    private fun buildAiRepo(tokenProvider: FakeTokenProvider = FakeTokenProvider()): AiAssistantRepository {
        val api = BackendApiFactory.createForTesting(baseUrl = server.url("/").toString())
        return AiAssistantRepository(api = api, tokenProvider = tokenProvider, configured = true)
    }

    private fun buildController(
        uid: String = "user-alice",
        gateway: FakePlayBillingGateway = FakePlayBillingGateway(),
        backend: FakeBillingBackendClient = FakeBillingBackendClient(),
        onEntitlementUpdated: () -> Unit = {},
        autoRegisterOnInit: Boolean = true,
        scope: CoroutineScope,
    ): BillingController = BillingController(
        firebaseUid = uid,
        billingGateway = gateway,
        billingBackend = backend,
        scope = scope,
        onEntitlementUpdated = onEntitlementUpdated,
        autoRegisterOnInit = autoRegisterOnInit,
    )

    // =========================================================================
    // 1. EXACT DESERIALIZATION: POST /api/v1/billing/google-play/verify
    // =========================================================================

    @Test
    fun t01_verifyPurchase_deserializesExactSprint4C1Contract() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-alice-001",
                  "entitled": true,
                  "acknowledged": true,
                  "plan": "PREMIUM",
                  "planTier": "PREMIUM",
                  "dailyAiLimit": 50,
                  "subscriptionStatus": "active",
                  "cancelAtPeriodEnd": false,
                  "currentPeriodEnd": "2027-12-22T12:34:56.000Z",
                  "entitlements": {
                    "hasPremium": true,
                    "dailyAiLimit": 50
                  },
                  "googlePlaySubscription": {
                    "provider": "google_play",
                    "packageName": "com.aistudio.finantool.kxrvpm",
                    "productId": "finantool_premium",
                    "basePlanId": "annual",
                    "status": "active",
                    "googlePlayState": "SUBSCRIPTION_STATE_ACTIVE",
                    "active": true,
                    "autoRenewEnabled": true,
                    "cancelAtPeriodEnd": false,
                    "acknowledgementState": "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                    "startTime": "2026-12-22T12:34:56.000Z",
                    "expiryTime": "2027-12-22T12:34:56.000Z",
                    "currentPeriodEnd": "2027-12-22T12:34:56.000Z",
                    "latestOrderId": "GPA.3388-0001-0002-00003",
                    "purchaseTokenHash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                    "isTestPurchase": true,
                    "lastVerifiedAt": "2026-12-22T12:35:00.000Z",
                    "lastNotificationType": "SUBSCRIPTION_PURCHASED",
                    "lastEventTimeMillis": 1797942900000
                  },
                  "source": "google_play_verify"
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val result = repo.verifyPurchase("tok_secret_123", "finantool_premium", "annual")
        assertTrue(result.isSuccess)

        val resp = result.getOrThrow()
        assertTrue(resp.ok)
        assertEquals("uid-alice-001", resp.uid)
        assertTrue(resp.entitled)
        assertTrue(resp.acknowledged)
        assertEquals("PREMIUM", resp.plan)
        assertEquals("PREMIUM", resp.planTier)
        assertEquals(50, resp.dailyAiLimit)
        assertEquals("active", resp.subscriptionStatus)
        assertFalse(resp.cancelAtPeriodEnd)
        assertEquals("2027-12-22T12:34:56.000Z", resp.currentPeriodEnd)
        assertEquals(true, resp.entitlements?.hasPremium)
        assertEquals("google_play_verify", resp.source)

        val gp = resp.googlePlaySubscription
        assertNotNull(gp)
        assertEquals("google_play", gp!!.provider)
        assertEquals("com.aistudio.finantool.kxrvpm", gp.packageName)
        assertEquals("finantool_premium", gp.productId)
        assertEquals("annual", gp.basePlanId)
        assertEquals("active", gp.status)
        assertEquals("SUBSCRIPTION_STATE_ACTIVE", gp.googlePlayState)
        assertEquals(true, gp.active)
        assertEquals(true, gp.autoRenewEnabled)
        assertEquals(false, gp.cancelAtPeriodEnd)
        assertEquals("ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED", gp.acknowledgementState)
        assertEquals("2026-12-22T12:34:56.000Z", gp.startTime)
        assertEquals("2027-12-22T12:34:56.000Z", gp.expiryTime)
        assertEquals("GPA.3388-0001-0002-00003", gp.latestOrderId)
        assertEquals(true, gp.isTestPurchase)
        assertEquals("SUBSCRIPTION_PURCHASED", gp.lastNotificationType)
        assertEquals(1797942900000L, gp.lastEventTimeMillis)

        val normalized = NormalizedSubscriptionState.fromVerifyResponse(resp)
        assertTrue(normalized.hasPremium)
        assertEquals(PlanTier.PREMIUM, normalized.planTier)
        assertEquals(SubscriptionLifecycleStatus.ACTIVE, normalized.subscriptionStatus)
        assertEquals("annual", normalized.basePlanId)
        assertTrue(normalized.acknowledged)
        assertTrue(normalized.isTestPurchase)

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

    // =========================================================================
    // 2. DESERIALIZATION: GET /api/v1/billing/status WITH googlePlaySubscription = null
    // =========================================================================

    @Test
    fun t02_billingStatus_deserializesSafelyWhenGooglePlaySubscriptionIsNull() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-free-001",
                  "emailVerified": true,
                  "plan": "FREE",
                  "planTier": "FREE",
                  "dailyAiLimit": 5,
                  "hasPremium": false,
                  "subscriptionStatus": "none",
                  "cancelAtPeriodEnd": false,
                  "currentPeriodEnd": null,
                  "entitlements": {
                    "hasPremium": false,
                    "dailyAiLimit": 5
                  },
                  "googlePlaySubscription": null,
                  "source": "firestore"
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val resp = repo.fetchStatus().getOrThrow()
        assertTrue(resp.ok)
        assertEquals("uid-free-001", resp.uid)
        assertTrue(resp.emailVerified)
        assertFalse(resp.hasPremium)
        assertNull(resp.googlePlaySubscription)
        assertNull(resp.currentPeriodEnd)

        val normalized = NormalizedSubscriptionState.fromStatusResponse(resp)
        assertFalse(normalized.hasPremium)
        assertEquals(PlanTier.FREE, normalized.planTier)
        assertEquals(SubscriptionLifecycleStatus.FREE, normalized.subscriptionStatus)
        assertNull(normalized.basePlanId)
        assertNull(normalized.expiryTime)
        assertNull(normalized.expiryEpochMillis)
        assertEquals(5, normalized.dailyAiLimit)
        assertTrue(normalized.isAuthoritative)
    }

    // =========================================================================
    // 3. DESERIALIZATION: GET /api/v1/billing/status WITH ACTIVE googlePlaySubscription
    // =========================================================================

    @Test
    fun t03_billingStatus_deserializesWithActiveGooglePlaySubscription() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-prem-002",
                  "emailVerified": true,
                  "plan": "PREMIUM",
                  "planTier": "PREMIUM",
                  "dailyAiLimit": 50,
                  "hasPremium": true,
                  "subscriptionStatus": "active",
                  "cancelAtPeriodEnd": false,
                  "currentPeriodEnd": "2027-06-01T00:00:00Z",
                  "entitlements": {
                    "hasPremium": true,
                    "dailyAiLimit": 50
                  },
                  "googlePlaySubscription": {
                    "provider": "google_play",
                    "packageName": "com.aistudio.finantool.kxrvpm",
                    "productId": "finantool_premium",
                    "basePlanId": "monthly",
                    "status": "active",
                    "googlePlayState": "SUBSCRIPTION_STATE_ACTIVE",
                    "active": true,
                    "autoRenewEnabled": true,
                    "cancelAtPeriodEnd": false,
                    "acknowledgementState": "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
                    "startTime": "2027-05-01T00:00:00Z",
                    "expiryTime": "2027-06-01T00:00:00Z",
                    "currentPeriodEnd": "2027-06-01T00:00:00Z",
                    "latestOrderId": "GPA.1111-2222-3333-44444",
                    "purchaseTokenHash": "b10a8db164e0754105b7a99be72e3fe5b10a8db164e0754105b7a99be72e3fe5",
                    "isTestPurchase": false,
                    "lastVerifiedAt": "2027-05-01T00:05:00Z",
                    "lastNotificationType": "SUBSCRIPTION_RENEWED",
                    "lastEventTimeMillis": 1809129900000
                  },
                  "source": "google_play_firestore"
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val resp = repo.fetchStatus().getOrThrow()
        val normalized = NormalizedSubscriptionState.fromStatusResponse(resp)

        assertTrue(normalized.hasPremium)
        assertEquals(PlanTier.PREMIUM, normalized.planTier)
        assertEquals(SubscriptionLifecycleStatus.ACTIVE, normalized.subscriptionStatus)
        assertEquals("SUBSCRIPTION_STATE_ACTIVE", normalized.googlePlayState)
        assertEquals("finantool_premium", normalized.productId)
        assertEquals("monthly", normalized.basePlanId)
        assertTrue(normalized.autoRenewEnabled)
        assertFalse(normalized.cancelAtPeriodEnd)
        assertEquals("2027-06-01T00:00:00Z", normalized.expiryTime)
        assertEquals(Instant.parse("2027-06-01T00:00:00Z").toEpochMilli(), normalized.expiryEpochMillis)
        assertEquals(50, normalized.dailyAiLimit)
        assertTrue(normalized.acknowledged)
    }

    // =========================================================================
    // 4. DESERIALIZATION: GET /api/v1/assistant/usage (Sprint 4C.1 real schema)
    // =========================================================================

    @Test
    fun t04_assistantUsage_deserializesExactSprint4C1Contract() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-prem-002",
                  "assistantEnabled": true,
                  "planTier": "PREMIUM",
                  "entitlements": {
                    "hasPremium": true,
                    "dailyAiLimit": 50
                  },
                  "consent": {
                    "accepted": true,
                    "policyVersion": "2026-12-v1",
                    "updatedAt": "2026-12-22T08:00:00Z"
                  },
                  "usage": {
                    "dateKey": "2026-12-22",
                    "planTier": "PREMIUM",
                    "dailyLimit": 50,
                    "usedToday": 14,
                    "reservedToday": 1,
                    "remainingToday": 35,
                    "resetAt": "2026-12-23T00:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )

        val aiRepo = buildAiRepo()
        val resp = aiRepo.fetchUsage().getOrThrow()
        assertTrue(resp.ok)
        assertEquals("uid-prem-002", resp.uid)
        assertTrue(resp.assistantEnabled)
        assertEquals("PREMIUM", resp.planTier)
        assertEquals(true, resp.entitlements?.hasPremium)
        assertEquals(true, resp.consent?.accepted)
        assertEquals("2026-12-v1", resp.consent?.policyVersion)
        assertEquals("2026-12-22T08:00:00Z", resp.consent?.updatedAt)
        assertEquals("2026-12-22", resp.usage?.dateKey)
        assertEquals(50, resp.usage?.dailyLimit)
        assertEquals(14, resp.usage?.usedToday)
        assertEquals(1, resp.usage?.reservedToday)
        assertEquals(35, resp.usage?.remainingToday)
        assertEquals("2026-12-23T00:00:00Z", resp.usage?.resetAt)

        val snapshot = AiUsageSnapshot.fromServer(resp)
        assertEquals("PREMIUM", snapshot.planTier)
        assertEquals(50, snapshot.dailyLimit)
        assertEquals(14, snapshot.usedToday)
        assertEquals(1, snapshot.reservedToday)
        assertEquals(35, snapshot.remainingToday)
        assertEquals("2026-12-23T00:00:00Z", snapshot.resetsAtUtc)
        assertTrue(snapshot.aiEnabled)
        assertTrue(snapshot.isAuthoritative)
    }

    // =========================================================================
    // 5. ISO-8601 DATE PARSING VIA java.time.Instant (WITHOUT expiryTimeMillis)
    // =========================================================================

    @Test
    fun t05_iso8601Parsing_usesJavaTimeInstantAndComputesExpiryWithoutExpiryTimeMillis() {
        val futureIso = "2028-03-15T18:30:45.123Z"
        val offsetIso = "2026-01-01T02:00:00+02:00"
        val referenceNow = Instant.parse("2026-12-22T12:00:00Z").toEpochMilli()

        val futureInstant = IsoDateTimeParser.parseInstant(futureIso)
        assertNotNull(futureInstant)
        assertEquals(Instant.parse(futureIso), futureInstant)
        assertEquals(false, IsoDateTimeParser.isExpiredAt(futureIso, referenceNow))

        val pastInstant = IsoDateTimeParser.parseInstant(offsetIso)
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), pastInstant)
        assertEquals(true, IsoDateTimeParser.isExpiredAt(offsetIso, referenceNow))

        assertNull(IsoDateTimeParser.parseInstant("not-an-iso-date"))
        assertNull(IsoDateTimeParser.parseEpochMillis(null))
        assertNull(IsoDateTimeParser.isExpiredAt("", referenceNow))

        val normalized = NormalizedSubscriptionState.fromStatusResponse(
            sampleActiveStatus(expiryIso = futureIso)
        )
        assertEquals(futureInstant!!.toEpochMilli(), normalized.expiryEpochMillis)
        assertEquals(false, normalized.isExpiryInPast(referenceNow))
    }

    // =========================================================================
    // 6. PENDING / INCOMPLETE SUBSCRIPTION NEVER GRANTS PREMIUM
    // =========================================================================

    @Test
    fun t06_pendingAndIncompleteSubscriptions_neverGrantPremium() = runTest(UnconfinedTestDispatcher()) {
        // Case A: Server status returns subscriptionStatus = "incomplete" and googlePlaySubscription.status = "pending"
        val pendingVerify = sampleActiveVerify(
            status = "pending",
            googlePlayState = "SUBSCRIPTION_STATE_PENDING",
            entitled = false,
        ).copy(subscriptionStatus = "incomplete")
        val normalizedIncomplete = NormalizedSubscriptionState.fromVerifyResponse(pendingVerify)
        assertFalse(normalizedIncomplete.hasPremium)
        assertEquals(PlanTier.FREE, normalizedIncomplete.planTier)
        assertEquals(SubscriptionLifecycleStatus.INCOMPLETE, normalizedIncomplete.subscriptionStatus)

        // Case B: Defense-in-depth — even if a malformed payload had entitled=true alongside pending/incomplete
        val malformedPending = sampleActiveVerify(
            status = "pending",
            googlePlayState = "SUBSCRIPTION_STATE_PENDING",
            entitled = true,
        )
        val normalizedMalformed = NormalizedSubscriptionState.fromVerifyResponse(malformedPending)
        assertFalse(normalizedMalformed.hasPremium)
        assertEquals(PlanTier.FREE, normalizedMalformed.planTier)
        assertEquals(SubscriptionLifecycleStatus.PENDING, normalizedMalformed.subscriptionStatus)

        // Case C: Google Play callback reports PurchaseState.PENDING -> never calls /verify, never grants Premium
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
        assertFalse(state.hasActivePremium)
        assertEquals(PlanTier.FREE, state.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.PENDING, state.subscriptionStatus)
        assertEquals(BillingFeedback.PurchasePending, state.feedback)
        assertTrue(backend.verifyCalls.isEmpty())
    }

    // =========================================================================
    // 7. CANCELED WITH cancelAtPeriodEnd=true AND SERVER ENTITLE KEEPS PREMIUM
    // =========================================================================

    @Test
    fun t07_canceledWithCancelAtPeriodEnd_andServerEntitled_keepsPremium() = runTest(UnconfinedTestDispatcher()) {
        val backend = FakeBillingBackendClient(
            statusHandler = {
                Result.success(
                    sampleActiveStatus(
                        basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
                        status = "canceled",
                        googlePlayState = "SUBSCRIPTION_STATE_CANCELED",
                        hasPremium = true,
                        cancelAtPeriodEnd = true,
                        autoRenewEnabled = false,
                        expiryIso = "2027-01-15T00:00:00Z",
                    )
                )
            }
        )
        val controller = buildController(backend = backend, scope = backgroundScope)

        val state = controller.uiState.value
        assertTrue(state.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, state.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.CANCELED, state.subscriptionStatus)
        assertTrue(state.cancelAtPeriodEnd)
        assertFalse(state.autoRenewEnabled)
        assertEquals(50, state.aiDailyLimit)
    }

    // =========================================================================
    // 8. EXPIRED AND REVOKED BY SERVER -> RETURN TO FREE AND REFRESH AI USAGE
    // =========================================================================

    @Test
    fun t08_expiredAndRevokedByServer_returnToFreeAndRefreshAiUsage() = runTest(UnconfinedTestDispatcher()) {
        var currentStatus = sampleActiveStatus()
        var aiRefreshCount = 0
        val backend = FakeBillingBackendClient(
            statusHandler = { Result.success(currentStatus) }
        )
        val controller = buildController(
            backend = backend,
            onEntitlementUpdated = { aiRefreshCount++ },
            scope = backgroundScope,
        )
        assertTrue(controller.uiState.value.hasActivePremium)
        val refreshCountAfterActive = aiRefreshCount

        // Transition 1: EXPIRED
        currentStatus = sampleActiveStatus(
            status = "expired",
            googlePlayState = "SUBSCRIPTION_STATE_EXPIRED",
            hasPremium = false,
            autoRenewEnabled = false,
        )
        controller.refreshStatus()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.EXPIRED, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)
        assertEquals(refreshCountAfterActive + 1, aiRefreshCount)

        // Transition 2: Back to ACTIVE, then REVOKED
        currentStatus = sampleActiveStatus()
        controller.refreshStatus()
        assertTrue(controller.uiState.value.hasActivePremium)
        val refreshBeforeRevoke = aiRefreshCount

        currentStatus = sampleActiveStatus(
            status = "revoked",
            googlePlayState = "SUBSCRIPTION_STATE_REVOKED",
            hasPremium = false,
            autoRenewEnabled = false,
        )
        controller.refreshStatus()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.REVOKED, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)
        assertEquals(refreshBeforeRevoke + 1, aiRefreshCount)
    }

    // =========================================================================
    // 9. UNVERIFIED EMAIL BLOCKS PURCHASE
    // =========================================================================

    @Test
    fun t09_unverifiedEmail_blocksPurchaseWithZeroPlayLaunchCalls() = runTest(UnconfinedTestDispatcher()) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

        // Case A: Firebase emailVerified = false locally
        val gatewayLocal = FakePlayBillingGateway()
        val backendLocal = FakeBillingBackendClient(emailVerified = false)
        val ctrlLocal = buildController(gateway = gatewayLocal, backend = backendLocal, scope = backgroundScope)
        ctrlLocal.refreshOffers()
        ctrlLocal.launchSelectedPurchase(activity)

        assertFalse(ctrlLocal.uiState.value.isAccountMappingRegistered)
        assertFalse(ctrlLocal.uiState.value.canStartPurchase)
        assertEquals(BillingFeedback.EmailNotVerified, ctrlLocal.uiState.value.feedback)
        assertEquals(0, gatewayLocal.launchCallCount)
        assertEquals(0, backendLocal.statusCallCount)

        // Case B: Backend returns emailVerified = false in GET /status
        val gatewayServer = FakePlayBillingGateway()
        val backendServer = FakeBillingBackendClient(
            emailVerified = true,
            statusHandler = { Result.success(sampleFreeStatus(emailVerified = false)) },
        )
        val ctrlServer = buildController(gateway = gatewayServer, backend = backendServer, scope = backgroundScope)
        ctrlServer.refreshOffers()
        ctrlServer.launchSelectedPurchase(activity)

        assertFalse(ctrlServer.uiState.value.isAccountMappingRegistered)
        assertEquals(BillingFeedback.EmailNotVerified, ctrlServer.uiState.value.feedback)
        assertEquals(0, gatewayServer.launchCallCount)
    }

    // =========================================================================
    // 10. ERROR 403 OBFUSCATED_ACCOUNT_MISMATCH
    // =========================================================================

    @Test
    fun t10_http403ObfuscatedAccountMismatch_mapsCleanlyAndNeverGrantsPremium() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient(
            verifyHandler = { _, _, _ -> Result.failure(BillingBackendException.ObfuscatedAccountMismatch) }
        )
        val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)
        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(PlayPurchaseRecord("tok_other_hash", BillingCatalog.PRODUCT_ID_PREMIUM, "monthly", PlayPurchaseState.PURCHASED))
            )
        )

        assertEquals(1, backend.verifyCalls.size)
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.ObfuscatedAccountMismatch, controller.uiState.value.feedback)
        assertFalse(controller.uiState.value.canRetryVerification)

        server.enqueue(
            MockResponse().setResponseCode(403).setBody("""{"code":"OBFUSCATED_ACCOUNT_MISMATCH"}""")
        )
        val repo = buildRepo()
        val err = repo.verifyPurchase("tok_other_hash", "finantool_premium", "monthly").exceptionOrNull()
        assertTrue(err is BillingBackendException.ObfuscatedAccountMismatch)
    }

    // =========================================================================
    // 11. ERROR 409 PURCHASE_TOKEN_OWNED_BY_OTHER_USER
    // =========================================================================

    @Test
    fun t11_http409PurchaseTokenOwnedByOtherUser_mapsCleanlyAndNeverGrantsPremium() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient(
            verifyHandler = { _, _, _ -> Result.failure(BillingBackendException.TokenAlreadyOwnedByOtherAccount) }
        )
        val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)
        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(PlayPurchaseRecord("tok_stolen", BillingCatalog.PRODUCT_ID_PREMIUM, "annual", PlayPurchaseState.PURCHASED))
            )
        )

        assertEquals(1, backend.verifyCalls.size)
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.TokenOwnedByOtherAccount, controller.uiState.value.feedback)
        assertFalse(controller.uiState.value.canRetryVerification)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody("""{"code":"PURCHASE_TOKEN_OWNED_BY_OTHER_USER"}""")
        )
        val repo = buildRepo()
        val err = repo.verifyPurchase("tok_stolen", "finantool_premium", "annual").exceptionOrNull()
        assertTrue(err is BillingBackendException.TokenAlreadyOwnedByOtherAccount)
    }

    // =========================================================================
    // 12. ERRORS 502 (GOOGLE PLAY API) & 503 (BACKEND/BILLING UNAVAILABLE) + 400/401/TIMEOUT
    // =========================================================================

    @Test
    fun t12_http502And503And400And401AndTimeout_mapAccurately() = runTest {
        val repo = buildRepo(readTimeoutSeconds = 1L)

        server.enqueue(MockResponse().setResponseCode(502).setBody("""{"code":"GOOGLE_PLAY_API_ERROR"}"""))
        assertTrue(repo.verifyPurchase("tok", "finantool_premium", "monthly").exceptionOrNull() is BillingBackendException.GooglePlayApiError)

        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"code":"BILLING_UNAVAILABLE"}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.ServiceUnavailable)

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"code":"INVALID_PAYLOAD"}"""))
        assertTrue(repo.verifyPurchase("tok", "finantool_premium", "monthly").exceptionOrNull() is BillingBackendException.BadRequest)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"APP_CHECK_FAILED"}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.AppCheckFailed)

        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(MockResponse().setResponseCode(401))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.Unauthorized)

        server.enqueue(MockResponse().setResponseCode(200).setBodyDelay(2, TimeUnit.SECONDS).setBody("""{"ok":true}"""))
        assertTrue(repo.fetchStatus().exceptionOrNull() is BillingBackendException.Timeout)

        // Verify 401 single forced refresh succeeds on second attempt
        val tokens = FakeTokenProvider()
        val retryRepo = buildRepo(tokenProvider = tokens)
        server.enqueue(MockResponse().setResponseCode(401))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"ok":true,"uid":"u1","emailVerified":true,"plan":"FREE","planTier":"FREE","dailyAiLimit":5,"hasPremium":false,"subscriptionStatus":"none","cancelAtPeriodEnd":false,"currentPeriodEnd":null,"googlePlaySubscription":null,"source":"firestore"}"""
            )
        )
        assertTrue(retryRepo.fetchStatus().isSuccess)
        assertEquals(1, tokens.forcedIdRefreshCount)
    }

    // =========================================================================
    // 13. ACCOUNT SWITCH ISOLATION BY FIREBASE UID
    // =========================================================================

    @Test
    fun t13_accountSwitch_isolatesStatePerFirebaseUidAndReleasesPreviousGateway() = runTest(UnconfinedTestDispatcher()) {
        val aliceGateway = FakePlayBillingGateway()
        val aliceBackend = FakeBillingBackendClient(
            statusHandler = { Result.success(sampleActiveStatus(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL)) }
        )
        val aliceCtrl = buildController(
            uid = "uid-alice",
            gateway = aliceGateway,
            backend = aliceBackend,
            scope = backgroundScope,
        )
        assertTrue(aliceCtrl.uiState.value.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, aliceCtrl.uiState.value.activePlanTier)

        // Switching accounts tears down Alice's BillingController and creates a clean instance for Bob.
        aliceCtrl.release()
        assertEquals(1, aliceGateway.endConnectionCalls)

        val bobBackend = FakeBillingBackendClient(
            statusHandler = { Result.success(sampleFreeStatus()) }
        )
        val bobCtrl = buildController(
            uid = "uid-bob",
            gateway = FakePlayBillingGateway(),
            backend = bobBackend,
            scope = backgroundScope,
        )
        assertFalse(bobCtrl.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, bobCtrl.uiState.value.activePlanTier)
        assertNull(bobCtrl.uiState.value.activeBasePlanId)
    }

    // =========================================================================
    // 14. RESTORE VIA queryPurchasesAsync -> POST /verify -> GET /status -> GET /assistant/usage
    //     WITH AUTHORITATIVE SERVER basePlanId
    // =========================================================================

    @Test
    fun t14_restoreViaQueryPurchases_omitsBasePlanIdAndAdoptsAuthoritativeServerBasePlan() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway(
            existingPurchasesResult = Result.success(
                listOf(
                    // Restore emits basePlanId = null because Google Play Purchase does not expose basePlanId
                    PlayPurchaseRecord(
                        purchaseToken = "tok-restored-real-annual",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = null,
                        purchaseState = PlayPurchaseState.PURCHASED,
                        isAcknowledged = true,
                    )
                )
            )
        )
        val eventOrder = mutableListOf<String>()
        var postVerifyStatus = sampleFreeStatus()
        val backend = FakeBillingBackendClient(
            statusHandler = {
                eventOrder += "status"
                Result.success(postVerifyStatus)
            },
            verifyHandler = { _, _, _ ->
                eventOrder += "verify"
                // Backend Developer API reveals the subscription is `annual`
                postVerifyStatus = sampleActiveStatus(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL)
                Result.success(sampleActiveVerify(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL))
            },
        )
        val controller = buildController(
            gateway = gateway,
            backend = backend,
            onEntitlementUpdated = { eventOrder += "ai_usage" },
            autoRegisterOnInit = false,
            scope = backgroundScope,
        )

        controller.restorePurchases()

        val state = controller.uiState.value
        assertTrue(state.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, state.activePlanTier)
        assertEquals(BillingCatalog.BASE_PLAN_ANNUAL, state.activeBasePlanId)
        assertEquals(BillingFeedback.RestoreSuccess, state.feedback)
        assertEquals(listOf("verify", "status", "ai_usage"), eventOrder)
        assertNull("Restore must NOT pass synthetic basePlanId", backend.verifyCalls.single().third)
    }

    // =========================================================================
    // 15. NETWORK FAILURE AFTER PURCHASE -> NO PREMIUM, RETAINS IN MEMORY, RECOVERS ON RETRY
    // =========================================================================

    @Test
    fun t15_networkFailureAfterPurchase_doesNotGrantPremiumAndRecoversOnRetry() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway()
        var shouldFailVerify = true
        var serverStatus = sampleFreeStatus()
        var aiRefreshCount = 0
        val backend = FakeBillingBackendClient(
            statusHandler = { Result.success(serverStatus) },
            verifyHandler = { _, _, basePlanId ->
                if (shouldFailVerify) {
                    Result.failure(BillingBackendException.NetworkError)
                } else {
                    val resolvedPlan = basePlanId ?: BillingCatalog.BASE_PLAN_MONTHLY
                    serverStatus = sampleActiveStatus(basePlanId = resolvedPlan)
                    Result.success(sampleActiveVerify(basePlanId = resolvedPlan))
                }
            },
        )
        val controller = buildController(
            gateway = gateway,
            backend = backend,
            onEntitlementUpdated = { aiRefreshCount++ },
            scope = backgroundScope,
        )

        gateway.emitUpdate(
            PlayPurchaseUpdate.PurchasesReceived(
                listOf(
                    PlayPurchaseRecord(
                        purchaseToken = "tok-offline-recover",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
                        purchaseState = PlayPurchaseState.PURCHASED,
                        isAcknowledged = false,
                    )
                )
            )
        )

        // Network failure MUST NOT grant Premium locally, MUST enable in-memory retry
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(BillingFeedback.NetworkError, controller.uiState.value.feedback)
        assertTrue(controller.uiState.value.canRetryVerification)
        assertEquals(0, aiRefreshCount)

        // Retry after connectivity returns succeeds via server verify -> status -> ai_usage
        shouldFailVerify = false
        controller.retryPendingVerification()

        val recovered = controller.uiState.value
        assertTrue(recovered.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, recovered.activePlanTier)
        assertEquals(BillingCatalog.BASE_PLAN_MONTHLY, recovered.activeBasePlanId)
        assertEquals(BillingFeedback.PurchaseSuccess, recovered.feedback)
        assertFalse(recovered.canRetryVerification)
        assertEquals(2, backend.verifyCalls.size)
        assertEquals("tok-offline-recover", backend.verifyCalls[1].first)
        assertEquals(1, aiRefreshCount)
    }

    // =========================================================================
    // 16. SHA-256 OF FIREBASE UID COMPATIBLE WITH BACKEND hashFirebaseUid(uid)
    // =========================================================================

    @Test
    fun t16_sha256ObfuscatedAccountId_is64LowercaseHexAndMatchesStandardVector() {
        // Exact NIST SHA-256 vector for UTF-8 "abc", matching Node crypto.createHash('sha256').update('abc', 'utf8').digest('hex')
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hashObfuscatedAccountId("abc"),
        )
        val hashAlice = hashObfuscatedAccountId("uid-alice-123")
        val hashBob = hashObfuscatedAccountId("uid-bob-456")
        assertEquals(64, hashAlice.length)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(hashAlice))
        assertFalse(hashAlice.contains("alice"))
        assertNotEquals(hashAlice, hashBob)
        assertEquals(hashAlice, hashObfuscatedAccountId("uid-alice-123"))

        var threwOnBlank = false
        try {
            hashObfuscatedAccountId("   ")
        } catch (_: IllegalArgumentException) {
            threwOnBlank = true
        }
        assertTrue(threwOnBlank)
    }

    // =========================================================================
    // 17. PURCHASE ATTEMPT WITHOUT PRIOR ACCOUNT REGISTRATION IS BLOCKED
    // =========================================================================

    @Test
    fun t17_purchaseWithoutAccountMappingRegistration_isBlockedUntilStatusSucceeds() = runTest(UnconfinedTestDispatcher()) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient()
        val controller = buildController(
            uid = "uid-unregistered",
            gateway = gateway,
            backend = backend,
            autoRegisterOnInit = false,
            scope = backgroundScope,
        )

        controller.refreshOffers()
        assertFalse(controller.uiState.value.isAccountMappingRegistered)
        assertFalse(controller.uiState.value.canStartPurchase)

        controller.launchSelectedPurchase(activity)
        assertEquals(0, gateway.launchCallCount)
        assertEquals(BillingFeedback.AccountRegistrationRequired, controller.uiState.value.feedback)

        // Once GET /api/v1/billing/status registers googlePlayAccounts/{sha256(uid)}, purchase is allowed
        controller.refreshStatus()
        assertTrue(controller.uiState.value.isAccountMappingRegistered)
        assertTrue(controller.uiState.value.canStartPurchase)

        controller.launchSelectedPurchase(activity)
        assertEquals(1, gateway.launchCallCount)
        assertEquals("uid-unregistered", gateway.lastLaunchedUid)
    }

    // =========================================================================
    // 18. BACKEND /status UNAVAILABLE ON INIT BLOCKS NEW PURCHASES
    // =========================================================================

    @Test
    fun t18_backendStatusUnavailableOnInit_blocksNewPurchase() = runTest(UnconfinedTestDispatcher()) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val gateway = FakePlayBillingGateway()
        val backend = FakeBillingBackendClient(
            statusHandler = { Result.failure(BillingBackendException.ServiceUnavailable) }
        )
        val controller = buildController(
            uid = "uid-alice",
            gateway = gateway,
            backend = backend,
            autoRegisterOnInit = true,
            scope = backgroundScope,
        )

        controller.refreshOffers()
        assertEquals(1, backend.statusCallCount)
        assertFalse(controller.uiState.value.isAccountMappingRegistered)
        assertFalse(controller.uiState.value.canStartPurchase)

        controller.launchSelectedPurchase(activity)
        assertEquals(0, gateway.launchCallCount)
        assertEquals(BillingFeedback.ServiceUnavailable, controller.uiState.value.feedback)
    }

    // =========================================================================
    // EXTRA GUARANTEES: SAVINGS CALCULATION & LEGACY COMPATIBILITY
    // =========================================================================

    @Test
    fun annualSavingsPercent_calculatedStrictlyFromPlayMicros() {
        assertEquals(37, BillingCatalog.computeAnnualSavingsPercent(7_990_000L, 59_990_000L))
        assertNull(BillingCatalog.computeAnnualSavingsPercent(null, 59_990_000L))
        assertNull(BillingCatalog.computeAnnualSavingsPercent(0L, 59_990_000L))
    }

    @Test
    fun legacyHomebuyerKitAndBundle_preservedWithoutAutoGrantingAndroidPremium() {
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.HOMEBUYER_KIT, PlanTier.HOMEBUYER_KIT))
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.BUNDLE, PlanTier.HOMEBUYER_KIT))
        assertTrue(BillingCatalog.hasActiveFeature(PlanTier.BUNDLE, PlanTier.BUNDLE))
        // Legacy tiers do NOT grant Android Premium unless backend explicitly returns hasPremium=true
        assertFalse(BillingCatalog.hasActiveFeature(PlanTier.HOMEBUYER_KIT, PlanTier.PREMIUM))
        assertFalse(BillingCatalog.hasActiveFeature(PlanTier.BUNDLE, PlanTier.PREMIUM))
        assertFalse(BillingCatalog.hasActiveFeature(PlanTier.FREE, PlanTier.PREMIUM))

        val legacyStatus = sampleFreeStatus().copy(
            plan = "HOMEBUYER_KIT",
            planTier = "HOMEBUYER_KIT",
            hasPremium = false,
        )
        val normalized = NormalizedSubscriptionState.fromStatusResponse(legacyStatus)
        assertEquals(PlanTier.HOMEBUYER_KIT, normalized.planTier)
        assertFalse(normalized.hasPremium)
    }

    // =========================================================================
    // SPRINT 4C.3C — BILLING RESTORE, JSON PAYLOAD, COLD CALLBACKS & LIFECYCLE
    // =========================================================================

    private fun verifyJsonResponse(basePlanId: String, status: String = "active", entitled: Boolean = true): String = """
        {
          "ok": true,
          "uid": "uid-test-4c3c",
          "entitled": $entitled,
          "acknowledged": true,
          "plan": "${if (entitled) "PREMIUM" else "FREE"}",
          "planTier": "${if (entitled) "PREMIUM" else "FREE"}",
          "dailyAiLimit": ${if (entitled) 50 else 5},
          "subscriptionStatus": "$status",
          "cancelAtPeriodEnd": false,
          "currentPeriodEnd": "2027-12-22T00:00:00Z",
          "entitlements": {
            "hasPremium": $entitled,
            "dailyAiLimit": ${if (entitled) 50 else 5}
          },
          "googlePlaySubscription": {
            "provider": "google_play",
            "packageName": "com.aistudio.finantool.kxrvpm",
            "productId": "finantool_premium",
            "basePlanId": "$basePlanId",
            "status": "$status",
            "googlePlayState": "SUBSCRIPTION_STATE_ACTIVE",
            "active": $entitled,
            "autoRenewEnabled": true,
            "cancelAtPeriodEnd": false,
            "acknowledgementState": "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
            "expiryTime": "2027-12-22T00:00:00Z",
            "currentPeriodEnd": "2027-12-22T00:00:00Z"
          },
          "source": "google_play_verify"
        }
    """.trimIndent()

    @Test
    fun t19_restoreMonthlyAndAnnual_serializeWithoutBasePlanIdAndAdoptServerBasePlan() = runTest {
        val repo = buildRepo()

        // 1. Restore monthly subscription -> JSON omits basePlanId, server resolves "monthly"
        server.enqueue(MockResponse().setResponseCode(200).setBody(verifyJsonResponse(basePlanId = "monthly")))
        val monthlyResult = repo.verifyPurchase(
            purchaseToken = "tok-restore-opaque-001",
            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
            basePlanId = null,
        )
        assertTrue(monthlyResult.isSuccess)
        val monthlyNormalized = NormalizedSubscriptionState.fromVerifyResponse(monthlyResult.getOrThrow())
        assertTrue(monthlyNormalized.hasPremium)
        assertEquals(BillingCatalog.BASE_PLAN_MONTHLY, monthlyNormalized.basePlanId)

        val monthlyReq = server.takeRequest()
        val monthlyBody = monthlyReq.body.readUtf8()
        assertTrue(monthlyBody.contains("\"purchaseToken\":\"tok-restore-opaque-001\""))
        assertTrue(monthlyBody.contains("\"productId\":\"finantool_premium\""))
        assertFalse("Restore JSON must omit basePlanId completely", monthlyBody.contains("basePlanId"))
        assertFalse("Restore JSON must not synthesize monthly", monthlyBody.contains("monthly"))
        assertFalse("Restore JSON must not synthesize annual", monthlyBody.contains("annual"))

        // 2. Restore annual subscription -> JSON omits basePlanId, server resolves "annual"
        server.enqueue(MockResponse().setResponseCode(200).setBody(verifyJsonResponse(basePlanId = "annual")))
        val annualResult = repo.verifyPurchase(
            purchaseToken = "tok-restore-opaque-002",
            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
            basePlanId = null,
        )
        assertTrue(annualResult.isSuccess)
        val annualNormalized = NormalizedSubscriptionState.fromVerifyResponse(annualResult.getOrThrow())
        assertTrue(annualNormalized.hasPremium)
        assertEquals(BillingCatalog.BASE_PLAN_ANNUAL, annualNormalized.basePlanId)

        val annualReq = server.takeRequest()
        val annualBody = annualReq.body.readUtf8()
        assertTrue(annualBody.contains("\"purchaseToken\":\"tok-restore-opaque-002\""))
        assertTrue(annualBody.contains("\"productId\":\"finantool_premium\""))
        assertFalse("Restore JSON must omit basePlanId completely", annualBody.contains("basePlanId"))
        assertFalse("Restore JSON must not synthesize monthly", annualBody.contains("monthly"))
        assertFalse("Restore JSON must not synthesize annual", annualBody.contains("annual"))
    }

    @Test
    fun t20_newMonthlyAndAnnualPurchases_serializeExactBasePlanId() = runTest {
        val repo = buildRepo()

        // New monthly purchase sends basePlanId = "monthly"
        server.enqueue(MockResponse().setResponseCode(200).setBody(verifyJsonResponse(basePlanId = "monthly")))
        val monthlyResult = repo.verifyPurchase("tok-new-monthly", BillingCatalog.PRODUCT_ID_PREMIUM, BillingCatalog.BASE_PLAN_MONTHLY)
        assertTrue(monthlyResult.isSuccess)
        val monthlyBody = server.takeRequest().body.readUtf8()
        assertTrue(monthlyBody.contains("\"purchaseToken\":\"tok-new-monthly\""))
        assertTrue(monthlyBody.contains("\"productId\":\"finantool_premium\""))
        assertTrue(monthlyBody.contains("\"basePlanId\":\"monthly\""))

        // New annual purchase sends basePlanId = "annual"
        server.enqueue(MockResponse().setResponseCode(200).setBody(verifyJsonResponse(basePlanId = "annual")))
        val annualResult = repo.verifyPurchase("tok-new-annual", BillingCatalog.PRODUCT_ID_PREMIUM, BillingCatalog.BASE_PLAN_ANNUAL)
        assertTrue(annualResult.isSuccess)
        val annualBody = server.takeRequest().body.readUtf8()
        assertTrue(annualBody.contains("\"purchaseToken\":\"tok-new-annual\""))
        assertTrue(annualBody.contains("\"productId\":\"finantool_premium\""))
        assertTrue(annualBody.contains("\"basePlanId\":\"annual\""))
    }

    @Test
    fun t21_billingRepository_acceptsNullBasePlanIdAndRejectsInvalidNonNullValues() = runTest {
        val repo = buildRepo()

        // Invalid non-null values rejected locally with zero network requests
        val invalidWeekly = repo.verifyPurchase("tok-1", BillingCatalog.PRODUCT_ID_PREMIUM, "weekly").exceptionOrNull()
        assertTrue(invalidWeekly is BillingBackendException.BadRequest)
        assertEquals("INVALID_BASE_PLAN", (invalidWeekly as BillingBackendException.BadRequest).code)

        val invalidBlank = repo.verifyPurchase("tok-2", BillingCatalog.PRODUCT_ID_PREMIUM, "   ").exceptionOrNull()
        assertTrue(invalidBlank is BillingBackendException.BadRequest)
        assertEquals("INVALID_BASE_PLAN", (invalidBlank as BillingBackendException.BadRequest).code)
        assertEquals(0, server.requestCount)

        // Null basePlanId IS accepted and hits backend cleanly
        server.enqueue(MockResponse().setResponseCode(200).setBody(verifyJsonResponse(basePlanId = "annual")))
        val validNull = repo.verifyPurchase("tok-3", BillingCatalog.PRODUCT_ID_PREMIUM, null)
        assertTrue(validNull.isSuccess)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun t22_coldPendingAndCallbackDelivery_neverLabelsPurchaseAsMonthly() = runTest(UnconfinedTestDispatcher()) {
        // 1. Cold callback (no active checkout in memory -> activeCheckoutBasePlanId == null)
        val coldPurchased = resolveCallbackPurchaseRecord(
            purchaseToken = "tok-cold-confirmed",
            purchaseState = PlayPurchaseState.PURCHASED,
            isAcknowledged = false,
            activeCheckoutBasePlanId = null,
            matchingPurchaseCount = 1,
        )
        assertNull("Cold callback must emit null basePlanId, never monthly", coldPurchased.basePlanId)

        // 2. Cold PENDING delivery
        val coldPending = resolveCallbackPurchaseRecord(
            purchaseToken = "tok-cold-pending",
            purchaseState = PlayPurchaseState.PENDING,
            isAcknowledged = false,
            activeCheckoutBasePlanId = null,
            matchingPurchaseCount = 1,
        )
        assertNull("Cold PENDING callback must emit null basePlanId", coldPending.basePlanId)

        // 3. Ambiguous multi-purchase callback must also omit basePlanId even if a checkout was in progress
        val ambiguousCallback = resolveCallbackPurchaseRecord(
            purchaseToken = "tok-ambiguous",
            purchaseState = PlayPurchaseState.PURCHASED,
            isAcknowledged = false,
            activeCheckoutBasePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
            matchingPurchaseCount = 2,
        )
        assertNull("Multi-purchase callback must emit null basePlanId", ambiguousCallback.basePlanId)

        // 4. Single purchase matching active annual checkout preserves "annual"
        val activeAnnual = resolveCallbackPurchaseRecord(
            purchaseToken = "tok-active-annual",
            purchaseState = PlayPurchaseState.PURCHASED,
            isAcknowledged = false,
            activeCheckoutBasePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
            matchingPurchaseCount = 1,
        )
        assertEquals(BillingCatalog.BASE_PLAN_ANNUAL, activeAnnual.basePlanId)

        // 5. Controller receiving cold confirmed purchase verifies with null and adopts backend "annual"
        val gateway = FakePlayBillingGateway()
        var currentStatus = sampleFreeStatus()
        val backend = FakeBillingBackendClient(
            statusHandler = { Result.success(currentStatus) },
            verifyHandler = { _, _, _ ->
                currentStatus = sampleActiveStatus(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL)
                Result.success(sampleActiveVerify(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL))
            },
        )
        val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)
        gateway.emitUpdate(PlayPurchaseUpdate.PurchasesReceived(listOf(coldPurchased)))

        assertNull(backend.verifyCalls.single().third)
        assertTrue(controller.uiState.value.hasActivePremium)
        assertEquals(BillingCatalog.BASE_PLAN_ANNUAL, controller.uiState.value.activeBasePlanId)
    }

    @Test
    fun t23_restoreRetryAfterTransientError_preservesIsRestoreAndNullBasePlanId() = runTest(UnconfinedTestDispatcher()) {
        val gateway = FakePlayBillingGateway(
            existingPurchasesResult = Result.success(
                listOf(
                    PlayPurchaseRecord(
                        purchaseToken = "tok-restore-retry-annual",
                        productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                        basePlanId = null,
                        purchaseState = PlayPurchaseState.PURCHASED,
                        isAcknowledged = true,
                    )
                )
            )
        )
        var failFirst = true
        var serverStatus = sampleFreeStatus()
        var aiRefreshCount = 0
        val backend = FakeBillingBackendClient(
            statusHandler = { Result.success(serverStatus) },
            verifyHandler = { _, _, _ ->
                if (failFirst) {
                    Result.failure(BillingBackendException.GooglePlayApiError)
                } else {
                    serverStatus = sampleActiveStatus(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL)
                    Result.success(sampleActiveVerify(basePlanId = BillingCatalog.BASE_PLAN_ANNUAL))
                }
            },
        )
        val controller = buildController(
            gateway = gateway,
            backend = backend,
            onEntitlementUpdated = { aiRefreshCount++ },
            autoRegisterOnInit = false,
            scope = backgroundScope,
        )

        // Attempt 1: restore fails with 502 -> no Premium granted, retry enabled
        controller.restorePurchases()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertTrue(controller.uiState.value.canRetryVerification)
        assertEquals(BillingFeedback.GooglePlayApiError, controller.uiState.value.feedback)
        assertNull(backend.verifyCalls[0].third)

        // Attempt 2: retry preserves isRestore = true and basePlanId = null
        failFirst = false
        controller.retryPendingVerification()

        val state = controller.uiState.value
        assertTrue(state.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, state.activePlanTier)
        assertEquals(BillingCatalog.BASE_PLAN_ANNUAL, state.activeBasePlanId)
        assertEquals(BillingFeedback.RestoreSuccess, state.feedback)
        assertFalse(state.canRetryVerification)
        assertEquals(2, backend.verifyCalls.size)
        assertNull("Retry of restore must preserve null basePlanId", backend.verifyCalls[1].third)
        assertEquals(1, aiRefreshCount)
    }

    @Test
    fun t24_subscriptionLifecycleStates_gracePeriodOnHoldPausedExpiredAndCanceled() = runTest(UnconfinedTestDispatcher()) {
        var currentStatus = sampleFreeStatus()
        val backend = FakeBillingBackendClient(statusHandler = { Result.success(currentStatus) })
        val controller = buildController(backend = backend, autoRegisterOnInit = false, scope = backgroundScope)

        // 1. IN_GRACE_PERIOD -> Premium active while server entitles
        currentStatus = sampleActiveStatus(
            basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
            status = "in_grace_period",
            googlePlayState = "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
            hasPremium = true,
            autoRenewEnabled = true,
        )
        controller.refreshStatus()
        assertTrue(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.IN_GRACE_PERIOD, controller.uiState.value.subscriptionStatus)
        assertEquals(50, controller.uiState.value.aiDailyLimit)

        // 2. ON_HOLD -> NO Premium
        currentStatus = sampleActiveStatus(
            basePlanId = BillingCatalog.BASE_PLAN_MONTHLY,
            status = "on_hold",
            googlePlayState = "SUBSCRIPTION_STATE_ON_HOLD",
            hasPremium = false,
            autoRenewEnabled = true,
        )
        controller.refreshStatus()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.ON_HOLD, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)

        // 3. PAUSED -> NO Premium
        currentStatus = sampleActiveStatus(
            basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
            status = "paused",
            googlePlayState = "SUBSCRIPTION_STATE_PAUSED",
            hasPremium = false,
            autoRenewEnabled = false,
        )
        controller.refreshStatus()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.PAUSED, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)

        // 4. EXPIRED -> NO Premium
        currentStatus = sampleActiveStatus(
            basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
            status = "expired",
            googlePlayState = "SUBSCRIPTION_STATE_EXPIRED",
            hasPremium = false,
            autoRenewEnabled = false,
        )
        controller.refreshStatus()
        assertFalse(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.EXPIRED, controller.uiState.value.subscriptionStatus)
        assertEquals(5, controller.uiState.value.aiDailyLimit)

        // 5. CANCELED still active (cancelAtPeriodEnd=true, hasPremium=true) -> Premium until expiry
        currentStatus = sampleActiveStatus(
            basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
            status = "canceled",
            googlePlayState = "SUBSCRIPTION_STATE_CANCELED",
            hasPremium = true,
            cancelAtPeriodEnd = true,
            autoRenewEnabled = false,
            expiryIso = "2027-12-22T00:00:00Z",
        )
        controller.refreshStatus()
        assertTrue(controller.uiState.value.hasActivePremium)
        assertEquals(PlanTier.PREMIUM, controller.uiState.value.activePlanTier)
        assertEquals(SubscriptionLifecycleStatus.CANCELED, controller.uiState.value.subscriptionStatus)
        assertTrue(controller.uiState.value.cancelAtPeriodEnd)
        assertFalse(controller.uiState.value.autoRenewEnabled)
        assertEquals(50, controller.uiState.value.aiDailyLimit)
    }

    @Test
    fun t25_httpErrorsDuringVerify_neverGrantPremiumInController() = runTest(UnconfinedTestDispatcher()) {
        val errorCases = listOf(
            BillingBackendException.BadRequest("INVALID_PAYLOAD"),
            BillingBackendException.Unauthorized,
            BillingBackendException.AppCheckFailed,
            BillingBackendException.EmailNotVerified,
            BillingBackendException.ObfuscatedAccountMismatch,
            BillingBackendException.TokenAlreadyOwnedByOtherAccount,
            BillingBackendException.GooglePlayApiError,
            BillingBackendException.ServiceUnavailable,
            BillingBackendException.Timeout,
            BillingBackendException.NetworkError,
            BillingBackendException.ServerError(500),
        )
        for (error in errorCases) {
            val gateway = FakePlayBillingGateway()
            val backend = FakeBillingBackendClient(
                verifyHandler = { _, _, _ -> Result.failure(error) },
            )
            val controller = buildController(gateway = gateway, backend = backend, scope = backgroundScope)
            gateway.emitUpdate(
                PlayPurchaseUpdate.PurchasesReceived(
                    listOf(
                        PlayPurchaseRecord(
                            purchaseToken = "tok-err-${error.javaClass.simpleName}",
                            productId = BillingCatalog.PRODUCT_ID_PREMIUM,
                            basePlanId = BillingCatalog.BASE_PLAN_ANNUAL,
                            purchaseState = PlayPurchaseState.PURCHASED,
                        )
                    )
                )
            )
            assertFalse("Error ${error.javaClass.simpleName} must never grant Premium", controller.uiState.value.hasActivePremium)
            assertEquals(PlanTier.FREE, controller.uiState.value.activePlanTier)
        }
    }
}
