package com.lufash.ai.filmstudio.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.PendingOAuthSession
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.VidoGridAccountStatus
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) credential store.
 * API keys are NEVER written to plaintext preferences or logs.
 */
class SecureCredentialStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun saveApiKey(rawKey: String): Boolean {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(KEY_ENC_API_KEY, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(KEY_ENC_API_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            true
        }.getOrDefault(false)
    }

    fun loadApiKey(): String? {
        val encodedCipher = prefs.getString(KEY_ENC_API_KEY, null) ?: return null
        val encodedIv = prefs.getString(KEY_ENC_API_IV, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedCipher, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun maskApiKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.length <= 6) return "••••••"
        return "${trimmed.take(3)}••••${trimmed.takeLast(3)}"
    }

    fun saveConnection(connection: ProviderConnection) {
        runCatching {
            prefs.edit().putString(KEY_CONNECTION, json.encodeToString(connection)).apply()
        }
    }

    fun loadConnection(): ProviderConnection? {
        val raw = prefs.getString(KEY_CONNECTION, null) ?: return null
        return runCatching { json.decodeFromString<ProviderConnection>(raw) }.getOrNull()
    }

    fun saveDiscoveredModels(models: List<FilmStudioModel>) {
        runCatching {
            prefs.edit().putString(KEY_MODELS, json.encodeToString(models)).apply()
        }
    }

    fun loadDiscoveredModels(): List<FilmStudioModel> = decodeList(KEY_MODELS)

    fun saveJobsHistory(jobs: List<FilmStudioJob>) {
        runCatching {
            prefs.edit().putString(KEY_JOBS, json.encodeToString(jobs.take(50))).apply()
        }
    }

    fun loadJobsHistory(): List<FilmStudioJob> = decodeList(KEY_JOBS)

    fun saveLiveJobs(jobs: List<LiveProcessingJob>) {
        runCatching {
            prefs.edit().putString(KEY_LIVE_JOBS, json.encodeToString(jobs.take(25))).apply()
        }
    }

    fun loadLiveJobs(): List<LiveProcessingJob> = decodeList(KEY_LIVE_JOBS)

    fun saveProjectLibrary(items: List<FilmStudioProjectItem>) {
        runCatching {
            prefs.edit().putString(KEY_PROJECTS, json.encodeToString(items.take(100))).apply()
        }
    }

    fun loadProjectLibrary(): List<FilmStudioProjectItem> = decodeList(KEY_PROJECTS)

    fun saveDownloadHistory(items: List<FilmStudioDownloadRecord>) {
        runCatching {
            prefs.edit().putString(KEY_DOWNLOADS, json.encodeToString(items.take(100))).apply()
        }
    }

    fun loadDownloadHistory(): List<FilmStudioDownloadRecord> = decodeList(KEY_DOWNLOADS)

    fun saveWebsiteConnectionRecord(record: WebsiteConnectionRecord) {
        runCatching {
            prefs.edit().putString(KEY_WEBSITE_RECORD, json.encodeToString(record)).apply()
        }
    }

    fun loadWebsiteConnectionRecord(): WebsiteConnectionRecord? {
        val raw = prefs.getString(KEY_WEBSITE_RECORD, null) ?: return null
        return runCatching { json.decodeFromString<WebsiteConnectionRecord>(raw) }.getOrNull()
    }

    fun saveReferenceImagesDraft(items: List<FilmStudioImageItem>) {
        runCatching {
            prefs.edit().putString(KEY_DRAFT_REFS, json.encodeToString(items)).apply()
        }
    }

    fun loadReferenceImagesDraft(): List<FilmStudioImageItem> = decodeList(KEY_DRAFT_REFS)

    fun saveFirstFrameDraft(item: FilmStudioImageItem?) {
        val editor = prefs.edit()
        if (item != null) {
            runCatching { editor.putString(KEY_DRAFT_FIRST_FRAME, json.encodeToString(item)) }
        } else {
            editor.remove(KEY_DRAFT_FIRST_FRAME)
        }
        editor.apply()
    }

    fun loadFirstFrameDraft(): FilmStudioImageItem? {
        val raw = prefs.getString(KEY_DRAFT_FIRST_FRAME, null) ?: return null
        return runCatching { json.decodeFromString<FilmStudioImageItem>(raw) }.getOrNull()
    }

    fun saveLastFrameDraft(item: FilmStudioImageItem?) {
        val editor = prefs.edit()
        if (item != null) {
            runCatching { editor.putString(KEY_DRAFT_LAST_FRAME, json.encodeToString(item)) }
        } else {
            editor.remove(KEY_DRAFT_LAST_FRAME)
        }
        editor.apply()
    }

    fun loadLastFrameDraft(): FilmStudioImageItem? {
        val raw = prefs.getString(KEY_DRAFT_LAST_FRAME, null) ?: return null
        return runCatching { json.decodeFromString<FilmStudioImageItem>(raw) }.getOrNull()
    }

    fun saveDraftPrompt(prompt: String) {
        prefs.edit().putString(KEY_DRAFT_PROMPT, prompt).apply()
    }

    fun loadDraftPrompt(): String = prefs.getString(KEY_DRAFT_PROMPT, "").orEmpty()

    private fun saveEncryptedString(cipherKey: String, ivKey: String, rawValue: String): Boolean {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(cipherKey, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(ivKey, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
            true
        }.getOrDefault(false)
    }

    private fun loadEncryptedString(cipherKey: String, ivKey: String): String? {
        val encodedCipher = prefs.getString(cipherKey, null) ?: return null
        val encodedIv = prefs.getString(ivKey, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val iv = Base64.decode(encodedIv, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encodedCipher, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun savePendingOAuthSession(session: PendingOAuthSession): Boolean = runCatching {
        saveEncryptedString(KEY_ENC_OAUTH_PENDING, KEY_ENC_OAUTH_PENDING_IV, json.encodeToString(session))
    }.getOrDefault(false)

    fun loadPendingOAuthSession(): PendingOAuthSession? {
        val raw = loadEncryptedString(KEY_ENC_OAUTH_PENDING, KEY_ENC_OAUTH_PENDING_IV) ?: return null
        return runCatching { json.decodeFromString<PendingOAuthSession>(raw) }.getOrNull()
    }

    fun clearPendingOAuthSession() {
        prefs.edit()
            .remove(KEY_ENC_OAUTH_PENDING)
            .remove(KEY_ENC_OAUTH_PENDING_IV)
            .apply()
    }

    fun saveOAuthSessionCredentials(
        accessToken: String,
        refreshToken: String?,
        clientId: String,
        tokenEndpoint: String,
        expiresInSeconds: Long?,
    ): Boolean {
        val savedAccess = saveApiKey(accessToken)
        if (!refreshToken.isNullOrBlank()) {
            saveEncryptedString(KEY_ENC_REFRESH_TOKEN, KEY_ENC_REFRESH_IV, refreshToken)
        }
        val expiresAt = expiresInSeconds?.takeIf { it > 0L }?.let { System.currentTimeMillis() + (it * 1000L) } ?: 0L
        prefs.edit()
            .putString(KEY_OAUTH_CLIENT_ID, clientId)
            .putString(KEY_OAUTH_TOKEN_ENDPOINT, tokenEndpoint)
            .putLong(KEY_OAUTH_EXPIRES_AT, expiresAt)
            .apply()
        return savedAccess
    }

    fun loadOAuthRefreshToken(): String? = loadEncryptedString(KEY_ENC_REFRESH_TOKEN, KEY_ENC_REFRESH_IV)
    fun loadOAuthClientId(): String? = prefs.getString(KEY_OAUTH_CLIENT_ID, null)?.takeIf { it.isNotBlank() }
    fun loadOAuthTokenEndpoint(): String? = prefs.getString(KEY_OAUTH_TOKEN_ENDPOINT, null)?.takeIf { it.isNotBlank() }
    fun loadOAuthExpiresAtMillis(): Long = prefs.getLong(KEY_OAUTH_EXPIRES_AT, 0L)

    fun saveVidoGridStatus(status: VidoGridAccountStatus) {
        runCatching {
            prefs.edit().putString(KEY_VIDOGRID_STATUS, json.encodeToString(status)).apply()
        }
    }

    fun loadVidoGridStatus(): VidoGridAccountStatus? {
        val raw = prefs.getString(KEY_VIDOGRID_STATUS, null) ?: return null
        return runCatching { json.decodeFromString<VidoGridAccountStatus>(raw) }.getOrNull()
    }

    fun clearConnectionAndSecret() {
        prefs.edit()
            .remove(KEY_ENC_API_KEY)
            .remove(KEY_ENC_API_IV)
            .remove(KEY_ENC_REFRESH_TOKEN)
            .remove(KEY_ENC_REFRESH_IV)
            .remove(KEY_ENC_OAUTH_PENDING)
            .remove(KEY_ENC_OAUTH_PENDING_IV)
            .remove(KEY_OAUTH_CLIENT_ID)
            .remove(KEY_OAUTH_TOKEN_ENDPOINT)
            .remove(KEY_OAUTH_EXPIRES_AT)
            .remove(KEY_VIDOGRID_STATUS)
            .remove(KEY_CONNECTION)
            .remove(KEY_WEBSITE_RECORD)
            .remove(KEY_MODELS)
            .apply()
    }

    private inline fun <reified T> decodeList(key: String): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "lufash_film_studio_api_key_v1"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFS_NAME = "lufash_film_studio_store"
        const val KEY_ENC_API_KEY = "enc_provider_api_key"
        const val KEY_ENC_API_IV = "enc_provider_api_iv"
        const val KEY_ENC_REFRESH_TOKEN = "enc_oauth_refresh_token"
        const val KEY_ENC_REFRESH_IV = "enc_oauth_refresh_iv"
        const val KEY_ENC_OAUTH_PENDING = "enc_oauth_pending_session"
        const val KEY_ENC_OAUTH_PENDING_IV = "enc_oauth_pending_iv"
        const val KEY_OAUTH_CLIENT_ID = "oauth_client_id"
        const val KEY_OAUTH_TOKEN_ENDPOINT = "oauth_token_endpoint"
        const val KEY_OAUTH_EXPIRES_AT = "oauth_expires_at_ms"
        const val KEY_VIDOGRID_STATUS = "vidogrid_account_status_v1"
        const val KEY_CONNECTION = "connection_meta"
        const val KEY_WEBSITE_RECORD = "website_connection_record_v2"
        const val KEY_DRAFT_REFS = "draft_reference_images_v2"
        const val KEY_DRAFT_FIRST_FRAME = "draft_first_frame_v2"
        const val KEY_DRAFT_LAST_FRAME = "draft_last_frame_v2"
        const val KEY_DRAFT_PROMPT = "draft_prompt_v2"
        const val KEY_MODELS = "discovered_models"
        const val KEY_JOBS = "jobs_history"
        const val KEY_LIVE_JOBS = "live_processing_jobs_v1"
        const val KEY_PROJECTS = "project_library"
        const val KEY_DOWNLOADS = "download_history"
    }
}
