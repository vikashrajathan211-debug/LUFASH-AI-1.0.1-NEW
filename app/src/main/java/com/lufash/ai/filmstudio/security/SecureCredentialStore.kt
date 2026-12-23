package com.lufash.ai.filmstudio.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.lufash.ai.filmstudio.model.AuthorizedSessionStatus
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.ManagedWebsiteEntry
import com.lufash.ai.filmstudio.model.ModelTimingRecord
import com.lufash.ai.filmstudio.model.PendingMcpOAuthSession
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local store for Website Scanner profiles, recreated native Studio modules,
 * project history, downloads, drafts, and encrypted OAuth 2.1 + PKCE MCP sessions.
 * Legacy raw API keys are automatically purged on upgrade/disconnect.
 */
class SecureCredentialStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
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

    fun saveModelTimingHistory(records: Map<String, ModelTimingRecord>) {
        runCatching {
            prefs.edit().putString(KEY_MODEL_TIMINGS, json.encodeToString(records)).apply()
        }
    }

    fun loadModelTimingHistory(): Map<String, ModelTimingRecord> {
        val raw = prefs.getString(KEY_MODEL_TIMINGS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, ModelTimingRecord>>(raw) }.getOrDefault(emptyMap())
    }

    fun saveWebsiteConnectionRecord(record: WebsiteConnectionRecord) {
        runCatching {
            prefs.edit().putString(KEY_WEBSITE_RECORD, json.encodeToString(record)).apply()
        }
    }

    fun loadWebsiteConnectionRecord(): WebsiteConnectionRecord? {
        val raw = prefs.getString(KEY_WEBSITE_RECORD, null) ?: return null
        return runCatching { json.decodeFromString<WebsiteConnectionRecord>(raw) }.getOrNull()
    }

    fun saveManagedWebsites(entries: List<ManagedWebsiteEntry>) {
        runCatching {
            prefs.edit().putString(KEY_MANAGED_WEBSITES, json.encodeToString(entries.take(50))).apply()
        }
    }

    fun loadManagedWebsites(): List<ManagedWebsiteEntry> = decodeList(KEY_MANAGED_WEBSITES)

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

    // ---- Encrypted OAuth 2.1 + PKCE MCP Session Storage (Android Keystore AES-256-GCM) ----

    fun savePendingOAuthSession(session: PendingMcpOAuthSession): Boolean = runCatching {
        val raw = json.encodeToString(session)
        val (ct, iv) = encryptWithKeystore(raw)
        prefs.edit()
            .putString(KEY_ENC_OAUTH_PENDING, ct)
            .putString(KEY_ENC_OAUTH_PENDING_IV, iv)
            .apply()
        true
    }.getOrDefault(false)

    fun loadPendingOAuthSession(): PendingMcpOAuthSession? {
        val ct = prefs.getString(KEY_ENC_OAUTH_PENDING, null) ?: return null
        val iv = prefs.getString(KEY_ENC_OAUTH_PENDING_IV, null) ?: return null
        return runCatching {
            val raw = decryptWithKeystore(ct, iv)
            json.decodeFromString<PendingMcpOAuthSession>(raw)
        }.getOrNull()
    }

    fun clearPendingOAuthSession() {
        prefs.edit()
            .remove(KEY_ENC_OAUTH_PENDING)
            .remove(KEY_ENC_OAUTH_PENDING_IV)
            .apply()
    }

    fun saveAuthorizedSessionCredentials(
        accessToken: String,
        refreshToken: String?,
        clientId: String,
        tokenEndpoint: String,
        resourceUrl: String,
        expiresInSeconds: Long,
    ): Boolean = runCatching {
        val (aCt, aIv) = encryptWithKeystore(accessToken)
        val editor = prefs.edit()
            .putString(KEY_ENC_MCP_ACCESS, aCt)
            .putString(KEY_ENC_MCP_ACCESS_IV, aIv)
            .putString(KEY_MCP_CLIENT_ID, clientId)
            .putString(KEY_MCP_TOKEN_ENDPOINT, tokenEndpoint)
            .putString(KEY_MCP_RESOURCE_URL, resourceUrl)
            .putLong(KEY_MCP_EXPIRES_AT, System.currentTimeMillis() + (expiresInSeconds * 1000L))
        if (!refreshToken.isNullOrBlank()) {
            val (rCt, rIv) = encryptWithKeystore(refreshToken)
            editor.putString(KEY_ENC_MCP_REFRESH, rCt)
            editor.putString(KEY_ENC_MCP_REFRESH_IV, rIv)
        }
        editor.apply()
        true
    }.getOrDefault(false)

    fun loadMcpAccessToken(): String? {
        val ct = prefs.getString(KEY_ENC_MCP_ACCESS, null) ?: return null
        val iv = prefs.getString(KEY_ENC_MCP_ACCESS_IV, null) ?: return null
        return runCatching { decryptWithKeystore(ct, iv) }.getOrNull()
    }

    fun loadMcpRefreshToken(): String? {
        val ct = prefs.getString(KEY_ENC_MCP_REFRESH, null) ?: return null
        val iv = prefs.getString(KEY_ENC_MCP_REFRESH_IV, null) ?: return null
        return runCatching { decryptWithKeystore(ct, iv) }.getOrNull()
    }

    fun loadMcpClientId(): String? = prefs.getString(KEY_MCP_CLIENT_ID, null)
    fun loadMcpTokenEndpoint(): String? = prefs.getString(KEY_MCP_TOKEN_ENDPOINT, null)
    fun loadMcpResourceUrl(): String? = prefs.getString(KEY_MCP_RESOURCE_URL, null)
    fun loadMcpExpiresAtMillis(): Long = prefs.getLong(KEY_MCP_EXPIRES_AT, 0L)

    fun saveAuthorizedSessionStatus(status: AuthorizedSessionStatus) {
        runCatching {
            prefs.edit().putString(KEY_MCP_SESSION_STATUS, json.encodeToString(status)).apply()
        }
    }

    fun loadAuthorizedSessionStatus(): AuthorizedSessionStatus? {
        val raw = prefs.getString(KEY_MCP_SESSION_STATUS, null) ?: return null
        return runCatching { json.decodeFromString<AuthorizedSessionStatus>(raw) }.getOrNull()
    }

    fun clearAuthorizedSession() {
        prefs.edit()
            .remove(KEY_ENC_MCP_ACCESS)
            .remove(KEY_ENC_MCP_ACCESS_IV)
            .remove(KEY_ENC_MCP_REFRESH)
            .remove(KEY_ENC_MCP_REFRESH_IV)
            .remove(KEY_MCP_CLIENT_ID)
            .remove(KEY_MCP_TOKEN_ENDPOINT)
            .remove(KEY_MCP_RESOURCE_URL)
            .remove(KEY_MCP_EXPIRES_AT)
            .remove(KEY_MCP_SESSION_STATUS)
            .apply()
        clearPendingOAuthSession()
    }

    /**
     * Purges any legacy raw API keys left over from earlier versions
     * without affecting saved project history, downloads, drafts, or active OAuth MCP sessions.
     */
    fun purgeLegacyApiCredentials() {
        prefs.edit()
            .remove(KEY_ENC_API_KEY)
            .remove(KEY_ENC_API_IV)
            .remove(KEY_ENC_REFRESH_TOKEN)
            .remove(KEY_ENC_REFRESH_IV)
            .remove(KEY_OAUTH_CLIENT_ID)
            .remove(KEY_OAUTH_TOKEN_ENDPOINT)
            .remove(KEY_OAUTH_EXPIRES_AT)
            .remove(KEY_VIDOGRID_STATUS)
            .remove(KEY_ENC_OFFICIAL_DEV_KEY)
            .remove(KEY_ENC_OFFICIAL_DEV_KEY_IV)
            .apply()
    }

    fun clearWebsiteConnection() {
        prefs.edit()
            .remove(KEY_CONNECTION)
            .remove(KEY_WEBSITE_RECORD)
            .remove(KEY_MODELS)
            .apply()
        clearAuthorizedSession()
        purgeLegacyApiCredentials()
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptWithKeystore(plainText: String): Pair<String, String> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(ct, Base64.NO_WRAP) to Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun decryptWithKeystore(cipherTextB64: String, ivB64: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val spec = GCMParameterSpec(128, Base64.decode(ivB64, Base64.NO_WRAP))
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), spec)
        return String(cipher.doFinal(Base64.decode(cipherTextB64, Base64.NO_WRAP)), Charsets.UTF_8)
    }

    private inline fun <reified T> decodeList(key: String): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS_NAME = "lufash_film_studio_store"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "lufash_mcp_oauth_aes256"

        // Legacy raw API key entries retained solely for purging on upgrade/disconnect
        const val KEY_ENC_API_KEY = "enc_provider_api_key"
        const val KEY_ENC_API_IV = "enc_provider_api_iv"
        const val KEY_ENC_REFRESH_TOKEN = "enc_oauth_refresh_token"
        const val KEY_ENC_REFRESH_IV = "enc_oauth_refresh_iv"
        const val KEY_OAUTH_CLIENT_ID = "oauth_client_id"
        const val KEY_OAUTH_TOKEN_ENDPOINT = "oauth_token_endpoint"
        const val KEY_OAUTH_EXPIRES_AT = "oauth_expires_at_ms"
        const val KEY_VIDOGRID_STATUS = "vidogrid_account_status_v1"

        // Active generic OAuth 2.1 + PKCE MCP session keys (encrypted via Android Keystore)
        const val KEY_ENC_OAUTH_PENDING = "enc_oauth_pending_session"
        const val KEY_ENC_OAUTH_PENDING_IV = "enc_oauth_pending_iv"
        const val KEY_ENC_MCP_ACCESS = "enc_mcp_oauth_access"
        const val KEY_ENC_MCP_ACCESS_IV = "enc_mcp_oauth_access_iv"
        const val KEY_ENC_MCP_REFRESH = "enc_mcp_oauth_refresh"
        const val KEY_ENC_MCP_REFRESH_IV = "enc_mcp_oauth_refresh_iv"
        const val KEY_MCP_CLIENT_ID = "mcp_oauth_client_id"
        const val KEY_MCP_TOKEN_ENDPOINT = "mcp_oauth_token_endpoint"
        const val KEY_MCP_RESOURCE_URL = "mcp_oauth_resource_url"
        const val KEY_MCP_EXPIRES_AT = "mcp_oauth_expires_at_ms"
        const val KEY_MCP_SESSION_STATUS = "mcp_authorized_session_status_v1"

        const val KEY_CONNECTION = "connection_meta"
        const val KEY_WEBSITE_RECORD = "website_connection_record_v2"
        const val KEY_MANAGED_WEBSITES = "managed_websites_v1"
        const val KEY_DRAFT_REFS = "draft_reference_images_v2"
        const val KEY_DRAFT_FIRST_FRAME = "draft_first_frame_v2"
        const val KEY_DRAFT_LAST_FRAME = "draft_last_frame_v2"
        const val KEY_DRAFT_PROMPT = "draft_prompt_v2"
        const val KEY_MODELS = "discovered_models"
        const val KEY_JOBS = "jobs_history"
        const val KEY_LIVE_JOBS = "live_processing_jobs_v1"
        const val KEY_PROJECTS = "project_library"
        const val KEY_DOWNLOADS = "download_history"
        const val KEY_MODEL_TIMINGS = "model_timing_history_v1"
        const val KEY_ENC_OFFICIAL_DEV_KEY = "enc_official_dev_api_key_v1"
        const val KEY_ENC_OFFICIAL_DEV_KEY_IV = "enc_official_dev_api_key_iv_v1"
    }
}
