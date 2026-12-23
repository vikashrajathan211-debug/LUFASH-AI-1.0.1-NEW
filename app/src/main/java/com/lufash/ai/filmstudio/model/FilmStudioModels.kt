package com.lufash.ai.filmstudio.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConnectionHealth {
    CONNECTED,
    ISSUE,
    DISCONNECTED,
}

@Serializable
enum class ScanStageStatus {
    WAITING,
    PROCESSING,
    COMPLETED,
    FAILED,
}

@Serializable
enum class ProviderType(val label: String) {
    PUBLIC_SCANNER("Public Website Scanner"),
    MCP_OAUTH("Official MCP + OAuth 2.1"),
    CUSTOM_PROXY("Lufash Backend Proxy"),
    RUNWAY("Runway Official API"),
    LUMA("Luma Dream Machine API"),
    OPENAI_COMPAT("Official REST / OpenAPI Video"),
    UNSUPPORTED("Unsupported Provider"),
}

@Serializable
data class ScanStageState(
    val order: Int,
    val title: String,
    val status: ScanStageStatus = ScanStageStatus.WAITING,
    val detail: String = "",
)

@Serializable
data class FilmStudioModel(
    val id: String,
    val name: String,
    val version: String,
    val providerName: String,
    val providerType: ProviderType,
    val supportsTextToVideo: Boolean = true,
    val supportsImageToVideo: Boolean = false,
    val supportsFirstFrame: Boolean = false,
    val supportsLastFrame: Boolean = false,
    val maxReferenceImages: Int = 0,
    val supportedDurationsSeconds: List<Int> = emptyList(),
    val supportedResolutions: List<String> = emptyList(),
    val supportedAspectRatios: List<String> = emptyList(),
    val supportedFps: List<Int> = emptyList(),
    val supportedOutputFormats: List<String> = emptyList(),
    val supportsNegativePrompt: Boolean = false,
    val supportsSeed: Boolean = false,
    val accountAccessStatus: String = "Authorized",
    val endpointPath: String = "",
    val description: String = "",
    val category: String = "",
    val supportedImageFormats: List<String> = emptyList(),
    val maxFileSizeMb: Int? = null,
    val availabilityStatus: String = "Not Verified",
    val authRequired: Boolean = true,
    val featureInfoAvailable: Boolean = true,
    val inspectionLimitation: String = "",
) {
    val resolvedCategory: String
        get() = category.ifBlank {
            when {
                supportsFirstFrame && supportsLastFrame -> "Keyframes"
                supportsImageToVideo && supportsTextToVideo -> "Text & Image to Video"
                supportsImageToVideo -> "Image-to-Video"
                supportsTextToVideo -> "Text-to-Video"
                else -> "Other"
            }
        }
}

@Serializable
data class ProviderConnection(
    val websiteUrl: String,
    val proxyUrl: String = "",
    val providerName: String,
    val providerType: ProviderType,
    val apiBaseUrl: String,
    val health: ConnectionHealth = ConnectionHealth.CONNECTED,
    val authStatus: String = "Authenticated",
    val lastSuccessfulScanMillis: Long = 0L,
    val modelCount: Int = 0,
    val lastErrorMessage: String = "",
    val apiKeyHint: String = "",
)

@Serializable
data class FilmStudioImageItem(
    val id: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val formatLabel: String = "",
)

@Serializable
enum class FilmStudioJobStatus {
    VALIDATING,
    UPLOADING_IMAGES,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Serializable
data class FilmStudioJob(
    val localId: String,
    val remoteJobId: String = "",
    val providerName: String,
    val providerType: ProviderType,
    val modelId: String,
    val modelName: String,
    val modeLabel: String,
    val prompt: String,
    val negativePrompt: String = "",
    val cameraMovement: String = "",
    val actionDescription: String = "",
    val sceneDescription: String = "",
    val seed: Long? = null,
    val durationSeconds: Int? = null,
    val resolution: String = "",
    val aspectRatio: String = "",
    val fps: Int? = null,
    val outputFormat: String = "",
    val referenceImageUris: List<String> = emptyList(),
    val firstFrameUri: String? = null,
    val lastFrameUri: String? = null,
    val status: FilmStudioJobStatus = FilmStudioJobStatus.VALIDATING,
    val statusDetail: String = "",
    val providerProgressPercent: Int? = null,
    val videoUrl: String = "",
    val errorMessage: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class FilmStudioProjectItem(
    val id: String,
    val remoteJobId: String = "",
    val title: String,
    val prompt: String,
    val modelName: String,
    val providerName: String,
    val durationSeconds: Int? = null,
    val resolution: String = "",
    val aspectRatio: String = "",
    val videoUrl: String,
    val referenceImageUris: List<String> = emptyList(),
    val savedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
data class FilmStudioDownloadRecord(
    val id: String,
    val fileName: String,
    val modelName: String,
    val videoUrl: String,
    val systemDownloadId: Long = -1L,
    val downloadedAtMillis: Long = System.currentTimeMillis(),
)

enum class FilmStudioSubRoute {
    CONNECTION,
    WORKSPACE,
    RESULT,
    LIBRARY,
}

enum class ConnectionWizardStep {
    DETAILS,
    AUTH,
    SCAN_REPORT,
}

data class FilmStudioUiState(
    val initialized: Boolean = false,
    val subRoute: FilmStudioSubRoute = FilmStudioSubRoute.CONNECTION,
    val connectionStep: ConnectionWizardStep = ConnectionWizardStep.DETAILS,
    val connection: ProviderConnection? = null,
    val websiteRecord: WebsiteConnectionRecord? = null,
    val managedWebsites: List<ManagedWebsiteEntry> = emptyList(),
    val showConnectionSheet: Boolean = false,
    val websiteUrlInput: String = "",
    val websiteNameInput: String = "",
    val websiteUsernameInput: String = "",
    val selectedStudioVersion: String = "WEBSITE_SCANNER",
    val selectedModelCategory: String = "All",
    val isScanning: Boolean = false,
    val scanStages: List<ScanStageState> = defaultScanStages(),
    val scanError: String? = null,
    val scanErrorType: WebsiteScanErrorType? = null,
    val models: List<FilmStudioModel> = emptyList(),
    val selectedModelId: String? = null,
    val generationMode: String = "TEXT_TO_VIDEO",
    val referenceImages: List<FilmStudioImageItem> = emptyList(),
    val firstFrame: FilmStudioImageItem? = null,
    val lastFrame: FilmStudioImageItem? = null,
    val isImportingImages: Boolean = false,
    val imageImportProgress: Float = 0f,
    val imageImportError: String? = null,
    val mainPrompt: String = "",
    val negativePrompt: String = "",
    val cameraMovement: String = "",
    val actionDescription: String = "",
    val sceneDescription: String = "",
    val seedInput: String = "",
    val selectedDuration: Int? = null,
    val selectedResolution: String = "",
    val selectedAspectRatio: String = "",
    val selectedFps: Int? = null,
    val selectedOutputFormat: String = "",
    val activeJob: FilmStudioJob? = null,
    val resultJob: FilmStudioJob? = null,
    val jobsHistory: List<FilmStudioJob> = emptyList(),
    val projectLibrary: List<FilmStudioProjectItem> = emptyList(),
    val downloadHistory: List<FilmStudioDownloadRecord> = emptyList(),
    val generationError: String? = null,
    val statusToast: String? = null,
    val liveScan: LiveScanState = LiveScanState(),
    val liveJobs: List<LiveProcessingJob> = emptyList(),
    val authorizedSession: AuthorizedSessionStatus? = null,
    val isAuthorizingSession: Boolean = false,
    val authStatusMessage: String? = null,
    val modelRegistry: List<RegisteredModelFamily> = emptyList(),
    val modelTimingHistory: Map<String, ModelTimingRecord> = emptyMap(),
    val connectionVerification: ConnectionVerificationSnapshot = ConnectionVerificationSnapshot(),
    val sixStageStatus: SixStageStatus = SixStageStatus(),
    val lastScanStatus: String = "Not Scanned",
    val lastSuccessfulScanMillis: Long = 0L,
    val modelDiscoveryStatus: String = "Not Verified",
    val featureDiscoveryStatus: String = "Not Verified",
    val scanLimitation: String = "",
    val isImportingVideo: Boolean = false,
    val videoImportMessage: String? = null,
    val videoImportError: String? = null,
) {
    val selectedModel: FilmStudioModel?
        get() = models.firstOrNull { it.id == selectedModelId } ?: models.firstOrNull()

    val isWebsiteConnected: Boolean
        get() = websiteRecord != null

    val isAccountVerified: Boolean
        get() = websiteRecord?.isAccountVerified == true

    val hasAuthorizedExecutionSession: Boolean
        get() = authorizedSession != null && connection?.providerType == ProviderType.MCP_OAUTH

    val modelCategories: List<String>
        get() = if (models.isEmpty()) emptyList()
        else listOf("All") + models.map { it.resolvedCategory }.distinct()

    val filteredModels: List<FilmStudioModel>
        get() = if (selectedModelCategory == "All") models
        else models.filter { it.resolvedCategory == selectedModelCategory }
}

fun defaultScanStages(): List<ScanStageState> = listOf(
    ScanStageState(1, "Website Connection"),
    ScanStageState(2, "Account Authorization Verification"),
    ScanStageState(3, "Website Capability Discovery"),
    ScanStageState(4, "Model Discovery"),
    ScanStageState(5, "Model Settings Discovery"),
    ScanStageState(6, "Generation Integration Verification"),
    ScanStageState(7, "Live Status Verification"),
    ScanStageState(8, "Video Retrieval Verification"),
    ScanStageState(9, "Integration Readiness Report"),
)
