package com.example.data.billing

import android.util.Log
import com.example.data.firebase.AuthTokenProvider
import com.example.data.firebase.FirebaseAuthTokenProvider
import com.example.data.network.AssistantApiErrorBody
import com.example.data.network.BackendApiFactory
import com.example.data.network.BackendEnvironmentConfig
import com.example.data.network.FinanToolBackendApi
import com.example.data.network.PlayBillingStatusResponse
import com.example.data.network.PlayVerifyPurchaseRequest
import com.example.data.network.PlayVerifyPurchaseResponse
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale

private const val TAG = "BillingRepo"

/** Domain exceptions for backend Play Billing verification and status endpoints (Sprint 4C.2). */
sealed class BillingBackendException(
    message: String,
    val isTransientVerificationFailure: Boolean = false,
) : Exception(message) {
    data object BackendNotConfigured : BillingBackendException("Backend URL not configured")
    data object Unauthorized : BillingBackendException("Authentication required")
    data object AppCheckFailed : BillingBackendException("App Check verification failed")
    data object EmailNotVerified : BillingBackendException("Email verification required")
    data object ObfuscatedAccountMismatch : BillingBackendException("Purchase belongs to a different account hash")
    data object TokenAlreadyOwnedByOtherAccount : BillingBackendException("Purchase token linked to another account")
    data class Forbidden(val code: String?) : BillingBackendException("Access forbidden")
    data class BadRequest(val code: String?) : BillingBackendException("Invalid purchase payload")
    data object GooglePlayApiError : BillingBackendException("Google Play verification upstream error", isTransientVerificationFailure = true)
    data object ServiceUnavailable : BillingBackendException("Billing verification temporarily unavailable", isTransientVerificationFailure = true)
    data object EmptyResponse : BillingBackendException("Empty billing response", isTransientVerificationFailure = true)
    data object Timeout : BillingBackendException("Billing request timed out", isTransientVerificationFailure = true)
    data object NetworkError : BillingBackendException("Network unavailable", isTransientVerificationFailure = true)
    data class ServerError(val httpCode: Int) : BillingBackendException("Server error", isTransientVerificationFailure = httpCode >= 500)
}

interface BillingBackendClient {
    val isConfigured: Boolean
    fun isEmailVerified(): Boolean
    suspend fun fetchStatus(): Result<PlayBillingStatusResponse>
    suspend fun verifyPurchase(
        purchaseToken: String,
        productId: String,
        basePlanId: String? = null,
    ): Result<PlayVerifyPurchaseResponse>
}

/**
 * Retrofit-backed billing repository aligned with Sprint 4C.1 backend endpoints:
 * - `POST /api/v1/billing/google-play/verify` -> [PlayVerifyPurchaseResponse]
 * - `GET  /api/v1/billing/status` -> [PlayBillingStatusResponse]
 *
 * Security rules:
 * - Attaches `Authorization: Bearer <Firebase ID Token>` and `X-Firebase-AppCheck`.
 * - Single forced token-refresh retry on HTTP 401 ONLY.
 * - No blind retries on 4xx/409/5xx verification failures.
 * - Never logs `purchaseToken`, `Authorization`, `X-Firebase-AppCheck`, or UID hashes.
 */
class BillingRepository(
    private val api: FinanToolBackendApi?,
    private val tokenProvider: AuthTokenProvider,
    private val configured: Boolean,
) : BillingBackendClient {

    constructor(
        config: BackendEnvironmentConfig = BackendEnvironmentConfig.fromBuildConfig(),
        tokenProvider: AuthTokenProvider = FirebaseAuthTokenProvider(),
    ) : this(
        api = if (config.isConfigured) BackendApiFactory.create(config.baseUrl) else null,
        tokenProvider = tokenProvider,
        configured = config.isConfigured,
    )

    private val errorAdapter by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            .adapter(AssistantApiErrorBody::class.java)
    }

    override val isConfigured: Boolean
        get() = configured && api != null

    override fun isEmailVerified(): Boolean = tokenProvider.isEmailVerified()

    override suspend fun fetchStatus(): Result<PlayBillingStatusResponse> {
        val service = api ?: return Result.failure(BillingBackendException.BackendNotConfigured)
        if (!configured) return Result.failure(BillingBackendException.BackendNotConfigured)
        return executeWithAuthRetry { bearer, appCheck ->
            service.getBillingStatus(
                bearerToken = bearer,
                appCheckToken = appCheck,
            )
        }
    }

    override suspend fun verifyPurchase(
        purchaseToken: String,
        productId: String,
        basePlanId: String?,
    ): Result<PlayVerifyPurchaseResponse> {
        val service = api ?: return Result.failure(BillingBackendException.BackendNotConfigured)
        if (!configured) return Result.failure(BillingBackendException.BackendNotConfigured)
        if (purchaseToken.isBlank()) {
            return Result.failure(BillingBackendException.BadRequest("EMPTY_PURCHASE_TOKEN"))
        }
        val normalizedBasePlan: String? = if (basePlanId == null) {
            null
        } else {
            val candidate = basePlanId.trim().lowercase(Locale.ROOT)
            if (candidate !in BillingCatalog.ALLOWED_BASE_PLANS) {
                return Result.failure(BillingBackendException.BadRequest("INVALID_BASE_PLAN"))
            }
            candidate
        }

        val request = PlayVerifyPurchaseRequest(
            purchaseToken = purchaseToken,
            productId = productId.trim(),
            basePlanId = normalizedBasePlan,
        )
        return executeWithAuthRetry { bearer, appCheck ->
            service.verifyGooglePlayPurchase(
                bearerToken = bearer,
                appCheckToken = appCheck,
                request = request,
            )
        }
    }

    private suspend fun <T> executeWithAuthRetry(
        call: suspend (bearerToken: String, appCheckToken: String?) -> Response<T>,
    ): Result<T> {
        return try {
            val firstIdToken = tokenProvider.getIdToken(forceRefresh = false)
                ?: return Result.failure(BillingBackendException.Unauthorized)
            val firstAppCheck = tokenProvider.getAppCheckToken(forceRefresh = false)

            var response = call("Bearer $firstIdToken", firstAppCheck)
            if (response.code() == 401) {
                val refreshedIdToken = tokenProvider.getIdToken(forceRefresh = true)
                    ?: return Result.failure(BillingBackendException.Unauthorized)
                val refreshedAppCheck = tokenProvider.getAppCheckToken(forceRefresh = true)
                response = call("Bearer $refreshedIdToken", refreshedAppCheck)
            }

            if (response.isSuccessful) {
                val body = response.body()
                    ?: return Result.failure(BillingBackendException.EmptyResponse)
                Result.success(body)
            } else {
                Result.failure(mapHttpError(response))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            Log.w(TAG, "Billing backend request timed out")
            Result.failure(BillingBackendException.Timeout)
        } catch (_: IOException) {
            Log.w(TAG, "Billing backend network error")
            Result.failure(BillingBackendException.NetworkError)
        } catch (e: BillingBackendException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.w(TAG, "Unexpected billing backend error: ${e.javaClass.simpleName}")
            Result.failure(BillingBackendException.ServerError(500))
        }
    }

    private fun <T> mapHttpError(response: Response<T>): BillingBackendException {
        val code = response.code()
        val parsed = try {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { errorAdapter.fromJson(it) }
        } catch (_: Exception) {
            null
        }
        val errCode = (parsed?.code ?: parsed?.error)?.uppercase(Locale.ROOT)
        Log.w(TAG, "Billing backend HTTP error status=$code code=${errCode ?: "UNKNOWN"}")

        return when (code) {
            400 -> BillingBackendException.BadRequest(errCode)
            401 -> BillingBackendException.Unauthorized
            403 -> when {
                errCode == "EMAIL_NOT_VERIFIED" || errCode == "EMAIL_VERIFICATION_REQUIRED" ->
                    BillingBackendException.EmailNotVerified
                errCode == "OBFUSCATED_ACCOUNT_MISMATCH" ->
                    BillingBackendException.ObfuscatedAccountMismatch
                errCode?.contains("APP_CHECK") == true ->
                    BillingBackendException.AppCheckFailed
                else -> BillingBackendException.Forbidden(errCode)
            }
            409 -> BillingBackendException.TokenAlreadyOwnedByOtherAccount
            502 -> BillingBackendException.GooglePlayApiError
            503 -> BillingBackendException.ServiceUnavailable
            else -> BillingBackendException.ServerError(code)
        }
    }
}
