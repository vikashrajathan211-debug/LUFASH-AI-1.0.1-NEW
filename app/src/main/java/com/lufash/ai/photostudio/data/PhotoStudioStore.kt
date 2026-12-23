package com.lufash.ai.photostudio.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.lufash.ai.photostudio.model.CharacterReference
import com.lufash.ai.photostudio.model.PhotoGalleryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Local-only persistence for generated Photo Studio images and Character Reference libraries.
 * Uses app-private files, MediaStore export (zero broad storage permissions), and FileProvider sharing.
 */
class PhotoStudioStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val prefs = context.getSharedPreferences("lufash_photo_studio_prefs", Context.MODE_PRIVATE)
    private val galleryDir = File(context.filesDir, "photo_gallery").apply { mkdirs() }
    private val charactersDir = File(context.filesDir, "photo_characters").apply { mkdirs() }
    private val galleryMetaFile = File(galleryDir, "gallery_index.json")
    private val charactersMetaFile = File(charactersDir, "characters_index.json")

    fun getSelectedModelId(): String =
        prefs.getString("selected_model_id", PhotoModelCatalog.MODELS.first().id) ?: PhotoModelCatalog.MODELS.first().id

    fun setSelectedModelId(id: String) {
        prefs.edit().putString("selected_model_id", id).apply()
    }

    fun isDarkGlassTheme(): Boolean = prefs.getBoolean("dark_glass_theme", true)

    fun setDarkGlassTheme(dark: Boolean) {
        prefs.edit().putBoolean("dark_glass_theme", dark).apply()
    }

    fun getBubblesEnabled(): Boolean = prefs.getBoolean("bubbles_enabled", true)

    fun setBubblesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("bubbles_enabled", enabled).apply()
    }

    fun loadGallery(): List<PhotoGalleryItem> {
        if (!galleryMetaFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PhotoGalleryItem>>(galleryMetaFile.readText(Charsets.UTF_8))
                .filter { File(it.filePath).exists() }
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveGallery(items: List<PhotoGalleryItem>) {
        galleryMetaFile.writeText(json.encodeToString(items), Charsets.UTF_8)
    }

    suspend fun saveGeneratedBitmap(
        bitmap: Bitmap,
        title: String,
        prompt: String,
        preparedPrompt: String,
        negativePrompt: String,
        modelId: String,
        modelName: String,
        mode: String,
        steps: Int,
        guidanceScale: Float,
        strength: Float,
        seed: Long,
        durationMs: Long,
        executionProvider: String,
        enhancedLocally: Boolean,
        characterReferenceId: String?,
    ): PhotoGalleryItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val file = File(galleryDir, "lufash_${id}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val item = PhotoGalleryItem(
            id = id,
            title = title.ifBlank { prompt.take(36).ifBlank { "Lufash Creation" } },
            filePath = file.absolutePath,
            prompt = prompt,
            preparedPrompt = preparedPrompt,
            negativePrompt = negativePrompt,
            modelId = modelId,
            modelName = modelName,
            mode = mode,
            width = bitmap.width,
            height = bitmap.height,
            steps = steps,
            guidanceScale = guidanceScale,
            strength = strength,
            seed = seed,
            generationDurationMs = durationMs,
            executionProvider = executionProvider,
            enhancedLocally = enhancedLocally,
            isFavorite = false,
            createdAtMillis = System.currentTimeMillis(),
            characterReferenceId = characterReferenceId,
        )
        val updated = listOf(item) + loadGallery()
        saveGallery(updated)
        item
    }

    fun toggleFavorite(id: String): List<PhotoGalleryItem> {
        val updated = loadGallery().map { if (it.id == id) it.copy(isFavorite = !it.isFavorite) else it }
        saveGallery(updated)
        return updated
    }

    fun renameItem(id: String, newTitle: String): List<PhotoGalleryItem> {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return loadGallery()
        val updated = loadGallery().map { if (it.id == id) it.copy(title = trimmed) else it }
        saveGallery(updated)
        return updated
    }

    fun deleteItem(id: String): List<PhotoGalleryItem> {
        val current = loadGallery()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            runCatching { File(target.filePath).delete() }
        }
        val updated = current.filterNot { it.id == id }
        saveGallery(updated)
        return updated
    }

    suspend fun exportToDeviceGallery(item: PhotoGalleryItem): Uri? = withContext(Dispatchers.IO) {
        val src = File(item.filePath)
        if (!src.exists()) return@withContext null
        val displayName = "${item.title.replace(Regex("[^a-zA-Z0-9._ -]"), "_").take(40)}_${item.seed}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LufashAI")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
        runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                src.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrElse {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    fun buildShareIntent(item: PhotoGalleryItem): Intent? {
        val file = File(item.filePath)
        if (!file.exists()) return null
        val authority = "${context.packageName}.photostudio.fileprovider"
        val uri = runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull() ?: return null
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, item.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun getGalleryUri(item: PhotoGalleryItem): Uri? {
        val file = File(item.filePath)
        return if (file.exists()) Uri.fromFile(file) else null
    }

    // Character Reference Library
    fun loadCharacters(): List<CharacterReference> {
        if (!charactersMetaFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CharacterReference>>(charactersMetaFile.readText(Charsets.UTF_8))
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveCharacters(list: List<CharacterReference>) {
        charactersMetaFile.writeText(json.encodeToString(list), Charsets.UTF_8)
    }

    suspend fun addCharacter(
        name: String,
        description: String,
        imageUris: List<Uri>,
        defaultStrength: Float,
    ): CharacterReference = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val charFolder = File(charactersDir, id).apply { mkdirs() }
        val copiedPaths = mutableListOf<String>()
        imageUris.take(5).forEachIndexed { idx, uri ->
            val dest = File(charFolder, "ref_${idx}.jpg")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
                if (dest.exists() && dest.length() > 0L) copiedPaths.add(dest.absolutePath)
            }
        }
        val charRef = CharacterReference(
            id = id,
            name = name.trim().ifBlank { "Character" },
            description = description.trim(),
            imagePaths = copiedPaths,
            defaultStrength = defaultStrength.coerceIn(0.2f, 0.9f),
            createdAtMillis = System.currentTimeMillis(),
        )
        saveCharacters(listOf(charRef) + loadCharacters())
        charRef
    }

    fun deleteCharacter(id: String): List<CharacterReference> {
        val dir = File(charactersDir, id)
        if (dir.exists()) dir.deleteRecursively()
        val updated = loadCharacters().filterNot { it.id == id }
        saveCharacters(updated)
        return updated
    }
}
