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
)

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

data class FilmStudioUiState(
    val initialized: Boolean = false,
    val subRoute: FilmStudioSubRoute = FilmStudioSubRoute.CONNECTION,
    val connection: ProviderConnection? = null,
    val showConnectionSheet: Boolean = false,
    val websiteUrlInput: String = "",
    val apiKeyInput: String = "",
    val proxyUrlInput: String = "",
    val isScanning: Boolean = false,
    val scanStages: List<ScanStageState> = defaultScanStages(),
    val scanError: String? = null,
    val models: List<FilmStudioModel> = emptyList(),
    val selectedModelId: String? = null,
    val generationMode: String = "TEXT_TO_VIDEO",
    val referenceImages: List<FilmStudioImageItem> = emptyList(),
    val firstFrame: FilmStudioImageItem? = null,
    val lastFrame: FilmStudioImageItem? = null,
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
) {
    val selectedModel: FilmStudioModel?
        get() = models.firstOrNull { it.id == selectedModelId } ?: models.firstOrNull()
}

fun defaultScanStages(): List<ScanStageState> = listOf(
    ScanStageState(1, "Validating Website URL"),
    ScanStageState(2, "Connecting to Provider"),
    ScanStageState(3, "Authenticating API Key"),
    ScanStageState(4, "Identifying AI Provider"),
    ScanStageState(5, "Scanning Official API Capabilities"),
    ScanStageState(6, "Discovering Available Video Models"),
    ScanStageState(7, "Checking Model Versions"),
    ScanStageState(8, "Reading Supported Image Upload Limits"),
    ScanStageState(9, "Detecting Video Duration Options"),
    ScanStageState(10, "Detecting Resolution and Quality Options"),
    ScanStageState(11, "Checking Aspect Ratios and FPS"),
    ScanStageState(12, "Verifying Account Access"),
    ScanStageState(13, "Saving Secure Connection"),
    ScanStageState(14, "Loading Film Studio Workspace"),
)
