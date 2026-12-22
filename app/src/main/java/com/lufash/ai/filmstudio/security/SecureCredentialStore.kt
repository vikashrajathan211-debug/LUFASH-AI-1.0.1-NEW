package com.lufash.ai.filmstudio.security

import android.content.Context
import android.content.SharedPreferences
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.LiveProcessingJob
import com.lufash.ai.filmstudio.model.ProviderConnection
import com.lufash.ai.filmstudio.model.WebsiteConnectionRecord
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Local store for Website Scanner profiles, recreated native Studio modules,
 * project history, downloads, and reference image drafts.
 * Old direct API key and VidoGrid OAuth token storage has been removed.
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

    /**
     * Purges any legacy stored API keys or OAuth tokens left over from earlier versions
     * without affecting saved project history, downloads, or drafts.
     */
    fun purgeLegacyApiCredentials() {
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
            .apply()
    }

    fun clearWebsiteConnection() {
        prefs.edit()
            .remove(KEY_CONNECTION)
            .remove(KEY_WEBSITE_RECORD)
            .remove(KEY_MODELS)
            .apply()
        purgeLegacyApiCredentials()
    }

    private inline fun <reified T> decodeList(key: String): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS_NAME = "lufash_film_studio_store"
        // Legacy keys retained solely for purging old credentials on upgrade/disconnect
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
