package com.lufash.ai.photostudio.model

import kotlinx.serialization.Serializable

enum class PhotoCompatibilityProfile(
    val label: String,
    val summary: String,
    val maxNativeResolution: Int,
) {
    LOW(
        label = "LOW",
        summary = "Reduced settings & compact INT8 weights for devices under 5 GB RAM",
        maxNativeResolution = 512,
    ),
    BALANCED(
        label = "BALANCED",
        summary = "Optimized local settings for moderate RAM (5–7.5 GB)",
        maxNativeResolution = 512,
    ),
    HIGH(
        label = "HIGH",
        summary = "Full native quality settings for high-memory devices (8 GB+ RAM)",
        maxNativeResolution = 768,
    ),
}

enum class PhotoStudioTab(val label: String) {
    CREATE("Create"),
    MODELS("Models"),
    EDIT("Edit"),
    CHARACTERS("Characters"),
    GALLERY("Gallery"),
}

enum class PhotoGenerationMode(val label: String) {
    TEXT_TO_IMAGE("Text to Image"),
    IMAGE_TO_IMAGE("Image to Image"),
}

enum class PhotoSchedulerType(val label: String) {
    LCM("LCM (Fast 4–8 steps)"),
    EULER("Euler Discrete"),
    DDIM("DDIM"),
}

enum class PhotoQualityPreset(
    val label: String,
    val description: String,
    val stepMultiplier: Float,
    val applyLocalSharpen: Boolean,
) {
    DRAFT("Balanced", "Faster local sampling", 0.75f, false),
    HIGH("High Quality", "Recommended detail & texture pass", 1.0f, true),
    ULTRA("Fine Detail", "Higher steps + local unsharp polish (slower)", 1.35f, true),
}

enum class PhotoAspectRatio(
    val label: String,
    val baseWidth: Int,
    val baseHeight: Int,
) {
    SQUARE("1:1", 512, 512),
    PORTRAIT("3:4", 384, 512),
    LANDSCAPE("4:3", 512, 384),
    WIDE("16:9", 512, 288),
    TALL("9:16", 288, 512),
}

enum class PhotoResolutionOption(
    val label: String,
    val maxSide: Int,
    val minRecommendedRamGb: Double,
    val requiresLocalUpscaleFrom512: Boolean,
) {
    R512("512 × 512", 512, 3.5, false),
    R768("768 × 768", 768, 6.0, true),
    R1024("1024 × 1024", 1024, 6.0, true),
}

enum class ModelInstallStatus(val label: String) {
    NOT_INSTALLED("Not Installed"),
    INSPECTING("Checking Files…"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    VERIFYING("Verifying SHA-256"),
    INSTALLED("Installed"),
    UPDATE_AVAILABLE("Update Available"),
    CORRUPTED("Integrity Error"),
    ERROR("Download Error"),
}

enum class PhotoGenerationStage(val index: Int, val label: String) {
    VALIDATE_PROMPT(1, "Validating prompt & safety checks"),
    LOAD_MODEL(2, "Opening local model package"),
    LOAD_COMPONENTS(3, "Loading ONNX text encoder, UNet & VAE"),
    PREPARE_EMBEDDINGS(4, "Tokenizing & encoding prompt embeddings"),
    INIT_PARAMETERS(5, "Initializing scheduler & seeded latents"),
    RUN_INFERENCE(6, "Running local diffusion denoising steps"),
    DECODE_IMAGE(7, "Decoding latents via local VAE"),
    ENHANCE_OUTPUT(8, "Applying optional local upscale & polish"),
    SAVE_OUTPUT(9, "Saving PNG to local Photo Studio library"),
    DISPLAY_RESULT(10, "Ready"),
}

@Serializable
data class PhotoModelFileRecord(
    val relativePath: String,
    val sizeBytes: Long = 0L,
    val expectedSha256: String = "",
    val downloadedBytes: Long = 0L,
    val verified: Boolean = false,
    val downloadUrl: String = "",
)

@Serializable
data class InstalledPhotoModelManifest(
    val modelId: String,
    val repoId: String,
    val revision: String = "main",
    val commitSha: String = "",
    val installedAtMillis: Long = 0L,
    val totalSizeBytes: Long = 0L,
    val files: List<PhotoModelFileRecord> = emptyList(),
    val hasVaeEncoder: Boolean = false,
    val hasTokenizer: Boolean = false,
    val hasTextEncoder: Boolean = false,
    val hasUnet: Boolean = false,
    val hasVaeDecoder: Boolean = false,
    val customLocalFolder: Boolean = false,
) {
    val isRunnableForTextToImage: Boolean
        get() = hasTokenizer && hasTextEncoder && hasUnet && hasVaeDecoder

    val isRunnableForImageToImage: Boolean
        get() = isRunnableForTextToImage && hasVaeEncoder
}

data class PhotoModelCatalogEntry(
    val id: String,
    val repoId: String,
    val name: String,
    val shortTag: String,
    val description: String,
    val architecture: String,
    val licenseName: String,
    val licenseNote: String,
    val approximateSizeLabel: String,
    val approximateSizeBytes: Long,
    val minRamGb: Double,
    val recommendedProfile: PhotoCompatibilityProfile,
    val defaultScheduler: PhotoSchedulerType,
    val minSteps: Int,
    val defaultSteps: Int,
    val maxSteps: Int,
    val minGuidanceScale: Float,
    val defaultGuidanceScale: Float,
    val maxGuidanceScale: Float,
    val supportsNegativePrompt: Boolean,
    val supportsGuidanceScale: Boolean,
    val nativeMaxResolution: Int,
    val expectsImageToImageComponent: Boolean,
    val officialUrl: String,
    val isCustomImport: Boolean = false,
)

data class PhotoModelRuntimeState(
    val entry: PhotoModelCatalogEntry,
    val status: ModelInstallStatus = ModelInstallStatus.NOT_INSTALLED,
    val manifest: InstalledPhotoModelManifest? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val currentFileName: String = "",
    val speedBytesPerSec: Long = 0L,
    val statusMessage: String = "",
    val latestRemoteCommitSha: String = "",
    val isCompatibleWithDevice: Boolean = true,
    val compatibilityReason: String = "",
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DevicePhotoCapabilityReport(
    val deviceModel: String = "Android Device",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val cpuCores: Int = 0,
    val abis: List<String> = emptyList(),
    val is64Bit: Boolean = false,
    val totalRamBytes: Long = 0L,
    val availableRamBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val availableStorageBytes: Long = 0L,
    val vulkanSupported: Boolean = false,
    val nnapiAvailable: Boolean = false,
    val preferredExecutionProvider: String = "CPU (XNNPACK)",
    val thermalStateLabel: String = "Unknown",
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val profile: PhotoCompatibilityProfile = PhotoCompatibilityProfile.LOW,
    val maxRecommendedResolution: Int = 512,
    val warnings: List<String> = emptyList(),
    val scannedAtMillis: Long = 0L,
) {
    val totalRamGb: Double get() = totalRamBytes / (1024.0 * 1024.0 * 1024.0)
    val availableRamGb: Double get() = availableRamBytes / (1024.0 * 1024.0 * 1024.0)
    val availableStorageGb: Double get() = availableStorageBytes / (1024.0 * 1024.0 * 1024.0)
}

data class PhotoGenerationRequest(
    val prompt: String,
    val preparedPrompt: String,
    val negativePrompt: String = "",
    val mode: PhotoGenerationMode = PhotoGenerationMode.TEXT_TO_IMAGE,
    val modelId: String,
    val scheduler: PhotoSchedulerType = PhotoSchedulerType.LCM,
    val width: Int = 512,
    val height: Int = 512,
    val targetOutputWidth: Int = 512,
    val targetOutputHeight: Int = 512,
    val steps: Int = 6,
    val guidanceScale: Float = 1.5f,
    val seed: Long = -1L,
    val imageCount: Int = 1,
    val strength: Float = 0.65f,
    val applyLocalUpscaleAndSharpen: Boolean = true,
    val useNnapiIfSupported: Boolean = true,
    val referenceImageUri: String? = null,
    val characterReferenceId: String? = null,
)

@Serializable
data class PhotoGalleryItem(
    val id: String,
    val title: String,
    val filePath: String,
    val prompt: String,
    val preparedPrompt: String = "",
    val negativePrompt: String = "",
    val modelId: String,
    val modelName: String,
    val mode: String = PhotoGenerationMode.TEXT_TO_IMAGE.name,
    val width: Int,
    val height: Int,
    val steps: Int,
    val guidanceScale: Float,
    val strength: Float = 0.65f,
    val seed: Long,
    val generationDurationMs: Long = 0L,
    val executionProvider: String = "CPU",
    val enhancedLocally: Boolean = false,
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = 0L,
    val characterReferenceId: String? = null,
)

@Serializable
data class CharacterReference(
    val id: String,
    val name: String,
    val description: String = "",
    val imagePaths: List<String> = emptyList(),
    val defaultStrength: Float = 0.55f,
    val createdAtMillis: Long = 0L,
)

sealed interface PhotoGenerationStatus {
    data object Idle : PhotoGenerationStatus

    data class Running(
        val stage: PhotoGenerationStage,
        val detail: String,
        val currentStep: Int = 0,
        val totalSteps: Int = 0,
        val currentImageIndex: Int = 1,
        val totalImages: Int = 1,
        val isApproximate: Boolean = true,
        val elapsedMs: Long = 0L,
        val memoryWarning: String? = null,
    ) : PhotoGenerationStatus {
        val fraction: Float
            get() = when {
                stage == PhotoGenerationStage.RUN_INFERENCE && totalSteps > 0 -> {
                    val stepFrac = currentStep.toFloat() / totalSteps.toFloat()
                    (0.18f + stepFrac * 0.68f).coerceIn(0.18f, 0.86f)
                }
                else -> (stage.index.toFloat() / 10f).coerceIn(0.05f, 1f)
            }
    }

    data class Completed(
        val items: List<PhotoGalleryItem>,
        val totalDurationMs: Long,
        val executionProvider: String,
    ) : PhotoGenerationStatus

    data object Cancelled : PhotoGenerationStatus

    data class Error(
        val message: String,
        val isModelMissing: Boolean = false,
        val isMemoryIssue: Boolean = false,
    ) : PhotoGenerationStatus
}
