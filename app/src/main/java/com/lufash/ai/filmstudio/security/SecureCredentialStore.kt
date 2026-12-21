package com.lufash.ai.filmstudio.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.lufash.ai.filmstudio.model.FilmStudioDownloadRecord
import com.lufash.ai.filmstudio.model.FilmStudioJob
import com.lufash.ai.filmstudio.model.FilmStudioModel
import com.lufash.ai.filmstudio.model.FilmStudioProjectItem
import com.lufash.ai.filmstudio.model.ProviderConnection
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

    fun clearConnectionAndSecret() {
        prefs.edit()
            .remove(KEY_ENC_API_KEY)
            .remove(KEY_ENC_API_IV)
            .remove(KEY_CONNECTION)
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
        const val KEY_CONNECTION = "connection_meta"
        const val KEY_MODELS = "discovered_models"
        const val KEY_JOBS = "jobs_history"
        const val KEY_PROJECTS = "project_library"
        const val KEY_DOWNLOADS = "download_history"
    }
}
