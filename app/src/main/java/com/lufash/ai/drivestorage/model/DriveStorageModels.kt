package com.lufash.ai.drivestorage.model

import kotlinx.serialization.Serializable

enum class DriveConnectionStatus(val label: String) {
    DISCONNECTED("Not Connected"),
    CHECKING("Checking Access"),
    CONNECTED("Connected"),
    PERMISSION_DENIED("Permission Denied"),
    UNAVAILABLE("Drive Unavailable"),
    ERROR("Connection Error"),
}

enum class DrivePackageCompatibility(val label: String) {
    COMPATIBLE_T2I_I2I("Ready (Text + Image-to-Image)"),
    COMPATIBLE_T2I("Ready (Text-to-Image)"),
    MISSING_COMPONENTS("Incomplete Package"),
    UNSUPPORTED_FORMAT("Unsupported Format"),
}

enum class DrivePackageSourceType(val label: String) {
    FOLDER_PACKAGE("Cloud Folder"),
    ZIP_ARCHIVE("ZIP Archive"),
    SINGLE_FILE("Selected File"),
}

@Serializable
data class DrivePersistedConfig(
    val treeUri: String? = null,
    val treeDisplayName: String = "",
    val pinnedFileUris: List<String> = emptyList(),
    val pinnedDisplayNames: List<String> = emptyList(),
    val lastVerifiedAtMillis: Long = 0L,
    val lastErrorMessage: String = "",
)

data class DriveFileEntry(
    val documentUri: String,
    val relativePath: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String = "",
    val lastModifiedMillis: Long = 0L,
    val isFromDriveAuthority: Boolean = false,
    val isArchive: Boolean = false,
)

data class DriveModelPackage(
    val id: String,
    val name: String,
    val sourceType: DrivePackageSourceType,
    val locationLabel: String,
    val totalSizeBytes: Long,
    val files: List<DriveFileEntry>,
    val hasUnetWeights: Boolean = false,
    val hasTextEncoder: Boolean = false,
    val hasVaeDecoder: Boolean = false,
    val hasVaeEncoder: Boolean = false,
    val hasTokenizer: Boolean = false,
    val hasScheduler: Boolean = false,
    val hasConfig: Boolean = false,
    val compatibility: DrivePackageCompatibility = DrivePackageCompatibility.MISSING_COMPONENTS,
    val compatibilitySummary: String = "",
    val isFromDriveAuthority: Boolean = false,
    val isCachedLocally: Boolean = false,
    val cachedSizeBytes: Long = 0L,
    val lastVerifiedSha256Summary: String = "",
) {
    val isRunnable: Boolean
        get() = compatibility == DrivePackageCompatibility.COMPATIBLE_T2I ||
            compatibility == DrivePackageCompatibility.COMPATIBLE_T2I_I2I
}

data class LocalExportableModel(
    val modelId: String,
    val displayName: String,
    val sizeBytes: Long,
)

data class DirectAccessReport(
    val supportsContentUri: Boolean = false,
    val supportsSeekableFile: Boolean = true,
    val supportsRandomAccess: Boolean = true,
    val supportsPartialRead: Boolean = false,
    val supportsFileDescriptor: Boolean = false,
    val verdictTitle: String = "Local Cache Required for ONNX Inference",
    val explanation: String = "The bundled ONNX Runtime Android engine opens model graphs via seekable local file paths (mmap and companion .onnx_data shards). It cannot load Android content:// URIs directly from Google Drive, so only the model you choose is cached locally for offline inference.",
)

sealed interface DriveTransferState {
    data object Idle : DriveTransferState
    data class Scanning(val message: String) : DriveTransferState
    data class Caching(
        val modelName: String,
        val currentFileName: String,
        val bytesCopied: Long,
        val totalBytes: Long,
        val isPaused: Boolean = false,
        val message: String = "",
    ) : DriveTransferState {
        val fraction: Float
            get() = if (totalBytes > 0L) (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Verifying(
        val modelName: String,
        val message: String,
    ) : DriveTransferState
    data class Exporting(
        val sourceModelName: String,
        val bytesWritten: Long,
        val totalBytes: Long,
        val message: String = "",
    ) : DriveTransferState {
        val fraction: Float
            get() = if (totalBytes > 0L) (bytesWritten.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Completed(val message: String) : DriveTransferState
    data class Cancelled(val message: String) : DriveTransferState
    data class Error(
        val message: String,
        val recoveryHint: String = "",
    ) : DriveTransferState
}

data class DriveStorageUiState(
    val connectionStatus: DriveConnectionStatus = DriveConnectionStatus.DISCONNECTED,
    val driveAppInstalled: Boolean = false,
    val documentsProviderCount: Int = 0,
    val isNetworkConnected: Boolean = false,
    val config: DrivePersistedConfig = DrivePersistedConfig(),
    val statusDetail: String = "Not connected. Select a Google Drive folder or model file via Android's system file picker.",
    val packages: List<DriveModelPackage> = emptyList(),
    val localExportableModels: List<LocalExportableModel> = emptyList(),
    val selectedExportModelId: String? = null,
    val phoneFreeBytes: Long = 0L,
    val driveCacheBytes: Long = 0L,
    val otherLocalModelsBytes: Long = 0L,
    val driveCachePath: String = "",
    val driveFreeSpaceLabel: String = "Not reported by Android SAF provider",
    val isCachedModelRunnable: Boolean = false,
    val cachedModelName: String = "",
    val cachedModelShaSummary: String = "",
    val directAccessReport: DirectAccessReport = DirectAccessReport(),
    val transferState: DriveTransferState = DriveTransferState.Idle,
    val pendingCachePackage: DriveModelPackage? = null,
    val showClearCacheConfirm: Boolean = false,
    val showDisconnectConfirm: Boolean = false,
    val statusNotice: String? = null,
)
