package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp

private const val TAG = "AppCheckInit"

/**
 * Configures Firebase App Check before any Firestore / Auth / AI Logic call.
 *
 * Delegates provider installation to `installPlatformAppCheckProvider` split across
 * `src/debug` (`DebugAppCheckProviderFactory`) and `src/release` (`RecaptchaAppCheckProviderFactory`,
 * prepared for future Play Integrity migration without modifying Firebase Console).
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        installPlatformAppCheckProvider(context, intent)
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check: ${e.javaClass.simpleName}")
    }
}
