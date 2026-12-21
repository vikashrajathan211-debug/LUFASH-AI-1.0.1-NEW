package com.lufash.ai.auth

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

/**
 * Logs structured, non-PII diagnostic JSON for Firestore failures without exposing
 * tokens, emails, display names, or request payloads.
 */
fun handleFirestoreError(
    exception: Exception,
    operationType: OperationType,
    path: String,
): String {
    if (exception is CancellationException) throw exception
    val uid = runCatching { Firebase.auth.currentUser?.uid.orEmpty() }.getOrDefault("")
    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.value)
        put("path", path)
        put("authenticated", uid.isNotEmpty())
    }
    Log.e("FirestoreError", payload.toString())
    return exception.localizedMessage ?: "Cloud sync encountered an error."
}
