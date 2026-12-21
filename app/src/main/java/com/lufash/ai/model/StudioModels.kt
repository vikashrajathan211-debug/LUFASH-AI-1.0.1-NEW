package com.lufash.ai.model

import kotlinx.serialization.Serializable

@Serializable
enum class GenerationModeId {
    TEXT_TO_VIDEO,
    IMAGE_TO_VIDEO,
    REFERENCE_TO_VIDEO,
    FIRST_LAST_FRAME,
    CHARACTER_REFERENCE,
}

@Serializable
enum class PerformanceProfileId {
    LOW,
    BALANCED,
    ENHANCED,
}

@Serializable
enum class PipelineStageId {
    CHECKING_DEVICE,
    LOADING_MODEL,
    PREPARING_INPUT,
    RUNNING_INFERENCE,
    GENERATING_FRAMES,
    ENCODING_MP4,
    VERIFYING_OUTPUT,
    SAVING_VIDEO,
}

data class PipelineStageMeta(
    val id: PipelineStageId,
    val order: Int,
    val label: String,
)

data class GenerationModeMeta(
    val id: GenerationModeId,
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val badge: String,
    val supportsFirstFrame: Boolean,
    val requiresFirstFrame: Boolean,
    val supportsLastFrame: Boolean,
    val requiresLastFrame: Boolean,
    val supportsReferenceImages: Boolean,
    val requiresReferenceImages: Boolean,
)

@Serializable
enum class VideoAspectRatio(val label: String) {
    RATIO_16_9("16:9"),
    RATIO_9_16("9:16"),
    RATIO_1_1("1:1"),
}

@Serializable
enum class VideoResolution(val label: String) {
    RES_480P("480p"),
    RES_720P("720p"),
    RES_1080P("1080p"),
    RES_4K("4k"),
}

@Serializable
enum class VideoQuality {
    STANDARD,
    CINEMATIC,
    ULTRA,
}

@Serializable
enum class JobStatus {
    WAITING,
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Serializable
enum class ReferenceRole {
    CHARACTER,
    ASSET,
    STYLE,
}

data class ReferenceImageItem(
    val id: String,
    val uriString: String,
    val name: String,
    val role: ReferenceRole,
)

data class ModeDraftState(
    val prompt: String = "",
    val negativePrompt: String = "",
    val firstFrameUri: String? = null,
    val firstFrameName: String? = null,
    val lastFrameUri: String? = null,
    val lastFrameName: String? = null,
    val referenceImages: List<ReferenceImageItem> = emptyList(),
)

data class CinemaModeConfig(
    val enabled: Boolean = false,
    val lensId: String = "arri_signature_prime",
    val focalMm: String = "35",
    val cameraId: String = "arri_alexa_35",
    val apertureLook: String = "T2.0 shallow cinematic bokeh",
    val focusBehavior: String = "Locked focus on subject",
    val framingPreset: String = "Wide establishing shot",
)

data class CinemaLensPreset(
    val mm: String,
    val label: String,
    val description: String,
    val fovDegrees: Int,
)

data class CinemaLensGear(
    val id: String,
    val brand: String,
    val model: String,
    val photographedLabel: String,
    val primaryFocalMm: Int,
    val availableFocalLengthsMm: List<Int>,
    val tStopLabel: String,
    val formatLabel: String,
    val drawableRes: Int?,
    val sourceAttribution: String,
    val darkPhotoBackdrop: Boolean = false,
)

data class CinemaCameraGear(
    val id: String,
    val brand: String,
    val model: String,
    val sensorSummary: String,
    val drawableRes: Int?,
    val sourceAttribution: String,
    val darkPhotoBackdrop: Boolean = false,
)

data class VerifiedVideoModelSpec(
    val id: String,
    val provider: String,
    val displayName: String,
    val shortName: String,
    val description: String,
    val supportedModes: List<GenerationModeId>,
    val supportedDurations: List<Int>,
    val defaultDuration: Int,
    val supportedResolutions: List<VideoResolution>,
    val supportedAspectRatios: List<VideoAspectRatio>,
    val fps: Int,
    val isOnDevice: Boolean,
    val disabledInCurrentPhase: Boolean = false,
    val limitations: List<String>,
)

data class PerformanceProfileSpec(
    val id: PerformanceProfileId,
    val label: String,
    val shortNote: String,
    val recommendedMinRamBytes: Long,
    val targetResolution: VideoResolution,
    val targetDurationSeconds: Int,
    val detail: String,
)

@Serializable
data class GenerationCheckpoint(
    val id: String,
    val mode: GenerationModeId,
    val prompt: String,
    val negativePrompt: String,
    val durationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val profile: PerformanceProfileId,
    val modelId: String,
    val longGenerationMode: Boolean,
    val lastStage: PipelineStageId,
    val status: String,
    val reason: String,
    val savedAtMillis: Long,
)

@Serializable
data class VideoCreation(
    val id: String,
    val userId: String,
    val title: String,
    val prompt: String,
    val negativePrompt: String = "",
    val mode: GenerationModeId,
    val durationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val quality: VideoQuality = VideoQuality.STANDARD,
    val engineName: String,
    val videoUrl: String,
    val localFileName: String = "",
    val thumbnailUrl: String = "",
    val cameraMovement: String = "",
    val lightingStyle: String = "",
    val verifiedDurationSeconds: Double? = null,
    val verifiedDurationMatches: Boolean? = null,
    val verifiedWidth: Int? = null,
    val verifiedHeight: Int? = null,
    val verifiedFps: Double? = null,
    val verifiedHasAudio: Boolean? = null,
    val qualityWarnings: List<String> = emptyList(),
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class VideoGenerationJob(
    val id: String,
    val userId: String,
    val mode: GenerationModeId,
    val prompt: String,
    val durationSeconds: Int,
    val aspectRatio: VideoAspectRatio,
    val resolution: VideoResolution,
    val quality: VideoQuality = VideoQuality.STANDARD,
    val engineName: String,
    val status: JobStatus,
    val stage: String = "",
    val progress: Int = 0,
    val progressPercent: Double? = null,
    val operationName: String = "",
    val videoUrl: String = "",
    val errorMessage: String = "",
    val createdAt: String,
    val updatedAt: String,
)

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(
        val jobId: String,
        val statusMessage: String,
        val operationName: String,
        val stage: String,
        val stageId: PipelineStageId,
        val progressPercent: Double?,
        val estimatedRemainingSeconds: Int?,
        val startedAtMillis: Long,
        val connectionWarning: String?,
    ) : GenerationUiState
    data class ConfigRequired(
        val engineName: String,
        val title: String,
        val guidance: String,
        val blockedStageId: PipelineStageId,
        val checkpointSaved: Boolean,
    ) : GenerationUiState
    data class Error(val message: String, val jobId: String? = null) : GenerationUiState
}

data class CountryDialCode(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val minDigits: Int,
    val maxDigits: Int,
)

data class LocalVideoModelSpec(
    val id: String,
    val displayName: String,
    val family: String,
    val architecture: String,
    val format: String,
    val description: String,
    val license: String,
    val sizeBytes: Long,
    val minRamBytes: Long,
    val minFreeStorageBytes: Long,
    val requires64Bit: Boolean,
    val requiresVulkan: Boolean,
    val supportedModes: List<GenerationModeId>,
    val supportedDurations: List<Int>,
    val supportedResolutions: List<VideoResolution>,
    val supportsFirstLastFrame: Boolean,
    val supportsCharacterReference: Boolean,
    val recommendedRuntime: String,
    val cpuCompatibilityNote: String,
    val gpuCompatibilityNote: String,
    val targetOutputHint: String,
    val isBuiltIn: Boolean,
    val supportedExtensions: List<String>,
    val runtimeNote: String,
)

@Serializable
data class InstalledLocalModelRecord(
    val modelId: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256: String,
    val sourceLabel: String,
    val runtimeVerified: Boolean,
    val installedAtMillis: Long,
)

enum class CompatibilityStatus {
    COMPATIBLE,
    LIMITED,
    UNSUPPORTED,
}

enum class CompatibilityVerdict {
    COMPATIBLE,
    PARTIALLY_COMPATIBLE,
    EXPERIMENTAL_MODE,
    NOT_COMPATIBLE,
}

data class ThermalBatterySnapshot(
    val batteryApiSupported: Boolean,
    val batteryLevelPercent: Int?,
    val isCharging: Boolean?,
    val thermalApiSupported: Boolean,
    val thermalStateLabel: String,
    val warning: String?,
)

data class LocalRuntimeEvaluation(
    val id: String,
    val label: String,
    val category: String,
    val status: CompatibilityStatus,
    val summary: String,
    val note: String,
)

data class LocalVideoVerificationResult(
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val playable: Boolean,
    val width: Int?,
    val height: Int?,
    val durationSeconds: Double?,
    val expectedDurationSeconds: Int?,
    val durationMatches: Boolean?,
    val frameRate: Double?,
    val hasAudio: Boolean?,
    val warnings: List<String>,
    val error: String?,
)

data class CompatibilitySectionResult(
    val title: String,
    val status: CompatibilityStatus,
    val summary: String,
    val detail: String,
)

data class VideoCodecSupport(
    val label: String,
    val mime: String,
    val isSupported: Boolean,
    val isHardwareAccelerated: Boolean,
)

data class DeviceCompatibilityReport(
    val scannedAtMillis: Long,
    val overallCompatibility: CompatibilitySectionResult,
    val deviceDetected: CompatibilitySectionResult,
    val platformCompatibility: CompatibilitySectionResult,
    val screenCompatibility: CompatibilitySectionResult,
    val memoryStatus: CompatibilitySectionResult,
    val graphicsCompatibility: CompatibilitySectionResult,
    val videoPlaybackCompatibility: CompatibilitySectionResult,
    val storageStatus: CompatibilitySectionResult,
    val thermalBattery: ThermalBatterySnapshot,
    val runtimeEvaluations: List<LocalRuntimeEvaluation>,
    val codecs: List<VideoCodecSupport>,
    val networkLabel: String,
    val screenClassLabel: String,
    val adaptationsApplied: List<String>,
    val limitations: List<String>,
    val deviceModel: String,
    val osVersion: String,
    val cpuCores: Int,
    val totalRamBytes: Long?,
    val availableStorageBytes: Long?,
    val totalStorageBytes: Long?,
    val vulkanSupported: Boolean,
    val is64Bit: Boolean,
    val safeAiBudgetBytes: Long,
    val recommendedProfile: PerformanceProfileId,
    val verdict: CompatibilityVerdict,
    val verdictLabel: String,
    val compatibilityMessage: String,
)
