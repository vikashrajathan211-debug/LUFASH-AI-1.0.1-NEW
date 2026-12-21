package com.lufash.ai.auth

import android.content.Context
import com.lufash.ai.R

/**
 * Validates Firebase & Google OAuth configuration generated from app/google-services.json
 * and res/values/firebase_applet_config.xml. Never prints or logs secret values or full keys.
 */
object AuthConfigValidator {

    private val FIREBASE_APP_ID_REGEX = Regex("^1:\\d+:android:[a-fA-F0-9]+$")
    private val PLACEHOLDER_MARKERS = listOf("placeholder", "remixed-project-id", "your_", "example")

    fun readSnapshot(context: Context): AuthConfigSnapshot {
        val appContext = context.applicationContext
        fun readString(resId: Int): String =
            runCatching { appContext.getString(resId).trim() }.getOrDefault("")

        return AuthConfigSnapshot(
            projectId = readString(R.string.project_id),
            googleAppId = readString(R.string.google_app_id),
            defaultWebClientId = readString(R.string.default_web_client_id),
            firestoreDatabaseId = readString(R.string.firestore_database_id),
            packageName = appContext.packageName.orEmpty().trim(),
        )
    }

    fun validate(snapshot: AuthConfigSnapshot): AuthConfigValidationResult {
        val issues = mutableListOf<String>()

        if (snapshot.projectId.isBlank() || containsPlaceholder(snapshot.projectId)) {
            issues += "Firebase project_id is missing or contains a placeholder."
        }
        if (!FIREBASE_APP_ID_REGEX.matches(snapshot.googleAppId)) {
            issues += "Firebase google_app_id format is invalid."
        }
        if (snapshot.defaultWebClientId.isBlank() ||
            !snapshot.defaultWebClientId.endsWith(".apps.googleusercontent.com") ||
            containsPlaceholder(snapshot.defaultWebClientId)
        ) {
            issues += "Web OAuth client ID (default_web_client_id) is missing or invalid."
        }
        if (snapshot.firestoreDatabaseId.isBlank() || containsPlaceholder(snapshot.firestoreDatabaseId)) {
            issues += "Firestore database ID is missing or contains a placeholder."
        }
        if (snapshot.packageName.isBlank() || !snapshot.packageName.contains('.')) {
            issues += "Android packageName is invalid."
        }

        val valid = issues.isEmpty()
        val summary = if (valid) {
            "Valid Android Firebase config (${snapshot.projectId} · ${snapshot.packageName})"
        } else {
            issues.joinToString(" ")
        }
        return AuthConfigValidationResult(
            isValid = valid,
            issues = issues,
            summary = summary,
        )
    }

    private fun containsPlaceholder(value: String): Boolean {
        val lower = value.lowercase()
        return PLACEHOLDER_MARKERS.any { lower.contains(it) }
    }
}
