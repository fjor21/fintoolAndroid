package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

/**
 * Release-only App Check provider installer. Lives exclusively in `src/release` and has
 * zero references to `DebugAppCheckProviderFactory` or `firebase-appcheck-debug`.
 *
 * Play Integrity Migration Plan (NOT activated yet — do not touch Firebase Console):
 * 1. Add `firebase-appcheck-playintegrity` dependency to `gradle/libs.versions.toml` and `app/build.gradle.kts`.
 * 2. Register Play Store app signing SHA-256 in Firebase Console -> App Check -> Play Integrity.
 * 3. Replace `RecaptchaAppCheckProviderFactory.getInstance(siteKey)` with
 *    `PlayIntegrityAppCheckProviderFactory.getInstance()`.
 */
internal fun installPlatformAppCheckProvider(context: Context, @Suppress("UNUSED_PARAMETER") intent: Intent?) {
    val siteKey = context.getString(R.string.recaptcha_site_key).trim()
    if (siteKey.isNotEmpty()) {
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
        )
    } else {
        Log.e(TAG, "recaptcha_site_key is empty; release App Check provider not installed.")
    }
}
