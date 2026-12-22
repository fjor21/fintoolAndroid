package com.example

import com.example.data.ai.AiConsentStatus
import com.example.data.ai.AiConsentStore
import com.example.data.ai.AiUsagePolicy
import com.example.data.firebase.AiAssistantRepository
import com.example.data.firebase.AiBackendException
import com.example.data.firebase.AiChatClient
import com.example.data.firebase.AiChatRequestPayload
import com.example.data.firebase.AiChatResult
import com.example.data.firebase.AiPayloadLimits
import com.example.data.firebase.AuthTokenProvider
import com.example.data.model.AiChatMessage
import com.example.data.network.AssistantCategorySummaryDto
import com.example.data.network.AssistantConsentResponse
import com.example.data.network.AssistantConsentStateDto
import com.example.data.network.AssistantFinancialContextDto
import com.example.data.network.AssistantGoalSummaryDto
import com.example.data.network.AssistantMortgageSummaryDto
import com.example.data.network.AssistantQuotaDto
import com.example.data.network.AssistantUsageDetailsDto
import com.example.data.network.AssistantUsageResponse
import com.example.data.network.BackendApiFactory
import com.example.data.network.BackendEntitlementsDto
import com.example.data.network.HEADER_APP_CHECK
import com.example.data.network.HEADER_AUTHORIZATION
import com.example.data.network.HEADER_IDEMPOTENCY_KEY
import com.example.ui.AiAssistantController
import com.example.ui.AiErrorKind
import com.example.ui.AiHistoryPersistence
import com.example.ui.AiStreamState
import com.example.ui.SnackbarEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Sprint3CBackendAiTest {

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
        private var idToken: String? = "id-token-v1",
        private var refreshedIdToken: String? = "id-token-v2",
        private var appCheckToken: String? = "appcheck-v1",
        private var refreshedAppCheckToken: String? = "appcheck-v2",
        var emailVerified: Boolean = true,
    ) : AuthTokenProvider {
        var forcedIdRefreshCount = 0
        var forcedAppCheckRefreshCount = 0

        override suspend fun getIdToken(forceRefresh: Boolean): String? =
            if (forceRefresh) {
                forcedIdRefreshCount++
                refreshedIdToken
            } else {
                idToken
            }

        override suspend fun getAppCheckToken(forceRefresh: Boolean): String? =
            if (forceRefresh) {
                forcedAppCheckRefreshCount++
                refreshedAppCheckToken
            } else {
                appCheckToken
            }

        override fun isEmailVerified(): Boolean = emailVerified
    }

    private class FakeAiConsentStore(
        initial: AiConsentStatus = AiConsentStatus.UNKNOWN,
    ) : AiConsentStore {
        private val flow = MutableStateFlow(initial)
        override fun observeConsent(): Flow<AiConsentStatus> = flow
        override suspend fun getConsent(): AiConsentStatus = flow.value
        override suspend fun setConsent(status: AiConsentStatus) {
            flow.value = status
        }
    }

    private class FakeHistoryPersistence : AiHistoryPersistence {
        val savedMessages = mutableListOf<Triple<String, String, String>>()
        val clearedIds = mutableListOf<String>()

        override suspend fun saveAiMessage(role: String, content: String, contextTag: String): Result<Unit> {
            savedMessages.add(Triple(role, content, contextTag))
            return Result.success(Unit)
        }

        override suspend fun clearAiMessages(messageIds: List<String>): Result<Unit> {
            clearedIds.addAll(messageIds)
            return Result.success(Unit)
        }
    }

    private class FakeAiChatClient(
        override val isConfigured: Boolean = true,
        var emailVerified: Boolean = true,
        var usageResult: Result<AssistantUsageResponse> = Result.success(
            AssistantUsageResponse(
                ok = true,
                uid = "uid-test",
                assistantEnabled = true,
                planTier = "FREE",
                entitlements = BackendEntitlementsDto(hasPremium = false, dailyAiLimit = 5),
                consent = AssistantConsentStateDto(
                    accepted = true,
                    policyVersion = AiUsagePolicy.CONSENT_VERSION,
                    updatedAt = "2026-12-22T10:00:00Z",
                ),
                usage = AssistantUsageDetailsDto(
                    dateKey = "2026-12-22",
                    planTier = "FREE",
                    dailyLimit = 5,
                    usedToday = 1,
                    reservedToday = 0,
                    remainingToday = 4,
                    resetAt = "2026-12-23T00:00:00Z",
                ),
            )
        ),
        var consentResult: Result<AssistantConsentResponse> = Result.success(
            AssistantConsentResponse(
                ok = true,
                consent = AssistantConsentStateDto(
                    accepted = true,
                    policyVersion = AiUsagePolicy.CONSENT_VERSION,
                    updatedAt = "2026-12-22T10:00:00Z",
                ),
            )
        ),
        var chatHandler: suspend (AiChatRequestPayload) -> Result<AiChatResult> = {
            Result.success(
                AiChatResult(
                    requestId = "req-1",
                    conversationId = it.conversationId,
                    reply = "Respuesta segura de prueba.",
                    quota = AssistantQuotaDto(
                        planTier = "FREE",
                        usedToday = 2,
                        dailyLimit = 5,
                        remainingToday = 3,
                        resetsAtUtc = "2026-12-23T00:00:00Z",
                        cooldownSeconds = 0,
                        aiEnabled = true,
                    ),
                )
            )
        },
    ) : AiChatClient {
        val chatRequests = mutableListOf<AiChatRequestPayload>()
        val consentCalls = mutableListOf<Boolean>()
        var usageCallCount = 0

        override fun isEmailVerified(): Boolean = emailVerified

        override suspend fun fetchUsage(): Result<AssistantUsageResponse> {
            usageCallCount++
            return usageResult
        }

        override suspend fun updateConsent(accepted: Boolean): Result<AssistantConsentResponse> {
            consentCalls.add(accepted)
            return consentResult
        }

        override suspend fun sendChatMessage(request: AiChatRequestPayload): Result<AiChatResult> {
            chatRequests.add(request)
            return chatHandler(request)
        }
    }

    private fun buildRepo(
        tokenProvider: FakeTokenProvider = FakeTokenProvider(),
        readTimeoutSeconds: Long = 5L,
        configured: Boolean = true,
    ): AiAssistantRepository {
        val api = BackendApiFactory.createForTesting(
            baseUrl = server.url("/").toString(),
            readTimeoutSeconds = readTimeoutSeconds,
        )
        return AiAssistantRepository(
            api = if (configured) api else null,
            tokenProvider = tokenProvider,
            configured = configured,
        )
    }

    private fun sampleContext() = AssistantFinancialContextDto(
        monthKey = "2026-12",
        region = "MADRID",
        monthlyNetIncomeEur = 2850.0,
        baselineIncomeEur = 2500.0,
        additionalIncomeEur = 350.0,
        monthlyExpensesEur = 1600.0,
        availableSavingsEur = 1250.0,
        savingsRatePct = 43.9,
        topCategories = listOf(AssistantCategorySummaryDto("HOUSING", 900.0)),
        goalsSummary = listOf(AssistantGoalSummaryDto("EMERGENCY", 5000.0, 9600.0, 300.0)),
        mortgageScenariosSummary = listOf(
            AssistantMortgageSummaryDto("MADRID", 260000.0, 3.1, 30, "FIXED", 888.25, 31.2)
        ),
    )

    // =========================================================================
    // REPOSITORY + MOCKWEBSERVER TESTS
    // =========================================================================

    @Test
    fun repository_fetchUsage_sendsAuthHeadersAndParsesAuthoritativeQuota() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-premium-1",
                  "assistantEnabled": true,
                  "planTier": "PREMIUM",
                  "entitlements": {
                    "hasPremium": true,
                    "dailyAiLimit": 50
                  },
                  "consent": {
                    "accepted": true,
                    "policyVersion": "2026-12-v1",
                    "updatedAt": "2026-12-22T09:00:00Z"
                  },
                  "usage": {
                    "dateKey": "2026-12-22",
                    "planTier": "PREMIUM",
                    "dailyLimit": 50,
                    "usedToday": 12,
                    "reservedToday": 1,
                    "remainingToday": 37,
                    "resetAt": "2026-12-23T00:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val result = repo.fetchUsage()
        assertTrue(result.isSuccess)

        val body = result.getOrThrow()
        assertTrue(body.ok)
        assertEquals("uid-premium-1", body.uid)
        assertTrue(body.assistantEnabled)
        assertEquals("PREMIUM", body.planTier)
        assertEquals(true, body.consent?.accepted)
        assertEquals("2026-12-v1", body.consent?.policyVersion)
        assertEquals("2026-12-22T09:00:00Z", body.consent?.updatedAt)
        assertEquals("2026-12-22", body.usage?.dateKey)
        assertEquals(12, body.usage?.usedToday)
        assertEquals(1, body.usage?.reservedToday)
        assertEquals(50, body.usage?.dailyLimit)
        assertEquals(37, body.usage?.remainingToday)
        assertEquals("2026-12-23T00:00:00Z", body.usage?.resetAt)

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/v1/assistant/usage", req.path)
        assertEquals("Bearer id-token-v1", req.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v1", req.getHeader(HEADER_APP_CHECK))
    }

    @Test
    fun repository_fetchUsage_readsConsentAcceptedFalseCorrectly() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-free-1",
                  "assistantEnabled": true,
                  "planTier": "FREE",
                  "entitlements": {
                    "hasPremium": false,
                    "dailyAiLimit": 5
                  },
                  "consent": {
                    "accepted": false,
                    "policyVersion": "${AiUsagePolicy.CONSENT_VERSION}",
                    "updatedAt": "2026-12-22T08:30:00Z"
                  },
                  "usage": {
                    "dateKey": "2026-12-22",
                    "planTier": "FREE",
                    "dailyLimit": 5,
                    "usedToday": 0,
                    "reservedToday": 0,
                    "remainingToday": 5,
                    "resetAt": "2026-12-23T00:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()
        val body = repo.fetchUsage().getOrThrow()
        assertEquals(false, body.consent?.accepted)
        assertEquals(AiUsagePolicy.CONSENT_VERSION, body.consent?.policyVersion)
        assertEquals("2026-12-22T08:30:00Z", body.consent?.updatedAt)
    }

    @Test
    fun repository_updateConsent_serializesExactAcceptedAndPolicyVersion_andNeverLegacyFields() = runTest {
        // Case 1: Acceptance with nested `consent` response
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "uid": "uid-1",
                  "consent": {
                    "accepted": true,
                    "policyVersion": "${AiUsagePolicy.CONSENT_VERSION}",
                    "updatedAt": "2026-12-22T10:00:00Z"
                  }
                }
                """.trimIndent()
            )
        )
        // Case 2: Revocation with top-level response
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "ok": true,
                  "accepted": false,
                  "policyVersion": "${AiUsagePolicy.CONSENT_VERSION}",
                  "updatedAt": "2026-12-22T10:05:00Z"
                }
                """.trimIndent()
            )
        )

        val repo = buildRepo()

        val acceptResult = repo.updateConsent(true)
        assertTrue(acceptResult.isSuccess)
        val acceptResp = acceptResult.getOrThrow()
        assertEquals(true, acceptResp.resolvedAccepted)
        assertEquals(AiUsagePolicy.CONSENT_VERSION, acceptResp.resolvedPolicyVersion)
        assertEquals("2026-12-22T10:00:00Z", acceptResp.resolvedUpdatedAt)

        val acceptReq = server.takeRequest()
        assertEquals("POST", acceptReq.method)
        assertEquals("/api/v1/assistant/consent", acceptReq.path)
        assertEquals("Bearer id-token-v1", acceptReq.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v1", acceptReq.getHeader(HEADER_APP_CHECK))
        val acceptJson = acceptReq.body.readUtf8()
        assertTrue(acceptJson.contains("\"accepted\":true"))
        assertTrue(acceptJson.contains("\"policyVersion\":\"${AiUsagePolicy.CONSENT_VERSION}\""))
        assertFalse("Legacy field granted must never be serialized", acceptJson.contains("\"granted\""))
        assertFalse("Legacy field consentVersion must never be serialized", acceptJson.contains("\"consentVersion\""))
        assertFalse("Legacy field version must never be serialized", acceptJson.contains("\"version\""))

        val revokeResult = repo.updateConsent(false)
        assertTrue(revokeResult.isSuccess)
        val revokeResp = revokeResult.getOrThrow()
        assertEquals(false, revokeResp.resolvedAccepted)
        assertEquals(AiUsagePolicy.CONSENT_VERSION, revokeResp.resolvedPolicyVersion)
        assertEquals("2026-12-22T10:05:00Z", revokeResp.resolvedUpdatedAt)

        val revokeReq = server.takeRequest()
        val revokeJson = revokeReq.body.readUtf8()
        assertTrue(revokeJson.contains("\"accepted\":false"))
        assertTrue(revokeJson.contains("\"policyVersion\":\"${AiUsagePolicy.CONSENT_VERSION}\""))
        assertFalse("Legacy field granted must never be serialized", revokeJson.contains("\"granted\""))
        assertFalse("Legacy field consentVersion must never be serialized", revokeJson.contains("\"consentVersion\""))
        assertFalse("Legacy field version must never be serialized", revokeJson.contains("\"version\""))
    }

    @Test
    fun repository_sendChat_sendsHeadersMinimizedContextAndSanitizedLimits() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "requestId": "req-abc-123",
                  "conversationId": "primary",
                  "reply": "Tu esfuerzo hipotecario es del 31,2%.",
                  "model": "gemini-2.5-flash",
                  "quota": {
                    "planTier": "FREE",
                    "usedToday": 2,
                    "dailyLimit": 5,
                    "remainingToday": 3,
                    "resetsAtUtc": "2026-12-23T00:00:00Z",
                    "cooldownSeconds": 0,
                    "aiEnabled": true
                  }
                }
                """.trimIndent()
            )
        )

        val history = (1..15).map { idx ->
            AiChatMessage(
                id = "m$idx",
                role = if (idx % 2 == 0) "MODEL" else "USER",
                content = "x".repeat(2000),
            )
        }
        val repo = buildRepo()
        val key = "idem-unique-001"
        val result = repo.sendChatMessage(
            AiChatRequestPayload(
                conversationId = "primary",
                idempotencyKey = key,
                userPrompt = "p".repeat(3000),
                contextTag = "SUGGESTION",
                preferredLanguageCode = "es-ES",
                historyMessages = history,
                financialContext = sampleContext(),
            )
        )

        assertTrue(result.isSuccess)
        val chat = result.getOrThrow()
        assertEquals("req-abc-123", chat.requestId)
        assertEquals("Tu esfuerzo hipotecario es del 31,2%.", chat.reply)
        assertEquals(3, chat.quota?.remainingToday)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/v1/assistant/chat", req.path)
        assertEquals("Bearer id-token-v1", req.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v1", req.getHeader(HEADER_APP_CHECK))
        assertEquals(key, req.getHeader(HEADER_IDEMPOTENCY_KEY))

        val bodyText = req.body.readUtf8()
        assertTrue(bodyText.contains("\"contextTag\":\"GENERAL\""))
        assertTrue(bodyText.contains("\"preferredLanguage\":\"es\""))
        assertTrue(bodyText.contains("\"p".plus("p".repeat(1999))))
        assertFalse(bodyText.contains("\"p".plus("p".repeat(2000))))
        // Ensure no personal identifiers leak into financialContext JSON
        assertFalse(bodyText.contains("\"email\""))
        assertFalse(bodyText.contains("\"displayName\""))
        assertFalse(bodyText.contains("\"userId\""))
        assertFalse(bodyText.contains("\"note\""))
        assertFalse(bodyText.contains("\"merchant\""))
    }

    @Test
    fun repository_http401_refreshesTokensOnceAndReusesSameIdempotencyKey() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":"TOKEN_EXPIRED"}"""))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"requestId":"req-ok","conversationId":"primary","reply":"OK tras refresco"}"""
            )
        )

        val tokens = FakeTokenProvider()
        val repo = buildRepo(tokenProvider = tokens)
        val key = "idem-401-retry-key"
        val result = repo.sendChatMessage(
            AiChatRequestPayload(
                conversationId = "primary",
                idempotencyKey = key,
                userPrompt = "¿Cuánto puedo ahorrar?",
                financialContext = sampleContext(),
            )
        )

        assertTrue(result.isSuccess)
        assertEquals("OK tras refresco", result.getOrThrow().reply)
        assertEquals(1, tokens.forcedIdRefreshCount)
        assertEquals(1, tokens.forcedAppCheckRefreshCount)

        val req1 = server.takeRequest()
        val req2 = server.takeRequest()
        assertEquals("Bearer id-token-v1", req1.getHeader(HEADER_AUTHORIZATION))
        assertEquals("Bearer id-token-v2", req2.getHeader(HEADER_AUTHORIZATION))
        assertEquals("appcheck-v2", req2.getHeader(HEADER_APP_CHECK))
        assertEquals(key, req1.getHeader(HEADER_IDEMPOTENCY_KEY))
        assertEquals(key, req2.getHeader(HEADER_IDEMPOTENCY_KEY))
    }

    @Test
    fun repository_http401Twice_failsWithUnauthorizedWithoutLooping() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":"UNAUTHENTICATED"}"""))
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"code":"UNAUTHENTICATED"}"""))

        val tokens = FakeTokenProvider()
        val repo = buildRepo(tokenProvider = tokens)
        val result = repo.fetchUsage()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AiBackendException.Unauthorized)
        assertEquals(1, tokens.forcedIdRefreshCount)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun repository_http403_mapsSpecificDomainErrors() = runTest {
        val repo = buildRepo()

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"EMAIL_NOT_VERIFIED"}"""))
        assertTrue(repo.fetchUsage().exceptionOrNull() is AiBackendException.EmailNotVerified)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"CONSENT_REQUIRED"}"""))
        assertTrue(repo.fetchUsage().exceptionOrNull() is AiBackendException.ConsentRequired)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"APP_CHECK_FAILED"}"""))
        assertTrue(repo.fetchUsage().exceptionOrNull() is AiBackendException.AppCheckFailed)

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"code":"ACCOUNT_SUSPENDED"}"""))
        val generic = repo.fetchUsage().exceptionOrNull()
        assertTrue(generic is AiBackendException.Forbidden)
        assertEquals("ACCOUNT_SUSPENDED", (generic as AiBackendException.Forbidden).code)
    }

    @Test
    fun repository_http409_mapsConflictInFlightAsRetryable() = runTest {
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"code":"IDEMPOTENCY_IN_FLIGHT"}"""))
        val repo = buildRepo()
        val error = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()

        assertTrue(error is AiBackendException.ConflictInFlight)
        assertTrue((error as AiBackendException).isRetryable)
    }

    @Test
    fun repository_http429_mapsQuotaExceededAndCooldownWithRetryAfter() = runTest {
        val repo = buildRepo()

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .addHeader("Retry-After", "3600")
                .setBody("""{"code":"QUOTA_EXCEEDED"}""")
        )
        val quotaErr = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(quotaErr is AiBackendException.QuotaExceeded)
        assertEquals(3600, (quotaErr as AiBackendException.QuotaExceeded).retryAfterSeconds)
        assertFalse(quotaErr.isRetryable)

        server.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"code":"COOLDOWN_ACTIVE","retryAfterSeconds":7}""")
        )
        val cooldownErr = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(cooldownErr is AiBackendException.CooldownActive)
        assertEquals(7, (cooldownErr as AiBackendException.CooldownActive).retryAfterSeconds)
        assertFalse(cooldownErr.isRetryable)
    }

    @Test
    fun repository_http503And400_mapExpectedDomainErrors() = runTest {
        val repo = buildRepo()

        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"code":"AI_DISABLED"}"""))
        val disabled = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(disabled is AiBackendException.ServiceDisabled)
        assertFalse((disabled as AiBackendException).isRetryable)

        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"code":"INVALID_PAYLOAD"}"""))
        val badReq = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(badReq is AiBackendException.BadRequest)
        assertEquals("INVALID_PAYLOAD", (badReq as AiBackendException.BadRequest).code)
    }

    @Test
    fun repository_emptyReply_mapsToEmptyResponse() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"requestId":"r1","conversationId":"primary","reply":"   "}"""
            )
        )
        val repo = buildRepo()
        val err = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(err is AiBackendException.EmptyResponse)
    }

    @Test
    fun repository_timeout_mapsToRetryableTimeout() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBodyDelay(2, TimeUnit.SECONDS)
                .setBody("""{"requestId":"r1","conversationId":"primary","reply":"Tarde"}""")
        )
        val repo = buildRepo(readTimeoutSeconds = 1L)
        val err = repo.sendChatMessage(
            AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
        ).exceptionOrNull()
        assertTrue(err is AiBackendException.Timeout)
        assertTrue((err as AiBackendException).isRetryable)
    }

    @Test
    fun repository_unconfiguredOrUnverifiedEmail_sendsZeroRequests() = runTest {
        val unconfiguredRepo = buildRepo(configured = false)
        assertTrue(unconfiguredRepo.fetchUsage().exceptionOrNull() is AiBackendException.BackendNotConfigured)
        assertTrue(
            unconfiguredRepo.sendChatMessage(
                AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
            ).exceptionOrNull() is AiBackendException.BackendNotConfigured
        )

        val unverifiedRepo = buildRepo(tokenProvider = FakeTokenProvider(emailVerified = false))
        assertTrue(
            unverifiedRepo.sendChatMessage(
                AiChatRequestPayload(conversationId = "primary", userPrompt = "Hola")
            ).exceptionOrNull() is AiBackendException.EmailNotVerified
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun backendUrlValidation_enforcesHttpsOnly() {
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl(""))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("http://staging.finantool.es"))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("not-a-url"))
        assertFalse(BackendApiFactory.isValidHttpsBaseUrl("https://"))
        assertTrue(BackendApiFactory.isValidHttpsBaseUrl("https://staging.finantool.es"))
    }

    @Test
    fun fitFinancialContext_trimsOversizedPayloadUnderLimit() {
        val oversized = sampleContext().copy(
            topCategories = (1..25).map { AssistantCategorySummaryDto("CATEGORY_LONG_CODE_$it", it * 100.0) },
            goalsSummary = (1..20).map { AssistantGoalSummaryDto("GOAL_TYPE_$it", 1000.0, 10000.0, 200.0) },
            mortgageScenariosSummary = (1..15).map {
                AssistantMortgageSummaryDto("COMUNIDAD_VALENCIANA", 300000.0, 3.2, 30, "FIXED", 1000.0, 30.0)
            },
        )
        val fitted = AiPayloadLimits.fitFinancialContext(oversized)
        assertNotNull(fitted)
        assertTrue(AiPayloadLimits.serializedSize(fitted!!) <= AiPayloadLimits.MAX_CONTEXT_SNAPSHOT_CHARS)
    }

    // =========================================================================
    // CONTROLLER (VIEWMODEL AI LAYER) TESTS
    // =========================================================================

    private fun createController(
        client: FakeAiChatClient,
        consentStore: FakeAiConsentStore = FakeAiConsentStore(),
        persistence: FakeHistoryPersistence = FakeHistoryPersistence(),
        events: MutableList<SnackbarEvent> = mutableListOf(),
        uuidFactory: () -> String = { "uuid-fixed-1" },
        scope: TestScope,
    ): AiAssistantController = AiAssistantController(
        aiClient = client,
        persistence = persistence,
        consentStore = consentStore,
        scope = scope,
        onEvent = { events.add(it) },
        uuidFactory = uuidFactory,
    )

    @Test
    fun controller_blocksSendWhenConsentUnknownOrDeclined() = runTest(UnconfinedTestDispatcher()) {
        val events = mutableListOf<SnackbarEvent>()
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = AssistantConsentStateDto(
                        accepted = false,
                        policyVersion = AiUsagePolicy.CONSENT_VERSION,
                        updatedAt = "2026-12-22T09:00:00Z",
                    ),
                    usage = AssistantUsageDetailsDto(
                        dateKey = "2026-12-22",
                        planTier = "FREE",
                        dailyLimit = 5,
                        usedToday = 0,
                        reservedToday = 0,
                        remainingToday = 5,
                    ),
                )
            )
        )
        val persistence = FakeHistoryPersistence()
        val controller = createController(client, persistence = persistence, events = events, scope = this)

        assertEquals(AiConsentStatus.DECLINED, controller.consentState.value)
        controller.sendMessage("¿Cómo voy?", "GENERAL", "es", emptyList(), sampleContext())

        assertTrue(client.chatRequests.isEmpty())
        assertTrue(persistence.savedMessages.isEmpty())
        assertTrue(events.contains(SnackbarEvent.AiConsentRequired))
    }

    @Test
    fun controller_acceptAndRevokeConsent_syncsWithBackendAndNeverFakesSuccessOnNetworkError() = runTest(UnconfinedTestDispatcher()) {
        val events = mutableListOf<SnackbarEvent>()
        val consentStore = FakeAiConsentStore(AiConsentStatus.UNKNOWN)
        var currentUsageConsent: AssistantConsentStateDto? = null
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = currentUsageConsent,
                    usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 0, remainingToday = 5),
                )
            ),
            consentResult = Result.failure(AiBackendException.NetworkError),
        )
        val controller = createController(client, consentStore = consentStore, events = events, scope = this)

        // 1. Network failure on acceptance must NOT mark consent GRANTED
        controller.setConsent(true)
        assertEquals(AiConsentStatus.UNKNOWN, controller.consentState.value)
        assertEquals(AiConsentStatus.UNKNOWN, consentStore.getConsent())
        assertTrue(events.contains(SnackbarEvent.AiConsentSyncFailed))

        // 2. Acceptance succeeds and refreshes usage
        val usageBefore = client.usageCallCount
        currentUsageConsent = AssistantConsentStateDto(
            accepted = true,
            policyVersion = AiUsagePolicy.CONSENT_VERSION,
            updatedAt = "2026-12-22T10:00:00Z",
        )
        client.usageResult = Result.success(
            AssistantUsageResponse(
                ok = true,
                assistantEnabled = true,
                planTier = "FREE",
                consent = currentUsageConsent,
                usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 0, remainingToday = 5),
            )
        )
        client.consentResult = Result.success(
            AssistantConsentResponse(
                ok = true,
                consent = currentUsageConsent,
            )
        )
        controller.setConsent(true)
        assertEquals(AiConsentStatus.GRANTED, controller.consentState.value)
        assertEquals(AiConsentStatus.GRANTED, consentStore.getConsent())
        assertTrue(client.usageCallCount > usageBefore)

        // 3. Network failure on revocation must NOT fake DECLINED locally
        client.consentResult = Result.failure(AiBackendException.NetworkError)
        controller.setConsent(false)
        assertEquals(AiConsentStatus.GRANTED, controller.consentState.value)
        assertEquals(AiConsentStatus.GRANTED, consentStore.getConsent())

        // 4. Successful revocation moves to DECLINED and blocks subsequent chat
        val revokedConsent = AssistantConsentStateDto(
            accepted = false,
            policyVersion = AiUsagePolicy.CONSENT_VERSION,
            updatedAt = "2026-12-22T10:05:00Z",
        )
        client.usageResult = Result.success(
            AssistantUsageResponse(
                ok = true,
                assistantEnabled = true,
                planTier = "FREE",
                consent = revokedConsent,
                usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 0, remainingToday = 5),
            )
        )
        client.consentResult = Result.success(
            AssistantConsentResponse(ok = true, consent = revokedConsent)
        )
        controller.setConsent(false)
        assertEquals(AiConsentStatus.DECLINED, controller.consentState.value)
        assertEquals(AiConsentStatus.DECLINED, consentStore.getConsent())

        controller.sendMessage("¿Puedes analizar mi hipoteca?", "MORTGAGE", "es", emptyList(), sampleContext())
        assertTrue(client.chatRequests.isEmpty())
        assertTrue(events.contains(SnackbarEvent.AiConsentRequired))
    }

    @Test
    fun controller_serverConsentOverwritesStaleLocalCache() = runTest(UnconfinedTestDispatcher()) {
        // Local DataStore falsely caches GRANTED while server reports accepted=false
        val staleStore = FakeAiConsentStore(AiConsentStatus.GRANTED)
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = AssistantConsentStateDto(
                        accepted = false,
                        policyVersion = AiUsagePolicy.CONSENT_VERSION,
                        updatedAt = "2026-12-22T11:00:00Z",
                    ),
                    usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 0, remainingToday = 5),
                )
            )
        )
        val controller = createController(client, consentStore = staleStore, scope = this)

        assertEquals(AiConsentStatus.DECLINED, controller.consentState.value)
        assertEquals(AiConsentStatus.DECLINED, staleStore.getConsent())
        controller.sendMessage("Hola", "GENERAL", "es", emptyList(), sampleContext())
        assertTrue(client.chatRequests.isEmpty())
    }

    @Test
    fun controller_simulatedReinstall_recoversConsentFromServer() = runTest(UnconfinedTestDispatcher()) {
        // Fresh DataStore after app reinstall starts UNKNOWN
        val freshStore = FakeAiConsentStore(AiConsentStatus.UNKNOWN)
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = AssistantConsentStateDto(
                        accepted = true,
                        policyVersion = AiUsagePolicy.CONSENT_VERSION,
                        updatedAt = "2026-12-20T09:00:00Z",
                    ),
                    usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 1, remainingToday = 4),
                )
            )
        )
        val controller = createController(client, consentStore = freshStore, scope = this)

        assertEquals(AiConsentStatus.GRANTED, controller.consentState.value)
        assertEquals(AiConsentStatus.GRANTED, freshStore.getConsent())
    }

    @Test
    fun controller_outdatedPolicyVersion_requiresNewConsentAndOverwritesLocalCache() = runTest(UnconfinedTestDispatcher()) {
        val events = mutableListOf<SnackbarEvent>()
        val staleStore = FakeAiConsentStore(AiConsentStatus.GRANTED)
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = AssistantConsentStateDto(
                        accepted = true,
                        policyVersion = "2025-01-v1", // Outdated policy version
                        updatedAt = "2025-02-01T09:00:00Z",
                    ),
                    usage = AssistantUsageDetailsDto(dailyLimit = 5, usedToday = 0, remainingToday = 5),
                )
            )
        )
        val controller = createController(client, consentStore = staleStore, events = events, scope = this)

        // Outdated version MUST NOT be accepted as GRANTED
        assertEquals(AiConsentStatus.UNKNOWN, controller.consentState.value)
        assertEquals(AiConsentStatus.UNKNOWN, staleStore.getConsent())

        // Sending a chat message is blocked until user re-accepts current policyVersion
        controller.sendMessage("Resumen de gastos", "BUDGET", "es", emptyList(), sampleContext())
        assertTrue(client.chatRequests.isEmpty())
        assertTrue(events.contains(SnackbarEvent.AiConsentRequired))
    }

    @Test
    fun controller_quotaExhausted_blocksSendWithoutCallingChat() = runTest(UnconfinedTestDispatcher()) {
        val events = mutableListOf<SnackbarEvent>()
        val client = FakeAiChatClient(
            usageResult = Result.success(
                AssistantUsageResponse(
                    ok = true,
                    assistantEnabled = true,
                    planTier = "FREE",
                    consent = AssistantConsentStateDto(
                        accepted = true,
                        policyVersion = AiUsagePolicy.CONSENT_VERSION,
                        updatedAt = "2026-12-22T09:00:00Z",
                    ),
                    usage = AssistantUsageDetailsDto(
                        dateKey = "2026-12-22",
                        planTier = "FREE",
                        dailyLimit = 5,
                        usedToday = 5,
                        reservedToday = 0,
                        remainingToday = 0,
                    ),
                )
            )
        )
        val controller = createController(client, events = events, scope = this)

        assertTrue(controller.usageState.value.isLimitReached)
        controller.sendMessage("Dame consejo", "GENERAL", "es", emptyList(), sampleContext())

        assertTrue(client.chatRequests.isEmpty())
        assertTrue(controller.streamState.value is AiStreamState.Error)
        assertTrue((controller.streamState.value as AiStreamState.Error).kind is AiErrorKind.LimitReached)
        assertTrue(events.any { it is SnackbarEvent.AiLimitReached })
    }

    @Test
    fun controller_retryAfterTimeout_reusesIdempotencyKeyAndAvoidsDuplicateUserMessage() = runTest(UnconfinedTestDispatcher()) {
        var attempt = 0
        val client = FakeAiChatClient(
            chatHandler = {
                attempt++
                if (attempt == 1) {
                    Result.failure(AiBackendException.Timeout)
                } else {
                    Result.success(
                        AiChatResult(
                            requestId = "req-2",
                            conversationId = it.conversationId,
                            reply = "Respuesta recuperada",
                            quota = AssistantQuotaDto(
                                planTier = "FREE",
                                usedToday = 2,
                                dailyLimit = 5,
                                remainingToday = 3,
                                aiEnabled = true,
                            ),
                        )
                    )
                }
            }
        )
        val persistence = FakeHistoryPersistence()
        var counter = 0
        val controller = createController(
            client = client,
            persistence = persistence,
            uuidFactory = { "idem-${++counter}" },
            scope = this,
        )

        controller.sendMessage("¿Me conviene fija o variable?", "MORTGAGE", "es", emptyList(), sampleContext())
        assertTrue(controller.canRetryLastFailed.value)
        assertEquals(AiStreamState.Error(AiErrorKind.Timeout), controller.streamState.value)
        assertEquals(1, persistence.savedMessages.count { it.first == "USER" })

        controller.retryLastFailed(emptyList(), sampleContext())

        assertFalse(controller.canRetryLastFailed.value)
        assertEquals(AiStreamState.Idle, controller.streamState.value)
        assertEquals(2, client.chatRequests.size)
        // Exact same Idempotency-Key reused across retry
        assertEquals("idem-1", client.chatRequests[0].idempotencyKey)
        assertEquals("idem-1", client.chatRequests[1].idempotencyKey)
        // USER saved ONLY ONCE, MODEL saved once
        assertEquals(1, persistence.savedMessages.count { it.first == "USER" })
        assertEquals(1, persistence.savedMessages.count { it.first == "MODEL" })
        // Authoritative quota updated from chat response
        assertEquals(2, controller.usageState.value.usedToday)
        assertEquals(3, controller.usageState.value.remainingToday)
    }

    @Test
    fun controller_nonRetryableErrors_clearRetryAndUpdateState() = runTest(UnconfinedTestDispatcher()) {
        val client = FakeAiChatClient(
            chatHandler = { Result.failure(AiBackendException.ServiceDisabled) }
        )
        val controller = createController(client, scope = this)

        controller.sendMessage("Hola", "GENERAL", "es", emptyList(), sampleContext())
        assertFalse(controller.canRetryLastFailed.value)
        assertFalse(controller.usageState.value.aiEnabled)
        assertEquals(AiStreamState.Error(AiErrorKind.ServiceDisabled), controller.streamState.value)

        // Reset aiEnabled for ConsentRequired test
        val consentClient = FakeAiChatClient(
            chatHandler = { Result.failure(AiBackendException.ConsentRequired) }
        )
        val consentStore = FakeAiConsentStore(AiConsentStatus.GRANTED)
        val consentCtrl = createController(consentClient, consentStore = consentStore, scope = this)
        consentCtrl.sendMessage("Hola", "GENERAL", "es", emptyList(), sampleContext())
        assertFalse(consentCtrl.canRetryLastFailed.value)
        assertEquals(AiConsentStatus.DECLINED, consentCtrl.consentState.value)
        assertEquals(AiConsentStatus.DECLINED, consentStore.getConsent())
    }

    @Test
    fun controller_unconfiguredBackend_refusesSendHonestly() = runTest(UnconfinedTestDispatcher()) {
        val client = FakeAiChatClient(isConfigured = false)
        val controller = createController(client, scope = this)

        assertFalse(controller.isBackendConfigured)
        assertFalse(controller.usageState.value.isAuthoritative)
        assertFalse(controller.usageState.value.aiEnabled)

        controller.sendMessage("Hola", "GENERAL", "es", emptyList(), sampleContext())
        assertEquals(AiStreamState.Error(AiErrorKind.BackendNotConfigured), controller.streamState.value)
        assertTrue(client.chatRequests.isEmpty())
    }
}
