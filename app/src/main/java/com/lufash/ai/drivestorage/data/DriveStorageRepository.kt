package com.lufash.ai.drivestorage.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.lufash.ai.drivestorage.model.DirectAccessReport
import com.lufash.ai.drivestorage.model.DriveConnectionStatus
import com.lufash.ai.drivestorage.model.DriveFileEntry
import com.lufash.ai.drivestorage.model.DriveModelPackage
import com.lufash.ai.drivestorage.model.DrivePackageCompatibility
import com.lufash.ai.drivestorage.model.DrivePackageSourceType
import com.lufash.ai.drivestorage.model.DrivePersistedConfig
import com.lufash.ai.drivestorage.model.LocalExportableModel
import com.lufash.ai.photostudio.data.PhotoModelCatalog
import com.lufash.ai.photostudio.data.PhotoModelRepository
import com.lufash.ai.photostudio.model.InstalledPhotoModelManifest
import com.lufash.ai.photostudio.model.PhotoModelFileRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

data class DriveAccessProbeResult(
    val status: DriveConnectionStatus,
    val detail: String,
    val isFromDriveAuthority: Boolean,
)

data class DriveCacheResult(
    val manifest: InstalledPhotoModelManifest,
    val sha256Summary: String,
    val totalCachedBytes: Long,
)

/**
 * Pure native Android Storage Access Framework (SAF) repository for optional Google Drive
 * model storage. Zero Google Drive REST API, zero API keys, zero custom OAuth, zero full-Drive
 * account scanning. Originals stored in Google Drive are never modified or deleted.
 */
class DriveStorageRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val photoModelRepo = PhotoModelRepository(context)
    private val modelsRoot: File = File(context.filesDir, "photo_models").apply { mkdirs() }
    private val cacheDir: File = File(modelsRoot, DRIVE_CACHE_MODEL_ID)

    fun loadConfig(): DrivePersistedConfig {
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return DrivePersistedConfig()
        return runCatching { json.decodeFromString<DrivePersistedConfig>(raw) }
            .getOrDefault(DrivePersistedConfig())
    }

    fun saveConfig(config: DrivePersistedConfig) {
        prefs.edit().putString(KEY_CONFIG_JSON, json.encodeToString(config)).apply()
    }

    fun getCacheDirPath(): String = cacheDir.absolutePath

    fun getCacheSizeBytes(): Long = computeDirSize(cacheDir)

    fun getOtherLocalModelsBytes(): Long {
        if (!modelsRoot.exists()) return 0L
        return modelsRoot.listFiles()
            ?.filter { it.name != DRIVE_CACHE_MODEL_ID }
            ?.sumOf { computeDirSize(it) }
            ?: 0L
    }

    fun getPhoneFreeBytes(): Long = runCatching {
        StatFs(modelsRoot.absolutePath).availableBytes
    }.getOrDefault(0L)

    fun isCachedModelRunnable(): Boolean =
        photoModelRepo.loadInstalledManifest(DRIVE_CACHE_MODEL_ID)?.isRunnableForTextToImage == true

    fun getCachedModelManifest(): InstalledPhotoModelManifest? =
        photoModelRepo.loadInstalledManifest(DRIVE_CACHE_MODEL_ID)

    fun getSavedShaSummary(): String = prefs.getString(KEY_LAST_SHA_SUMMARY, "").orEmpty()

    fun getSavedCachedModelName(): String = prefs.getString(KEY_CACHED_MODEL_NAME, "").orEmpty()

    fun listExportableLocalModels(): List<LocalExportableModel> {
        return PhotoModelCatalog.MODELS
            .filter { it.id != DRIVE_CACHE_MODEL_ID }
            .mapNotNull { entry ->
                val manifest = photoModelRepo.loadInstalledManifest(entry.id) ?: return@mapNotNull null
                if (!manifest.isRunnableForTextToImage) return@mapNotNull null
                val size = computeDirSize(photoModelRepo.getModelDir(entry.id))
                LocalExportableModel(
                    modelId = entry.id,
                    displayName = entry.name,
                    sizeBytes = size,
                )
            }
    }

    fun isGoogleDriveInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(GOOGLE_DRIVE_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun countDocumentsProviders(): Int {
        val intent = Intent(DocumentsContract.PROVIDER_INTERFACE)
        return runCatching {
            context.packageManager.queryIntentContentProviders(intent, PackageManager.MATCH_ALL).size
        }.getOrDefault(0)
    }

    fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Reflects the actual capabilities of com.lufash.ai.photostudio.engine.OnnxImageEngine:
     * OrtEnvironment.createSession(onnxFile.absolutePath, opts) strictly requires local seekable
     * POSIX file paths for mmap and companion .onnx_data external weight shards.
     */
    fun assessRuntimeDirectCloudAccess(): DirectAccessReport {
        return DirectAccessReport(
            supportsContentUri = false,
            supportsSeekableFile = true,
            supportsRandomAccess = true,
            supportsPartialRead = false,
            supportsFileDescriptor = false,
            verdictTitle = "Local Cache Required (Direct Drive Streaming Unsupported)",
            explanation = "OnnxImageEngine opens graphs with OrtEnvironment.createSession(file.absolutePath). " +
                "Because ONNX Runtime Android needs seekable local POSIX paths and companion .onnx_data shards, " +
                "it cannot run directly from Android content:// URIs. Only the model you choose is cached locally for offline inference.",
        )
    }

    fun takePersistableReadPermission(uri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.getOrDefault(false)
    }

    fun releaseAllPersistedPermissions(config: DrivePersistedConfig) {
        val resolver = context.contentResolver
        val uris = buildSet {
            config.treeUri?.let { add(it) }
            addAll(config.pinnedFileUris)
        }
        uris.forEach { raw ->
            runCatching {
                resolver.releasePersistableUriPermission(
                    Uri.parse(raw),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    fun resolveTreeDisplayName(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            queryDisplayName(docUri) ?: treeUri.lastPathSegment ?: "Selected Folder"
        }.getOrDefault(treeUri.lastPathSegment ?: "Selected Folder")
    }

    fun resolveFileDisplayName(fileUri: Uri): String =
        queryDisplayName(fileUri) ?: fileUri.lastPathSegment ?: "Selected File"

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    suspend fun verifyAccess(config: DrivePersistedConfig): DriveAccessProbeResult = withContext(Dispatchers.IO) {
        val hasTree = !config.treeUri.isNullOrBlank()
        val hasFiles = config.pinnedFileUris.isNotEmpty()
        if (!hasTree && !hasFiles) {
            return@withContext DriveAccessProbeResult(
                status = if (isGoogleDriveInstalled() || countDocumentsProviders() > 0) {
                    DriveConnectionStatus.DISCONNECTED
                } else {
                    DriveConnectionStatus.UNAVAILABLE
                },
                detail = if (isGoogleDriveInstalled() || countDocumentsProviders() > 0) {
                    "Not connected. Select a Google Drive folder or model file via Android's system file picker."
                } else {
                    "Google Drive app was not detected on this device. Other Android document providers may still work."
                },
                isFromDriveAuthority = false,
            )
        }

        val networkOk = isNetworkConnected()
        var anyReadable = false
        var sawSecurityError = false
        var sawDriveAuthority = false
        var lastErr = ""

        if (hasTree) {
            val uri = Uri.parse(config.treeUri)
            if (isGoogleDriveAuthority(uri.authority)) sawDriveAuthority = true
            runCatching {
                val docId = DocumentsContract.getTreeDocumentId(uri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(uri, docId)
                context.contentResolver.query(
                    childrenUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null,
                    null,
                    null,
                )?.use {
                    anyReadable = true
                } ?: run {
                    lastErr = "Document provider returned no cursor for the selected folder."
                }
            }.onFailure { err ->
                if (err is SecurityException) sawSecurityError = true
                lastErr = err.message ?: err.javaClass.simpleName
            }
        }

        if (!anyReadable && hasFiles) {
            for (raw in config.pinnedFileUris) {
                val uri = Uri.parse(raw)
                if (isGoogleDriveAuthority(uri.authority)) sawDriveAuthority = true
                runCatching {
                    context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) anyReadable = true
                    }
                }.onFailure { err ->
                    if (err is SecurityException) sawSecurityError = true
                    lastErr = err.message ?: err.javaClass.simpleName
                }
                if (anyReadable) break
            }
        }

        when {
            anyReadable -> {
                val sourceLabel = if (sawDriveAuthority) "Google Drive" else "SAF document provider"
                val netNote = if (networkOk) "" else " (offline — remote files may require internet to cache)"
                DriveAccessProbeResult(
                    status = DriveConnectionStatus.CONNECTED,
                    detail = "Verified read access via $sourceLabel$netNote. Only selected folder/files are visible to Lufash AI.",
                    isFromDriveAuthority = sawDriveAuthority,
                )
            }
            sawSecurityError -> DriveAccessProbeResult(
                status = DriveConnectionStatus.PERMISSION_DENIED,
                detail = "Access permission expired or was revoked. Re-select your Google Drive folder or file to restore access.",
                isFromDriveAuthority = sawDriveAuthority,
            )
            else -> DriveAccessProbeResult(
                status = DriveConnectionStatus.ERROR,
                detail = buildString {
                    append("Could not read the selected cloud location")
                    if (!networkOk) append(" while offline")
                    if (lastErr.isNotBlank()) append(": $lastErr") else append(".")
                },
                isFromDriveAuthority = sawDriveAuthority,
            )
        }
    }

    /**
     * Scans only the user-selected SAF folder (bounded depth = 2) and any user-picked files.
     * Never scans the user's full Google Drive account.
     */
    suspend fun scanConfiguredPackages(config: DrivePersistedConfig): List<DriveModelPackage> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<DriveModelPackage>()
            val cacheRunnable = isCachedModelRunnable()
            val cacheBytes = getCacheSizeBytes()
            val cachedName = getSavedCachedModelName()
            val shaSummary = getSavedShaSummary()

            config.treeUri?.takeIf { it.isNotBlank() }?.let { rawTree ->
                val treeUri = Uri.parse(rawTree)
                val isDrive = isGoogleDriveAuthority(treeUri.authority)
                val rootName = config.treeDisplayName.ifBlank { resolveTreeDisplayName(treeUri) }
                val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                if (rootDocId != null) {
                    val directEntries = queryChildren(treeUri, rootDocId)
                    val allEntries = mutableListOf<DriveFileEntry>()
                    val rootIsModelContainer = directEntries.any {
                        it.isDir && it.name.lowercase() in KNOWN_MODEL_SUBDIRS
                    } || directEntries.any { !it.isDir && isRelevantModelFile(it.name) }

                    if (rootIsModelContainer) {
                        collectFilesBounded(
                            treeUri = treeUri,
                            parentDocId = rootDocId,
                            relPrefix = "",
                            depth = 0,
                            maxDepth = 2,
                            isDrive = isDrive,
                            out = allEntries,
                        )
                        val pkg = buildPackageFromFiles(
                            id = "tree_${treeUri.hashCode()}",
                            name = rootName,
                            locationLabel = if (isDrive) "Google Drive · $rootName" else "SAF Folder · $rootName",
                            files = allEntries.filterNot { it.isArchive },
                            isFromDrive = isDrive,
                            isCachedLocally = cacheRunnable && cachedName == rootName,
                            cachedSizeBytes = if (cacheRunnable && cachedName == rootName) cacheBytes else 0L,
                            shaSummary = if (cacheRunnable && cachedName == rootName) shaSummary else "",
                        )
                        if (pkg.files.isNotEmpty()) results.add(pkg)

                        allEntries.filter { it.isArchive }.forEach { zipEntry ->
                            results.add(
                                buildArchivePackage(
                                    entry = zipEntry,
                                    parentLabel = rootName,
                                    isCached = cacheRunnable && cachedName == zipEntry.displayName,
                                    cachedBytes = if (cacheRunnable && cachedName == zipEntry.displayName) cacheBytes else 0L,
                                    shaSummary = if (cacheRunnable && cachedName == zipEntry.displayName) shaSummary else "",
                                )
                            )
                        }
                    } else {
                        // Treat each immediate subfolder as a separate candidate model package
                        directEntries.filter { it.isDir }.forEach { sub ->
                            coroutineContext.ensureActive()
                            val subFiles = mutableListOf<DriveFileEntry>()
                            collectFilesBounded(
                                treeUri = treeUri,
                                parentDocId = sub.documentId,
                                relPrefix = "",
                                depth = 0,
                                maxDepth = 2,
                                isDrive = isDrive,
                                out = subFiles,
                            )
                            val nonArchives = subFiles.filterNot { it.isArchive }
                            if (nonArchives.isNotEmpty()) {
                                results.add(
                                    buildPackageFromFiles(
                                        id = "sub_${sub.documentId.hashCode()}",
                                        name = sub.name,
                                        locationLabel = if (isDrive) "Google Drive · $rootName/${sub.name}" else "SAF Folder · $rootName/${sub.name}",
                                        files = nonArchives,
                                        isFromDrive = isDrive,
                                        isCachedLocally = cacheRunnable && cachedName == sub.name,
                                        cachedSizeBytes = if (cacheRunnable && cachedName == sub.name) cacheBytes else 0L,
                                        shaSummary = if (cacheRunnable && cachedName == sub.name) shaSummary else "",
                                    )
                                )
                            }
                            subFiles.filter { it.isArchive }.forEach { zipEntry ->
                                results.add(
                                    buildArchivePackage(
                                        entry = zipEntry,
                                        parentLabel = "$rootName/${sub.name}",
                                        isCached = cacheRunnable && cachedName == zipEntry.displayName,
                                        cachedBytes = if (cacheRunnable && cachedName == zipEntry.displayName) cacheBytes else 0L,
                                        shaSummary = if (cacheRunnable && cachedName == zipEntry.displayName) shaSummary else "",
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Include user-picked individual files (ZIP archives or standalone model files)
            config.pinnedFileUris.forEachIndexed { idx, rawUri ->
                coroutineContext.ensureActive()
                val uri = Uri.parse(rawUri)
                val isDrive = isGoogleDriveAuthority(uri.authority)
                val fallbackName = config.pinnedDisplayNames.getOrNull(idx).orEmpty().ifBlank { "Selected File" }
                val meta = querySingleFileMeta(uri, fallbackName, isDrive) ?: return@forEachIndexed
                if (meta.isArchive) {
                    results.add(
                        buildArchivePackage(
                            entry = meta,
                            parentLabel = if (isDrive) "Google Drive" else "Device / SAF",
                            isCached = cacheRunnable && cachedName == meta.displayName,
                            cachedBytes = if (cacheRunnable && cachedName == meta.displayName) cacheBytes else 0L,
                            shaSummary = if (cacheRunnable && cachedName == meta.displayName) shaSummary else "",
                        )
                    )
                } else {
                    results.add(
                        DriveModelPackage(
                            id = "file_${uri.hashCode()}",
                            name = meta.displayName,
                            sourceType = DrivePackageSourceType.SINGLE_FILE,
                            locationLabel = if (isDrive) "Google Drive · Selected file" else "SAF · Selected file",
                            totalSizeBytes = meta.sizeBytes,
                            files = listOf(meta),
                            hasUnetWeights = meta.displayName.lowercase().endsWith(".onnx"),
                            compatibility = if (meta.displayName.lowercase().endsWith(".onnx")) {
                                DrivePackageCompatibility.MISSING_COMPONENTS
                            } else {
                                DrivePackageCompatibility.UNSUPPORTED_FORMAT
                            },
                            compatibilitySummary = if (meta.displayName.lowercase().endsWith(".onnx")) {
                                "Standalone ONNX file detected. Diffusion inference also needs tokenizer, text_encoder, and vae_decoder inside a folder or ZIP package."
                            } else {
                                "Unsupported file format. Select an ONNX diffusion folder or a .zip package containing tokenizer/, text_encoder/, unet/, and vae_decoder/."
                            },
                            isFromDriveAuthority = isDrive,
                            isCachedLocally = false,
                        )
                    )
                }
            }

            results
        }

    private data class ChildDocMeta(
        val documentId: String,
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
        val lastModifiedMillis: Long,
    ) {
        val isDir: Boolean get() = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
    }

    private fun queryChildren(treeUri: Uri, parentDocId: String): List<ChildDocMeta> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val list = mutableListOf<ChildDocMeta>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2).orEmpty()
                    val size = if (c.isNull(3)) 0L else c.getLong(3).coerceAtLeast(0L)
                    val modified = if (c.isNull(4)) 0L else c.getLong(4)
                    list.add(ChildDocMeta(id, name, mime, size, modified))
                }
            }
        }
        return list
    }

    private fun querySingleFileMeta(uri: Uri, fallbackName: String, isDrive: Boolean): DriveFileEntry? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (!c.moveToFirst()) return@use null
                val name = c.getString(0)?.takeIf { it.isNotBlank() } ?: fallbackName
                val size = if (c.isNull(1)) 0L else c.getLong(1).coerceAtLeast(0L)
                val mime = context.contentResolver.getType(uri).orEmpty()
                DriveFileEntry(
                    documentUri = uri.toString(),
                    relativePath = sanitizeSegment(name),
                    displayName = name,
                    sizeBytes = size,
                    mimeType = mime,
                    isFromDriveAuthority = isDrive,
                    isArchive = name.lowercase().endsWith(".zip"),
                )
            }
        }.getOrNull()
    }

    private suspend fun collectFilesBounded(
        treeUri: Uri,
        parentDocId: String,
        relPrefix: String,
        depth: Int,
        maxDepth: Int,
        isDrive: Boolean,
        out: MutableList<DriveFileEntry>,
    ) {
        if (depth > maxDepth) return
        val children = queryChildren(treeUri, parentDocId)
        for (child in children) {
            coroutineContext.ensureActive()
            val safeName = sanitizeSegment(child.name)
            val relPath = if (relPrefix.isEmpty()) safeName else "$relPrefix/$safeName"
            if (child.isDir) {
                if (depth < maxDepth && child.name.lowercase() in KNOWN_MODEL_SUBDIRS) {
                    collectFilesBounded(treeUri, child.documentId, relPath, depth + 1, maxDepth, isDrive, out)
                }
            } else {
                val isZip = child.name.lowercase().endsWith(".zip")
                if (isZip || isRelevantModelFile(relPath)) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId)
                    out.add(
                        DriveFileEntry(
                            documentUri = docUri.toString(),
                            relativePath = relPath,
                            displayName = child.name,
                            sizeBytes = child.sizeBytes,
                            mimeType = child.mimeType,
                            lastModifiedMillis = child.lastModifiedMillis,
                            isFromDriveAuthority = isDrive,
                            isArchive = isZip,
                        )
                    )
                }
            }
        }
    }

    private fun buildArchivePackage(
        entry: DriveFileEntry,
        parentLabel: String,
        isCached: Boolean,
        cachedBytes: Long,
        shaSummary: String,
    ): DriveModelPackage {
        return DriveModelPackage(
            id = "zip_${entry.documentUri.hashCode()}",
            name = entry.displayName,
            sourceType = DrivePackageSourceType.ZIP_ARCHIVE,
            locationLabel = "$parentLabel · ${entry.displayName}",
            totalSizeBytes = entry.sizeBytes,
            files = listOf(entry),
            compatibility = DrivePackageCompatibility.COMPATIBLE_T2I,
            compatibilitySummary = "ZIP archive ready to inspect & extract safely into local cache. Required ONNX components (tokenizer, text_encoder, unet, vae_decoder) are verified during extraction.",
            isFromDriveAuthority = entry.isFromDriveAuthority,
            isCachedLocally = isCached,
            cachedSizeBytes = cachedBytes,
            lastVerifiedSha256Summary = shaSummary,
        )
    }

    private fun buildPackageFromFiles(
        id: String,
        name: String,
        locationLabel: String,
        files: List<DriveFileEntry>,
        isFromDrive: Boolean,
        isCachedLocally: Boolean,
        cachedSizeBytes: Long,
        shaSummary: String,
    ): DriveModelPackage {
        val paths = files.map { it.relativePath }
        val comp = classifyPackage(paths)
        return DriveModelPackage(
            id = id,
            name = name,
            sourceType = DrivePackageSourceType.FOLDER_PACKAGE,
            locationLabel = locationLabel,
            totalSizeBytes = files.sumOf { it.sizeBytes },
            files = files,
            hasUnetWeights = comp.hasUnet,
            hasTextEncoder = comp.hasTextEncoder,
            hasVaeDecoder = comp.hasVaeDecoder,
            hasVaeEncoder = comp.hasVaeEncoder,
            hasTokenizer = comp.hasTokenizer,
            hasScheduler = comp.hasScheduler,
            hasConfig = comp.hasConfig,
            compatibility = comp.compatibility,
            compatibilitySummary = comp.summary,
            isFromDriveAuthority = isFromDrive,
            isCachedLocally = isCachedLocally,
            cachedSizeBytes = cachedSizeBytes,
            lastVerifiedSha256Summary = shaSummary,
        )
    }

    /**
     * Caches only the selected model package into filesDir/photo_models/drive_cached_onnx/.
     * Original files in Google Drive are strictly read-only and never modified or deleted.
     */
    suspend fun cachePackageLocally(
        pkg: DriveModelPackage,
        pauseFlag: AtomicBoolean,
        onProgress: (currentFile: String, bytesCopied: Long, totalBytes: Long) -> Unit,
    ): DriveCacheResult = withContext(Dispatchers.IO) {
        val estimatedTotal = pkg.totalSizeBytes.coerceAtLeast(0L)
        val freeBytes = getPhoneFreeBytes()
        // For ZIP archives, extraction needs room for uncompressed weights (~1.15x archive size + headroom)
        val requiredBytes = if (pkg.sourceType == DrivePackageSourceType.ZIP_ARCHIVE) {
            (estimatedTotal * 115L / 100L) + STORAGE_HEADROOM_BYTES
        } else {
            estimatedTotal + STORAGE_HEADROOM_BYTES
        }
        if (estimatedTotal > 0L && freeBytes < requiredBytes) {
            error(
                "Insufficient local storage. Need ~${formatBytes(requiredBytes)} free, " +
                    "but only ${formatBytes(freeBytes)} is available on this device."
            )
        }

        val targetDir = cacheDir.apply { mkdirs() }
        val records = mutableListOf<PhotoModelFileRecord>()
        var totalCopied = 0L

        if (pkg.sourceType == DrivePackageSourceType.ZIP_ARCHIVE) {
            // Fresh extract avoids stale files from a different model
            targetDir.deleteRecursively()
            targetDir.mkdirs()
            val zipEntry = pkg.files.firstOrNull() ?: error("ZIP file entry is missing.")
            val zipUri = Uri.parse(zipEntry.documentUri)
            val tempDir = File(modelsRoot, "${DRIVE_CACHE_MODEL_ID}_extract_tmp").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            try {
                val entryNames = mutableListOf<String>()
                context.contentResolver.openInputStream(zipUri)?.use { raw ->
                    ZipInputStream(BufferedInputStream(raw, IO_BUFFER_SIZE)).use { zis ->
                        var entry: ZipEntry? = zis.nextEntry
                        while (entry != null) {
                            if (pauseFlag.get()) throw CancellationException("PAUSED_BY_USER")
                            coroutineContext.ensureActive()
                            val rawName = entry.name.replace("\\", "/")
                            if (!entry.isDirectory && isSafeRelativePath(rawName)) {
                                entryNames.add(rawName)
                                val outFile = safeChildFile(tempDir, rawName)
                                outFile.parentFile?.mkdirs()
                                onProgress(rawName, totalCopied, estimatedTotal)
                                FileOutputStream(outFile).use { out ->
                                    val buf = ByteArray(IO_BUFFER_SIZE)
                                    while (true) {
                                        if (pauseFlag.get()) throw CancellationException("PAUSED_BY_USER")
                                        coroutineContext.ensureActive()
                                        val read = zis.read(buf)
                                        if (read <= 0) break
                                        out.write(buf, 0, read)
                                        totalCopied += read
                                        onProgress(rawName, totalCopied, estimatedTotal)
                                    }
                                }
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } ?: error("Could not open the selected ZIP file from Google Drive.")

                val rootPrefix = findCommonRootPrefix(entryNames)
                for (rawName in entryNames) {
                    val stripped = stripCommonRoot(rawName, rootPrefix)
                    if (!isSafeRelativePath(stripped) || !isRelevantModelFile(stripped)) continue
                    val src = safeChildFile(tempDir, rawName)
                    val dst = safeChildFile(targetDir, stripped)
                    dst.parentFile?.mkdirs()
                    if (!src.renameTo(dst)) {
                        src.copyTo(dst, overwrite = true)
                    }
                    val digest = computeSha256(dst)
                    records.add(
                        PhotoModelFileRecord(
                            relativePath = stripped,
                            sizeBytes = dst.length(),
                            expectedSha256 = digest,
                            downloadedBytes = dst.length(),
                            verified = true,
                        )
                    )
                }
            } finally {
                tempDir.deleteRecursively()
            }
        } else {
            // Multi-file cloud folder: smart cache skips already-complete matching files
            val previousName = getSavedCachedModelName()
            if (previousName.isNotBlank() && previousName != pkg.name) {
                targetDir.deleteRecursively()
                targetDir.mkdirs()
            }
            for (fileEntry in pkg.files) {
                if (pauseFlag.get()) throw CancellationException("PAUSED_BY_USER")
                coroutineContext.ensureActive()
                if (!isSafeRelativePath(fileEntry.relativePath)) {
                    error("Rejected unsafe path inside selected folder: ${fileEntry.relativePath}")
                }
                val dst = safeChildFile(targetDir, fileEntry.relativePath)
                dst.parentFile?.mkdirs()

                if (dst.exists() && fileEntry.sizeBytes > 0L && dst.length() == fileEntry.sizeBytes) {
                    totalCopied += dst.length()
                    onProgress("Cached ${fileEntry.relativePath}", totalCopied, estimatedTotal)
                    val digest = computeSha256(dst)
                    records.add(
                        PhotoModelFileRecord(
                            relativePath = fileEntry.relativePath,
                            sizeBytes = dst.length(),
                            expectedSha256 = digest,
                            downloadedBytes = dst.length(),
                            verified = true,
                        )
                    )
                    continue
                }

                val partFile = safeChildFile(targetDir, "${fileEntry.relativePath}.part")
                val existingPart = if (partFile.exists()) partFile.length() else 0L
                val uri = Uri.parse(fileEntry.documentUri)
                var copiedThisFile = 0L

                context.contentResolver.openInputStream(uri)?.use { input ->
                    // Best-effort resume when provider stream supports skipping forward
                    var skipped = 0L
                    if (existingPart > 0L && fileEntry.sizeBytes > 0L && existingPart < fileEntry.sizeBytes) {
                        while (skipped < existingPart) {
                            val s = input.skip(existingPart - skipped)
                            if (s <= 0L) break
                            skipped += s
                        }
                    }
                    val resuming = skipped == existingPart && existingPart > 0L
                    RandomAccessFile(partFile, "rw").use { out ->
                        if (resuming) {
                            out.seek(existingPart)
                            copiedThisFile = existingPart
                            totalCopied += existingPart
                        } else {
                            out.setLength(0L)
                        }
                        val buf = ByteArray(IO_BUFFER_SIZE)
                        while (true) {
                            if (pauseFlag.get()) throw CancellationException("PAUSED_BY_USER")
                            coroutineContext.ensureActive()
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            copiedThisFile += read
                            totalCopied += read
                            onProgress(fileEntry.relativePath, totalCopied, estimatedTotal)
                        }
                    }
                } ?: error("Could not read ${fileEntry.relativePath} from Google Drive.")

                if (fileEntry.sizeBytes > 0L && partFile.length() != fileEntry.sizeBytes) {
                    partFile.delete()
                    error("Transfer size mismatch for ${fileEntry.relativePath} (got ${formatBytes(partFile.length())}, expected ${formatBytes(fileEntry.sizeBytes)}).")
                }
                if (dst.exists()) dst.delete()
                if (!partFile.renameTo(dst)) {
                    partFile.copyTo(dst, overwrite = true)
                    partFile.delete()
                }
                val digest = computeSha256(dst)
                records.add(
                    PhotoModelFileRecord(
                        relativePath = fileEntry.relativePath,
                        sizeBytes = dst.length(),
                        expectedSha256 = digest,
                        downloadedBytes = dst.length(),
                        verified = true,
                    )
                )
            }
        }

        val entry = PhotoModelCatalog.findById(DRIVE_CACHE_MODEL_ID)
            ?: error("Catalog entry $DRIVE_CACHE_MODEL_ID is missing.")
        val shaSummary = if (records.isNotEmpty()) {
            val combined = MessageDigest.getInstance("SHA-256").let { md ->
                records.sortedBy { it.relativePath }.forEach {
                    md.update("${it.relativePath}:${it.expectedSha256}\n".toByteArray(Charsets.UTF_8))
                }
                md.digest().joinToString("") { "%02x".format(it) }.take(16)
            }
            "SHA-256 manifest: $combined… (${records.size} files)"
        } else {
            ""
        }

        val manifest = InstalledPhotoModelManifest(
            modelId = entry.id,
            repoId = "drive://cached/${sanitizeSegment(pkg.name)}",
            commitSha = "drive-cache",
            installedAtMillis = System.currentTimeMillis(),
            totalSizeBytes = records.sumOf { it.sizeBytes },
            files = records,
            hasTokenizer = File(targetDir, "tokenizer/vocab.json").exists() &&
                File(targetDir, "tokenizer/merges.txt").exists(),
            hasTextEncoder = hasOnnxIn(File(targetDir, "text_encoder")),
            hasUnet = hasOnnxIn(File(targetDir, "unet")),
            hasVaeDecoder = hasOnnxIn(File(targetDir, "vae_decoder")),
            hasVaeEncoder = hasOnnxIn(File(targetDir, "vae_encoder")),
            customLocalFolder = true,
        )

        if (!manifest.isRunnableForTextToImage) {
            targetDir.deleteRecursively()
            error("Cached package is missing required components (tokenizer, text_encoder, unet, or vae_decoder). No incomplete model was marked ready.")
        }

        val manifestFile = File(targetDir, "lufash_manifest.json")
        manifestFile.writeText(json.encodeToString(manifest), Charsets.UTF_8)
        prefs.edit()
            .putString(KEY_CACHED_MODEL_NAME, pkg.name)
            .putString(KEY_LAST_SHA_SUMMARY, shaSummary)
            .apply()

        DriveCacheResult(
            manifest = manifest,
            sha256Summary = shaSummary,
            totalCachedBytes = computeDirSize(targetDir),
        )
    }

    suspend fun verifyCachedModelIntegrity(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        photoModelRepo.verifyInstalledModel(DRIVE_CACHE_MODEL_ID)
    }

    /**
     * Exports an installed local Photo Studio model as a ZIP archive into the destination URI
     * returned by ACTION_CREATE_DOCUMENT (e.g. Google Drive).
     */
    suspend fun exportLocalModelToDocumentUri(
        modelId: String,
        destUri: Uri,
        onProgress: (bytesWritten: Long, totalBytes: Long, currentFile: String) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val modelDir = photoModelRepo.getModelDir(modelId)
        require(modelDir.exists() && modelDir.isDirectory) { "Selected local model folder was not found." }
        val files = modelDir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".part") }
            .toList()
        val totalBytes = files.sumOf { it.length() }
        var written = 0L

        val outStream = context.contentResolver.openOutputStream(destUri)
            ?: error("Could not open the destination file for writing.")
        outStream.use { raw ->
            ZipOutputStream(raw).use { zos ->
                val buf = ByteArray(IO_BUFFER_SIZE)
                for (file in files) {
                    coroutineContext.ensureActive()
                    val relPath = file.relativeTo(modelDir).path.replace(File.separatorChar, '/')
                    if (!isSafeRelativePath(relPath)) continue
                    zos.putNextEntry(ZipEntry(relPath))
                    file.inputStream().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buf)
                            if (read <= 0) break
                            zos.write(buf, 0, read)
                            written += read
                            onProgress(written, totalBytes, relPath)
                        }
                    }
                    zos.closeEntry()
                }
            }
        }
        written
    }

    /**
     * Deletes ONLY the temporary local cache inside app-private storage.
     * Never modifies or deletes any original files inside Google Drive.
     */
    fun clearLocalCacheOnly(): Boolean {
        prefs.edit()
            .remove(KEY_CACHED_MODEL_NAME)
            .remove(KEY_LAST_SHA_SUMMARY)
            .apply()
        return if (cacheDir.exists()) cacheDir.deleteRecursively() else true
    }

    private fun hasOnnxIn(dir: File): Boolean =
        dir.exists() && dir.isDirectory && dir.listFiles()?.any { it.isFile && it.name.lowercase().endsWith(".onnx") } == true

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(IO_BUFFER_SIZE)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun computeDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    private fun safeChildFile(baseDir: File, relativePath: String): File {
        require(isSafeRelativePath(relativePath)) { "Rejected unsafe relative path: $relativePath" }
        val baseCanonical = baseDir.canonicalFile
        val resolved = File(baseCanonical, relativePath).canonicalFile
        require(resolved.path.startsWith(baseCanonical.path + File.separator)) {
            "Archive path escaped destination directory."
        }
        return resolved
    }

    data class PackageClassification(
        val hasUnet: Boolean,
        val hasTextEncoder: Boolean,
        val hasVaeDecoder: Boolean,
        val hasVaeEncoder: Boolean,
        val hasTokenizer: Boolean,
        val hasScheduler: Boolean,
        val hasConfig: Boolean,
        val compatibility: DrivePackageCompatibility,
        val summary: String,
    )

    companion object {
        const val DRIVE_CACHE_MODEL_ID = "drive_cached_onnx"
        const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"
        private const val PREFS_NAME = "lufash_drive_storage_prefs"
        private const val KEY_CONFIG_JSON = "drive_config_json"
        private const val KEY_CACHED_MODEL_NAME = "cached_model_name"
        private const val KEY_LAST_SHA_SUMMARY = "last_sha_summary"
        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val STORAGE_HEADROOM_BYTES = 150L * 1024L * 1024L

        private val KNOWN_MODEL_SUBDIRS = setOf(
            "tokenizer",
            "text_encoder",
            "unet",
            "vae_decoder",
            "vae_encoder",
            "scheduler",
        )

        fun isGoogleDriveAuthority(authority: String?): Boolean {
            if (authority.isNullOrBlank()) return false
            val lower = authority.lowercase()
            return lower.contains("com.google.android.apps.docs")
        }

        fun isSafeRelativePath(path: String): Boolean {
            if (path.isBlank() || path.startsWith("/") || path.contains("\\") || path.contains('\u0000')) {
                return false
            }
            if (Regex("^[a-zA-Z]:").containsMatchIn(path)) return false
            val segments = path.split("/")
            return segments.none { it.isBlank() || it == "." || it == ".." }
        }

        fun findCommonRootPrefix(paths: List<String>): String {
            if (paths.isEmpty()) return ""
            val firstSegments = paths.map { it.substringBefore("/", missingDelimiterValue = "") }
            val candidate = firstSegments.first()
            if (candidate.isBlank() || candidate.lowercase() in KNOWN_MODEL_SUBDIRS) return ""
            return if (firstSegments.all { it == candidate }) "$candidate/" else ""
        }

        fun stripCommonRoot(path: String, rootPrefix: String): String {
            return if (rootPrefix.isNotBlank() && path.startsWith(rootPrefix)) {
                path.removePrefix(rootPrefix)
            } else {
                path
            }
        }

        fun isRelevantModelFile(relativePath: String): Boolean {
            val lower = relativePath.lowercase()
            if (lower.endsWith(".md") || lower.endsWith(".txt") && !lower.endsWith("merges.txt")) {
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
                lower.endsWith("model_index.json") ||
                lower.endsWith("scheduler_config.json") ||
                lower.endsWith("config.json")
        }

        fun classifyPackage(relativePaths: List<String>): PackageClassification {
            val lower = relativePaths.map { it.lowercase() }
            val hasUnet = lower.any { it.startsWith("unet/") && it.endsWith(".onnx") }
            val hasTe = lower.any { it.startsWith("text_encoder/") && it.endsWith(".onnx") }
            val hasVaeDec = lower.any { it.startsWith("vae_decoder/") && it.endsWith(".onnx") }
            val hasVaeEnc = lower.any { it.startsWith("vae_encoder/") && it.endsWith(".onnx") }
            val hasTok = lower.any { it == "tokenizer/vocab.json" } && lower.any { it == "tokenizer/merges.txt" }
            val hasScheduler = lower.any { it.startsWith("scheduler/") && it.endsWith(".json") }
            val hasConfig = lower.any { it == "model_index.json" || it.endsWith("config.json") }

            val missing = buildList {
                if (!hasTok) add("tokenizer")
                if (!hasTe) add("text_encoder")
                if (!hasUnet) add("unet")
                if (!hasVaeDec) add("vae_decoder")
            }

            return when {
                missing.isEmpty() && hasVaeEnc -> PackageClassification(
                    hasUnet = hasUnet,
                    hasTextEncoder = hasTe,
                    hasVaeDecoder = hasVaeDec,
                    hasVaeEncoder = true,
                    hasTokenizer = hasTok,
                    hasScheduler = hasScheduler,
                    hasConfig = hasConfig,
                    compatibility = DrivePackageCompatibility.COMPATIBLE_T2I_I2I,
                    summary = "All required ONNX diffusion components + VAE encoder found (supports Text-to-Image & Image-to-Image).",
                )
                missing.isEmpty() -> PackageClassification(
                    hasUnet = hasUnet,
                    hasTextEncoder = hasTe,
                    hasVaeDecoder = hasVaeDec,
                    hasVaeEncoder = false,
                    hasTokenizer = hasTok,
                    hasScheduler = hasScheduler,
                    hasConfig = hasConfig,
                    compatibility = DrivePackageCompatibility.COMPATIBLE_T2I,
                    summary = "Required Text-to-Image ONNX components found. Optional vae_encoder not present (Image-to-Image disabled).",
                )
                else -> PackageClassification(
                    hasUnet = hasUnet,
                    hasTextEncoder = hasTe,
                    hasVaeDecoder = hasVaeDec,
                    hasVaeEncoder = hasVaeEnc,
                    hasTokenizer = hasTok,
                    hasScheduler = hasScheduler,
                    hasConfig = hasConfig,
                    compatibility = DrivePackageCompatibility.MISSING_COMPONENTS,
                    summary = "Incomplete ONNX package — missing: ${missing.joinToString(", ")}.",
                )
            }
        }

        fun sanitizeSegment(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "file" }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
