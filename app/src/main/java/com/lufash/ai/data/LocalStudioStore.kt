package com.lufash.ai.data

import android.content.Context
import android.content.SharedPreferences
import com.lufash.ai.model.GenerationCheckpoint
import com.lufash.ai.model.InstalledLocalModelRecord
import com.lufash.ai.model.PerformanceProfileId
import com.lufash.ai.model.VideoCreation
import com.lufash.ai.model.VideoGenerationJob
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class LocalStudioStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getOrCreateGuestId(): String {
        val existing = prefs.getString(KEY_GUEST_ID, null)
        if (!existing.isNullOrBlank() && existing.length >= 6) return existing
        val created = "guest_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        prefs.edit().putString(KEY_GUEST_ID, created).apply()
        return created
    }

    fun formatShortGuestId(guestId: String): String {
        if (guestId.isBlank()) return "Local Device"
        return if (guestId.length > 14) "${guestId.take(12)}…" else guestId
    }

    fun loadCreations(): List<VideoCreation> = decodeOrDefault(KEY_CREATIONS, emptyList())

    fun saveCreations(items: List<VideoCreation>) {
        runCatching {
            prefs.edit().putString(KEY_CREATIONS, json.encodeToString(items.take(50))).apply()
        }
    }

    fun loadJobs(): List<VideoGenerationJob> = decodeOrDefault(KEY_JOBS, emptyList())

    fun saveJobs(items: List<VideoGenerationJob>) {
        runCatching {
            prefs.edit().putString(KEY_JOBS, json.encodeToString(items.take(30))).apply()
        }
    }

    fun loadInstalledLocalModels(): Map<String, InstalledLocalModelRecord> =
        decodeOrDefault(KEY_LOCAL_MODELS, emptyMap())

    fun saveInstalledLocalModels(records: Map<String, InstalledLocalModelRecord>) {
        runCatching {
            prefs.edit().putString(KEY_LOCAL_MODELS, json.encodeToString(records)).apply()
        }
    }

    fun getActiveLocalModelId(): String =
        prefs.getString(KEY_ACTIVE_MODEL, "sd15_animatediff_q4_vulkan")
            ?: "sd15_animatediff_q4_vulkan"

    fun setActiveLocalModelId(id: String) {
        prefs.edit().putString(KEY_ACTIVE_MODEL, id).apply()
    }

    fun getPerformanceProfile(): PerformanceProfileId {
        val raw = prefs.getString(KEY_PERF_PROFILE, null)
        return PerformanceProfileId.entries.firstOrNull { it.name == raw }
            ?: PerformanceProfileId.BALANCED
    }

    fun savePerformanceProfile(profile: PerformanceProfileId) {
        prefs.edit().putString(KEY_PERF_PROFILE, profile.name).apply()
    }

    fun getLongGenerationMode(): Boolean = prefs.getBoolean(KEY_LONG_GEN, false)

    fun saveLongGenerationMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LONG_GEN, enabled).apply()
    }

    fun loadLastCheckpoint(): GenerationCheckpoint? {
        val raw = prefs.getString(KEY_CHECKPOINT, null) ?: return null
        return runCatching { json.decodeFromString<GenerationCheckpoint>(raw) }.getOrNull()
    }

    fun saveLastCheckpoint(checkpoint: GenerationCheckpoint?) {
        val editor = prefs.edit()
        if (checkpoint != null) {
            runCatching { editor.putString(KEY_CHECKPOINT, json.encodeToString(checkpoint)) }
        } else {
            editor.remove(KEY_CHECKPOINT)
        }
        editor.apply()
    }

    private inline fun <reified T> decodeOrDefault(key: String, defaultValue: T): T {
        val raw = prefs.getString(key, null) ?: return defaultValue
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(defaultValue)
    }

    fun hasEnteredAsGuest(): Boolean =
        prefs.getString(KEY_SESSION_TYPE, null)?.isNotBlank() == true ||
            prefs.getBoolean(KEY_GUEST_ENTERED, false)

    fun setHasEnteredAsGuest(entered: Boolean) {
        prefs.edit()
            .putBoolean(KEY_GUEST_ENTERED, entered)
            .apply {
                if (entered) putString(KEY_SESSION_TYPE, SESSION_GUEST)
                else remove(KEY_SESSION_TYPE)
            }
            .apply()
    }

    fun setActiveSessionGoogle() {
        prefs.edit()
            .putBoolean(KEY_GUEST_ENTERED, false)
            .putString(KEY_SESSION_TYPE, SESSION_GOOGLE)
            .apply()
    }

    fun hasHandledGuestMigration(uid: String): Boolean {
        if (uid.isBlank()) return false
        return prefs.getBoolean("$KEY_MIGRATION_PREFIX$uid", false)
    }

    fun markGuestMigrationHandled(uid: String) {
        if (uid.isBlank()) return
        prefs.edit().putBoolean("$KEY_MIGRATION_PREFIX$uid", true).apply()
    }

    fun getActiveSessionType(): String =
        prefs.getString(KEY_SESSION_TYPE, null)
            ?: if (prefs.getBoolean(KEY_GUEST_ENTERED, false)) SESSION_GUEST else ""

    fun logoutSession() {
        prefs.edit()
            .putBoolean(KEY_GUEST_ENTERED, false)
            .remove(KEY_SESSION_TYPE)
            .apply()
    }

    fun isSoundEnabled(): Boolean = prefs.getBoolean(KEY_SOUND_ENABLED, true)

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    fun getSelectedPlatformName(): String? = prefs.getString(KEY_SELECTED_PLATFORM, null)

    fun setSelectedPlatformName(name: String) {
        prefs.edit().putString(KEY_SELECTED_PLATFORM, name).apply()
    }

    fun getServerConfigLabel(): String =
        prefs.getString(KEY_SERVER_LABEL, "Lufash Cloud Server (Not Configured)")
            ?: "Lufash Cloud Server (Not Configured)"

    fun isServerDisconnectedByUser(): Boolean = prefs.getBoolean(KEY_SERVER_USER_DISCONNECTED, false)

    fun setServerDisconnectedByUser(disconnected: Boolean) {
        prefs.edit().putBoolean(KEY_SERVER_USER_DISCONNECTED, disconnected).apply()
    }

    companion object {
        const val SESSION_GUEST = "GUEST"
        const val SESSION_GOOGLE = "GOOGLE"
        private const val PREFS_NAME = "lufash_local_studio"
        private const val KEY_GUEST_ID = "lufash_guest_id"
        private const val KEY_CREATIONS = "lufash_guest_creations"
        private const val KEY_JOBS = "lufash_guest_jobs"
        private const val KEY_LOCAL_MODELS = "lufash_installed_local_models"
        private const val KEY_ACTIVE_MODEL = "lufash_active_local_model_id"
        private const val KEY_PERF_PROFILE = "lufash_perf_profile"
        private const val KEY_LONG_GEN = "lufash_long_gen_mode"
        private const val KEY_CHECKPOINT = "lufash_last_checkpoint"
        private const val KEY_GUEST_ENTERED = "lufash_guest_entered"
        private const val KEY_SESSION_TYPE = "lufash_active_session_type"
        private const val KEY_MIGRATION_PREFIX = "lufash_guest_migrated_"
        private const val KEY_SOUND_ENABLED = "lufash_sound_enabled"
        private const val KEY_SELECTED_PLATFORM = "lufash_selected_platform"
        private const val KEY_SERVER_LABEL = "lufash_server_label"
        private const val KEY_SERVER_USER_DISCONNECTED = "lufash_server_user_disconnected"
    }
}

