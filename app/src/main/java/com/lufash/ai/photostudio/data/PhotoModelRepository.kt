package com.lufash.ai.photostudio.data

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import com.lufash.ai.photostudio.engine.OnnxImageEngine
import com.lufash.ai.photostudio.model.InstalledPhotoModelManifest
import com.lufash.ai.photostudio.model.PhotoModelCatalogEntry
import com.lufash.ai.photostudio.model.PhotoModelFileRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

data class DownloadProgressSnapshot(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val currentFileName: String,
    val speedBytesPerSec: Long,
    val verifying: Boolean = false,
)

/**
 * Manages real HTTPS resumable downloads from official Hugging Face model repositories,
 * SHA-256 integrity verification, local storage inspection, deletion, update checks,
 * and offline custom ONNX folder imports.
 * Never embeds weights in APK, never auto-downloads without user action, and never
 * makes any network calls during image generation.
 */
class PhotoModelRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val modelsRoot: File = File(context.filesDir, "photo_models").apply { mkdirs() }

    private val activePauseFlags = mutableMapOf<String, AtomicBoolean>()

    fun getModelDir(modelId: String): File {
        val safe = sanitizeSegment(modelId)
        return File(modelsRoot, safe)
    }

    fun getManifestFile(modelId: String): File = File(getModelDir(modelId), "lufash_manifest.json")

    fun loadInstalledManifest(modelId: String): InstalledPhotoModelManifest? {
        val file = getManifestFile(modelId)
        if (!file.exists()) return null
        return runCatching {
            val manifest = json.decodeFromString<InstalledPhotoModelManifest>(file.readText(Charsets.UTF_8))
            val dir = getModelDir(modelId)
            reconcileManifestFlags(manifest, dir)
        }.getOrNull()
    }

    fun getTotalInstalledStorageBytes(): Long = computeDirSize(modelsRoot)

    fun requestPause(modelId: String) {
        activePauseFlags[modelId]?.set(true)
    }

    fun deleteModel(modelId: String): Boolean {
        requestPause(modelId)
        val dir = getModelDir(modelId)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    suspend fun inspectRemoteRepository(entry: PhotoModelCatalogEntry): Pair<String, List<PhotoModelFileRecord>> =
        withContext(Dispatchers.IO) {
            require(!entry.isCustomImport) { "Custom local model does not have a remote repository." }
            val commitSha = fetchRemoteCommitSha(entry.repoId)
            val allFiles = mutableListOf<PhotoModelFileRecord>()
            val requiredDirs = listOf("tokenizer", "text_encoder", "unet", "vae_decoder", "vae_encoder")

            // Check root model_index.json if present
            fetchRepoDirectory(entry.repoId, "").forEach { item ->
                if (item.relativePath == "model_index.json" || item.relativePath == "scheduler/scheduler_config.json") {
                    allFiles.add(item)
                }
            }

            for (subDir in requiredDirs) {
                coroutineContext.ensureActive()
                val items = runCatching { fetchRepoDirectory(entry.repoId, subDir) }.getOrDefault(emptyList())
                items.filter { shouldDownloadFile(it.relativePath) }.forEach { allFiles.add(it) }
            }

            if (allFiles.none { it.relativePath.startsWith("unet/") && it.relativePath.endsWith(".onnx") }) {
                error("Repository ${entry.repoId} did not return a compatible ONNX UNet graph.")
            }
            if (allFiles.none { it.relativePath.startsWith("text_encoder/") && it.relativePath.endsWith(".onnx") }) {
                error("Repository ${entry.repoId} did not return a compatible ONNX text encoder.")
            }
            if (allFiles.none { it.relativePath.startsWith("vae_decoder/") && it.relativePath.endsWith(".onnx") }) {
                error("Repository ${entry.repoId} did not return a compatible ONNX VAE decoder.")
            }
            commitSha to allFiles
        }

    suspend fun checkForUpdate(entry: PhotoModelCatalogEntry): String? = withContext(Dispatchers.IO) {
        if (entry.isCustomImport) return@withContext null
        val local = loadInstalledManifest(entry.id) ?: return@withContext null
        val remoteSha = runCatching { fetchRemoteCommitSha(entry.repoId) }.getOrNull().orEmpty()
        if (remoteSha.isNotBlank() && local.commitSha.isNotBlank() && remoteSha != local.commitSha) {
            remoteSha
        } else {
            null
        }
    }

    suspend fun downloadAndVerifyModel(
        entry: PhotoModelCatalogEntry,
        onProgress: (DownloadProgressSnapshot) -> Unit,
    ): InstalledPhotoModelManifest = withContext(Dispatchers.IO) {
        val pauseFlag = AtomicBoolean(false)
        activePauseFlags[entry.id] = pauseFlag

        val modelDir = getModelDir(entry.id).apply { mkdirs() }
        val (commitSha, files) = inspectRemoteRepository(entry)

        val totalBytes = files.sumOf { it.sizeBytes }
        val freeBytes = runCatching { StatFs(modelsRoot.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val alreadyOnDisk = files.sumOf { rec ->
            val finalFile = safeChildFile(modelDir, rec.relativePath)
            val partFile = safeChildFile(modelDir, "${rec.relativePath}.part")
            when {
                finalFile.exists() && (rec.sizeBytes == 0L || finalFile.length() == rec.sizeBytes) -> finalFile.length()
                partFile.exists() -> partFile.length()
                else -> 0L
            }
        }
        val remainingNeeded = (totalBytes - alreadyOnDisk).coerceAtLeast(0L)
        if (freeBytes < remainingNeeded + 150L * 1024L * 1024L) {
            error("Not enough free storage. Need ~${formatMb(remainingNeeded)} plus headroom.")
        }

        // Persist in-progress manifest so pause/resume works across app restarts
        val updatedRecords = files.toMutableList()
        saveManifest(
            buildManifest(entry, commitSha, updatedRecords, modelDir, customLocal = false)
        )

        var cumulativeDone = 0L
        var windowStartMs = System.currentTimeMillis()
        var windowBytes = 0L
        var speedBps = 0L

        try {
            for (i in updatedRecords.indices) {
                if (pauseFlag.get()) {
                    throw CancellationException("PAUSED_BY_USER")
                }
                coroutineContext.ensureActive()

                val rec = updatedRecords[i]
                val targetFile = safeChildFile(modelDir, rec.relativePath)
                targetFile.parentFile?.mkdirs()

                if (targetFile.exists() && (rec.sizeBytes == 0L || targetFile.length() == rec.sizeBytes)) {
                    cumulativeDone += targetFile.length()
                    onProgress(
                        DownloadProgressSnapshot(cumulativeDone, totalBytes, rec.relativePath, speedBps)
                    )
                    updatedRecords[i] = rec.copy(downloadedBytes = targetFile.length(), verified = verifyFile(targetFile, rec))
                    continue
                }

                val partFile = safeChildFile(modelDir, "${rec.relativePath}.part")
                val existingPartBytes = if (partFile.exists()) partFile.length() else 0L
                val conn = openHttpsGet(rec.downloadUrl, rangeStart = existingPartBytes)

                try {
                    val code = conn.responseCode
                    val resuming = code == HttpURLConnection.HTTP_PARTIAL && existingPartBytes > 0L
                    if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                        error("HTTP $code downloading ${rec.relativePath}")
                    }
                    val startOffset = if (resuming) existingPartBytes else 0L
                    cumulativeDone += startOffset

                    val raf = RandomAccessFile(partFile, "rw")
                    raf.use { out ->
                        if (resuming) {
                            out.seek(startOffset)
                        } else {
                            out.setLength(0L)
                        }
                        val buffer = ByteArray(64 * 1024)
                        conn.inputStream.use { input ->
                            while (true) {
                                if (pauseFlag.get()) {
                                    throw CancellationException("PAUSED_BY_USER")
                                }
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                                cumulativeDone += read
                                windowBytes += read

                                val now = System.currentTimeMillis()
                                val dt = now - windowStartMs
                                if (dt >= 400L) {
                                    speedBps = (windowBytes * 1000L) / dt
                                    windowStartMs = now
                                    windowBytes = 0L
                                    onProgress(
                                        DownloadProgressSnapshot(
                                            downloadedBytes = cumulativeDone,
                                            totalBytes = totalBytes,
                                            currentFileName = rec.relativePath,
                                            speedBytesPerSec = speedBps,
                                        )
                                    )
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                // Verify integrity before atomic promotion from .part -> final path
                onProgress(
                    DownloadProgressSnapshot(cumulativeDone, totalBytes, "Verifying ${rec.relativePath}", speedBps, verifying = true)
                )
                val ok = verifyFile(partFile, rec)
                if (!ok) {
                    partFile.delete()
                    error("SHA-256 checksum mismatch on ${rec.relativePath}. Deleted corrupted download.")
                }
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                updatedRecords[i] = rec.copy(downloadedBytes = targetFile.length(), verified = true)
            }

            val finalManifest = buildManifest(entry, commitSha, updatedRecords, modelDir, customLocal = false)
            if (!finalManifest.isRunnableForTextToImage) {
                error("Downloaded package is missing one or more required diffusion components.")
            }
            saveManifest(finalManifest)
            finalManifest
        } finally {
            activePauseFlags.remove(entry.id)
        }
    }

    suspend fun verifyInstalledModel(modelId: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val manifest = loadInstalledManifest(modelId) ?: return@withContext false to "Model is not installed."
        val dir = getModelDir(modelId)
        if (!manifest.isRunnableForTextToImage) {
            return@withContext false to "Missing required ONNX components (tokenizer, text_encoder, unet, or vae_decoder)."
        }
        for (fileRec in manifest.files) {
            coroutineContext.ensureActive()
            val file = safeChildFile(dir, fileRec.relativePath)
            if (!file.exists()) return@withContext false to "Missing file: ${fileRec.relativePath}"
            if (fileRec.sizeBytes > 0L && file.length() != fileRec.sizeBytes) {
                return@withContext false to "Size mismatch on ${fileRec.relativePath}"
            }
            if (fileRec.expectedSha256.isNotBlank()) {
                val actual = computeSha256(file)
                if (!actual.equals(fileRec.expectedSha256, ignoreCase = true)) {
                    return@withContext false to "SHA-256 mismatch on ${fileRec.relativePath}"
                }
            }
        }
        true to "All ${manifest.files.size} component files verified intact."
    }

    /**
     * Imports a user-selected local ONNX diffusion folder via Storage Access Framework (no broad storage permission).
     */
    suspend fun importLocalFolder(treeUri: Uri): InstalledPhotoModelManifest = withContext(Dispatchers.IO) {
        val targetDir = getModelDir("custom_local_onnx").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val copiedRecords = mutableListOf<PhotoModelFileRecord>()
        copyDocumentTreeRecursive(treeUri, docId, "", targetDir, copiedRecords)

        val entry = PhotoModelCatalog.findById("custom_local_onnx")!!
        val manifest = buildManifest(entry, "local", copiedRecords, targetDir, customLocal = true)
        if (!manifest.isRunnableForTextToImage) {
            targetDir.deleteRecursively()
            error("Selected folder must contain tokenizer/, text_encoder/, unet/, and vae_decoder/ ONNX files.")
        }
        saveManifest(manifest)
        manifest
    }

    private fun copyDocumentTreeRecursive(
        treeUri: Uri,
        parentDocId: String,
        relPrefix: String,
        destRoot: File,
        records: MutableList<PhotoModelFileRecord>,
    ) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val childId = cursor.getString(0)
                val name = sanitizeSegment(cursor.getString(1) ?: continue)
                val mime = cursor.getString(2).orEmpty()
                val relPath = if (relPrefix.isEmpty()) name else "$relPrefix/$name"
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    if (relPath in setOf("tokenizer", "text_encoder", "unet", "vae_decoder", "vae_encoder", "scheduler")) {
                        copyDocumentTreeRecursive(treeUri, childId, relPath, destRoot, records)
                    }
                } else if (shouldDownloadFile(relPath)) {
                    val destFile = safeChildFile(destRoot, relPath)
                    destFile.parentFile?.mkdirs()
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    context.contentResolver.openInputStream(docUri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                    records.add(
                        PhotoModelFileRecord(
                            relativePath = relPath,
                            sizeBytes = destFile.length(),
                            downloadedBytes = destFile.length(),
                            verified = true,
                        )
                    )
                }
            }
        }
    }

    private fun fetchRemoteCommitSha(repoId: String): String {
        val url = "https://huggingface.co/api/models/$repoId"
        val conn = openHttpsGet(url)
        return try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) error("Unable to reach model repository ($code).")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = Json.parseToJsonElement(text).jsonObject
            obj["sha"]?.jsonPrimitive?.content.orEmpty()
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchRepoDirectory(repoId: String, subPath: String): List<PhotoModelFileRecord> {
        val encodedSub = if (subPath.isEmpty()) "" else "/$subPath"
        val apiUrl = "https://huggingface.co/api/models/$repoId/tree/main$encodedSub"
        val conn = openHttpsGet(apiUrl)
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr: JsonArray = Json.parseToJsonElement(body).jsonArray
            arr.mapNotNull { el ->
                val obj: JsonObject = el.jsonObject
                if (obj["type"]?.jsonPrimitive?.content != "file") return@mapNotNull null
                val path = obj["path"]?.jsonPrimitive?.content ?: return@mapNotNull null
                if (!isSafeRelativePath(path)) return@mapNotNull null
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                val lfsObj = obj["lfs"] as? JsonObject
                val sha256 = lfsObj?.get("oid")?.jsonPrimitive?.content.orEmpty()
                val lfsSize = lfsObj?.get("size")?.jsonPrimitive?.longOrNull ?: size
                val encodedPath = path.split("/").joinToString("/") {
                    URLEncoder.encode(it, "UTF-8").replace("+", "%20")
                }
                PhotoModelFileRecord(
                    relativePath = path,
                    sizeBytes = lfsSize,
                    expectedSha256 = sha256,
                    downloadUrl = "https://huggingface.co/$repoId/resolve/main/$encodedPath",
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun shouldDownloadFile(relativePath: String): Boolean {
        val lower = relativePath.lowercase()
        if (lower.endsWith(".md") || lower.endsWith(".safetensors") || lower.endsWith(".bin") || lower.endsWith(".pt")) {
            return false
        }
        return lower.endsWith(".onnx") ||
            lower.endsWith(".onnx_data") ||
            lower.endsWith(".onnx.data") ||
            lower.endsWith(".data") ||
            lower.endsWith("vocab.json") ||
            lower.endsWith("merges.txt") ||
            lower.endsWith("tokenizer_config.json") ||
            lower.endsWith("special_tokens_map.json") ||
            lower.endsWith("config.json")
    }

    private fun verifyFile(file: File, rec: PhotoModelFileRecord): Boolean {
        if (!file.exists()) return false
        if (rec.sizeBytes > 0L && file.length() != rec.sizeBytes) return false
        if (rec.expectedSha256.isNotBlank()) {
            val actual = computeSha256(file)
            return actual.equals(rec.expectedSha256, ignoreCase = true)
        }
        return file.length() > 0L
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun buildManifest(
        entry: PhotoModelCatalogEntry,
        commitSha: String,
        files: List<PhotoModelFileRecord>,
        modelDir: File,
        customLocal: Boolean,
    ): InstalledPhotoModelManifest {
        val manifest = InstalledPhotoModelManifest(
            modelId = entry.id,
            repoId = entry.repoId,
            commitSha = commitSha,
            installedAtMillis = System.currentTimeMillis(),
            totalSizeBytes = files.sumOf { it.sizeBytes },
            files = files,
            customLocalFolder = customLocal,
        )
        return reconcileManifestFlags(manifest, modelDir)
    }

    private fun reconcileManifestFlags(
        manifest: InstalledPhotoModelManifest,
        modelDir: File,
    ): InstalledPhotoModelManifest {
        val hasTok = File(modelDir, "tokenizer/vocab.json").exists() &&
            File(modelDir, "tokenizer/merges.txt").exists()
        val hasTe = OnnxImageEngine.findOnnxFile(File(modelDir, "text_encoder")) != null
        val hasUnet = OnnxImageEngine.findOnnxFile(File(modelDir, "unet")) != null
        val hasVaeDec = OnnxImageEngine.findOnnxFile(File(modelDir, "vae_decoder")) != null
        val hasVaeEnc = OnnxImageEngine.findOnnxFile(File(modelDir, "vae_encoder")) != null
        return manifest.copy(
            hasTokenizer = hasTok,
            hasTextEncoder = hasTe,
            hasUnet = hasUnet,
            hasVaeDecoder = hasVaeDec,
            hasVaeEncoder = hasVaeEnc,
        )
    }

    private fun saveManifest(manifest: InstalledPhotoModelManifest) {
        val target = getManifestFile(manifest.modelId)
        target.parentFile?.mkdirs()
        target.writeText(json.encodeToString(manifest), Charsets.UTF_8)
    }

    private fun openHttpsGet(urlString: String, rangeStart: Long = 0L): HttpURLConnection {
        val parsed = URL(urlString)
        require(parsed.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS model downloads are permitted."
        }
        val conn = parsed.openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 20_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "LufashAI-Android-PhotoStudio/1.0")
        if (rangeStart > 0L) {
            conn.setRequestProperty("Range", "bytes=$rangeStart-")
        }
        return conn
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains("\\")) return false
        val segments = path.split("/")
        return segments.none { it.isBlank() || it == "." || it == ".." }
    }

    private fun safeChildFile(baseDir: File, relativePath: String): File {
        require(isSafeRelativePath(relativePath)) { "Rejected unsafe model path: $relativePath" }
        val baseCanonical = baseDir.canonicalFile
        val resolved = File(baseCanonical, relativePath).canonicalFile
        require(resolved.path.startsWith(baseCanonical.path + File.separator)) {
            "Model path escaped storage directory."
        }
        return resolved
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "model" }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
                else -> "$bytes B"
            }
        }

        private fun formatMb(bytes: Long): String = "%.0f MB".format(bytes / (1024.0 * 1024.0))
    }
}
