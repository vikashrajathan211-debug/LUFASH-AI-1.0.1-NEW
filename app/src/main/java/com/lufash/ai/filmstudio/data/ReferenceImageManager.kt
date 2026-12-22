package com.lufash.ai.filmstudio.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.lufash.ai.filmstudio.model.FilmStudioImageItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

sealed interface ImageImportResult {
    data class Success(val item: FilmStudioImageItem) : ImageImportResult
    data class Error(val reason: String) : ImageImportResult
}

/**
 * Reliable Android gallery/file URI manager.
 * Reads real `content://` URIs via ContentResolver, validates MIME format, file size,
 * and pixel dimensions, and persists copies in app-private storage so previews & uploads
 * survive app restarts without expired picker grants.
 */
object ReferenceImageManager {

    private const val DIR_NAME = "lufash_refs"
    private const val DEFAULT_MAX_FILE_MB = 25
    private val DEFAULT_ALLOWED_FORMATS = setOf("jpeg", "jpg", "png", "webp")

    suspend fun importImageUri(
        context: Context,
        uri: Uri,
        allowedFormats: List<String> = emptyList(),
        maxFileSizeMb: Int? = null,
        onProgress: (Float) -> Unit = {},
    ): ImageImportResult = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val dir = File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

        val rawMime = resolver.getType(uri)?.lowercase(Locale.US).orEmpty()
        val displayName = queryDisplayName(context, uri)
        val ext = inferExtension(rawMime, displayName)

        val acceptedSet = if (allowedFormats.isNotEmpty()) {
            allowedFormats.map { it.lowercase(Locale.US).removePrefix(".") }.toSet()
        } else {
            DEFAULT_ALLOWED_FORMATS
        }
        val normalizedExt = if (ext == "jpg") "jpeg" else ext
        val matchesFormat = ext in acceptedSet || normalizedExt in acceptedSet ||
            (rawMime.startsWith("image/") && allowedFormats.isEmpty())
        if (!matchesFormat) {
            return@withContext ImageImportResult.Error(
                "Unsupported format ($ext). Accepted: ${acceptedSet.joinToString(", ") { it.uppercase(Locale.US) }}."
            )
        }

        val maxMb = (maxFileSizeMb ?: DEFAULT_MAX_FILE_MB).coerceAtLeast(1)
        val maxBytes = maxMb.toLong() * 1024L * 1024L
        val declaredSize = queryFileSize(context, uri)
        if (declaredSize != null && declaredSize > maxBytes) {
            return@withContext ImageImportResult.Error(
                "Image \"$displayName\" exceeds the ${maxMb} MB limit (${formatSize(declaredSize)})."
            )
        }

        val fileId = "ref_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val safeExt = when (ext) {
            "png" -> "png"
            "webp" -> "webp"
            else -> "jpg"
        }
        val destFile = File(dir, "$fileId.$safeExt")

        val copyResult = runCatching {
            val input = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot read selected image from gallery.")
            var totalBytes = 0L
            input.use { stream ->
                FileOutputStream(destFile).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxBytes) {
                            throw IllegalArgumentException("Image exceeds ${maxMb} MB size limit.")
                        }
                        out.write(buffer, 0, read)
                        if (declaredSize != null && declaredSize > 0) {
                            onProgress((totalBytes.toFloat() / declaredSize.toFloat()).coerceIn(0f, 0.95f))
                        }
                    }
                    out.flush()
                }
            }
            if (totalBytes == 0L) throw IllegalStateException("Selected image file is empty.")
            totalBytes
        }

        val totalBytes = copyResult.getOrElse { err ->
            destFile.delete()
            return@withContext ImageImportResult.Error(err.message ?: "Failed to import gallery image.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(destFile.absolutePath, bounds) }
        val widthPx = bounds.outWidth.coerceAtLeast(0)
        val heightPx = bounds.outHeight.coerceAtLeast(0)
        if (widthPx == 0 || heightPx == 0) {
            destFile.delete()
            return@withContext ImageImportResult.Error("Could not decode \"$displayName\" as a valid image.")
        }

        onProgress(1f)
        val persistedUri = Uri.fromFile(destFile).toString()
        val formatLabel = safeExt.uppercase(Locale.US)
        val item = FilmStudioImageItem(
            id = fileId,
            uriString = persistedUri,
            displayName = displayName,
            mimeType = rawMime.ifBlank { "image/$normalizedExt" },
            sizeBytes = totalBytes,
            widthPx = widthPx,
            heightPx = heightPx,
            formatLabel = formatLabel,
        )
        ImageImportResult.Success(item)
    }

    fun deletePersistedCopy(item: FilmStudioImageItem?) {
        val raw = item?.uriString ?: return
        runCatching {
            val uri = Uri.parse(raw)
            if (uri.scheme == "file") {
                val path = uri.path ?: return@runCatching
                val file = File(path)
                if (file.name.startsWith("ref_") && file.exists()) {
                    file.delete()
                }
            }
        }
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "image.jpg"
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0 } else null
            }
        }.getOrNull()
    }

    private fun inferExtension(mime: String, name: String): String = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        else -> name.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "jpg" }
    }
}
