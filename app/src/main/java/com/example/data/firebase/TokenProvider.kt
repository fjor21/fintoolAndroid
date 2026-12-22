package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.auth
import kotlinx.coroutines.tasks.await

private const val TOKEN_TAG = "AuthTokenProvider"

/**
 * Abstraction for supplying short-lived Firebase ID and App Check tokens to backend HTTP calls.
 * Implementations MUST never log token values.
 */
interface AuthTokenProvider {
    suspend fun getIdToken(forceRefresh: Boolean = false): String?
    suspend fun getAppCheckToken(forceRefresh: Boolean = false): String?
    fun isEmailVerified(): Boolean
}

class FirebaseAuthTokenProvider : AuthTokenProvider {

    override suspend fun getIdToken(forceRefresh: Boolean): String? = try {
        Firebase.auth.currentUser?.getIdToken(forceRefresh)?.await()?.token?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.w(TOKEN_TAG, "Unable to retrieve Firebase ID token: ${e.javaClass.simpleName}")
        null
    }

    override suspend fun getAppCheckToken(forceRefresh: Boolean): String? = try {
        FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh).await().token.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        Log.w(TOKEN_TAG, "Unable to retrieve Firebase App Check token: ${e.javaClass.simpleName}")
        null
    }

    override fun isEmailVerified(): Boolean =
        Firebase.auth.currentUser?.isEmailVerified ?: false
}
