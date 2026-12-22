package com.example.data.firebase

import android.util.Log
import com.example.BuildConfig
import com.example.ui.i18n.FinanToolStrings
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

enum class FirestoreErrorKind {
    QUOTA_EXCEEDED,
    PERMISSION_DENIED,
    UNAVAILABLE,
    VALIDATION,
    UNKNOWN,
}

/**
 * Logs Firestore diagnostics safely without exposing PII (email, UID, or provider info)
 * in release builds. Detailed operational context is emitted only in debug builds.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
) {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val code = (rootError as? FirebaseFirestoreException)?.code?.name ?: rootError.javaClass.simpleName

    if (BuildConfig.DEBUG) {
        // Redact user ID segments even in debug logs to reduce accidental PII leakage.
        val sanitizedPath = path?.replace(Regex("users/[^/]+"), "users/[redacted]")
        Log.e(
            "FirestoreError",
            "op=${operationType.value} path=$sanitizedPath code=$code msg=${rootError.message}",
        )
    } else {
        // Release logs emit only non-PII operation & error code.
        Log.e("FirestoreError", "op=${operationType.value} code=$code")
    }
}

fun classifyFirestoreError(exception: Throwable): FirestoreErrorKind {
    val root = generateSequence(exception) { it.cause }
        .firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
    val msg = root?.message?.lowercase().orEmpty()
    return when {
        "quota exceeded" in msg -> FirestoreErrorKind.QUOTA_EXCEEDED
        root?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED -> FirestoreErrorKind.PERMISSION_DENIED
        root?.code == FirebaseFirestoreException.Code.UNAVAILABLE -> FirestoreErrorKind.UNAVAILABLE
        exception is IllegalArgumentException -> FirestoreErrorKind.VALIDATION
        else -> FirestoreErrorKind.UNKNOWN
    }
}

fun userFriendlyFirestoreMessage(
    exception: Throwable,
    strings: FinanToolStrings? = null,
): String {
    val kind = classifyFirestoreError(exception)
    return if (strings != null) {
        when (kind) {
            FirestoreErrorKind.QUOTA_EXCEEDED -> strings.errQuotaExceeded
            FirestoreErrorKind.PERMISSION_DENIED -> strings.errPermissionDenied
            FirestoreErrorKind.UNAVAILABLE -> strings.errCloudUnavailable
            FirestoreErrorKind.VALIDATION -> exception.localizedMessage?.takeIf { it.isNotBlank() } ?: strings.errInvalidInput
            FirestoreErrorKind.UNKNOWN -> strings.errCloudGeneric
        }
    } else {
        when (kind) {
            FirestoreErrorKind.QUOTA_EXCEEDED -> "Daily cloud database quota exceeded. Please try again tomorrow."
            FirestoreErrorKind.PERMISSION_DENIED -> "Permission denied. Please sign in again or check your entry values."
            FirestoreErrorKind.UNAVAILABLE -> "Cloud sync is temporarily unavailable. Check your connection."
            FirestoreErrorKind.VALIDATION -> exception.localizedMessage?.takeIf { it.isNotBlank() } ?: "Please check the entered values."
            FirestoreErrorKind.UNKNOWN -> "Cloud operation failed."
        }
    }
}
