package com.lufash.ai.filmstudio.model

import kotlinx.serialization.Serializable

/**
 * Exact 5-tier feature classification for Universal Website Recognition & Reconstruction.
 */
@Serializable
enum class FeatureClassification(val label: String) {
    FULLY_INTEGRATABLE("Natively Integrated"),
    BROWSER_WORKSPACE_ONLY("No Authorized Native API"),
    PARTIALLY_SUPPORTED("Partially Supported"),
    UNSUPPORTED("Unsupported"),
    AUTHENTICATION_REQUIRED("Authorization Required"),
}

@Serializable
enum class FeatureUiType(val label: String) {
    PROMPT_VIDEO_STUDIO("Prompt & Video Controls"),
    IMAGE_GENERATOR("Image Generator"),
    MEDIA_UPLOAD_PANEL("Gallery & Reference Upload"),
    KEYFRAME_PANEL("First & Last Frame"),
    MODEL_SELECTOR("Dynamic Model Selector"),
    SETTINGS_PANEL("Generation Settings"),
    PROJECT_LIBRARY("Projects & Downloads"),
    DOCS_VIEWER("Documentation"),
    BROWSER_WORKSPACE("Web-Only (No Native API)"),
}

@Serializable
data class FeatureRegistryEntry(
    val id: String,
    val name: String,
    val description: String,
    val uiType: FeatureUiType,
    val requiredInputs: List<String> = emptyList(),
    val availableOptions: List<String> = emptyList(),
    val outputType: String = "Web / Media",
    val dependencies: List<String> = emptyList(),
    val authRequired: Boolean = true,
    val executionMethod: WebsiteIntegrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
    val classification: FeatureClassification = FeatureClassification.AUTHENTICATION_REQUIRED,
    val integrationStatus: String = "Pending Verification",
    val sourcePageUrl: String = "",
    val isExecutionVerified: Boolean = false,
)

@Serializable
data class UniversalWebsiteProfile(
    val platformType: String = "Standard HTTPS Web App",
    val appCategory: String = "Web Platform",
    val pagesAnalyzedCount: Int = 0,
    val analyzedPageUrls: List<String> = emptyList(),
    val featureRegistry: List<FeatureRegistryEntry> = emptyList(),
    val integrationErrors: List<String> = emptyList(),
) {
    val fullyIntegratedCount: Int
        get() = featureRegistry.count { it.classification == FeatureClassification.FULLY_INTEGRATABLE }

    val browserOnlyCount: Int
        get() = featureRegistry.count { it.classification == FeatureClassification.BROWSER_WORKSPACE_ONLY }

    val partiallySupportedCount: Int
        get() = featureRegistry.count { it.classification == FeatureClassification.PARTIALLY_SUPPORTED }

    val unsupportedCount: Int
        get() = featureRegistry.count { it.classification == FeatureClassification.UNSUPPORTED }

    val authRequiredCount: Int
        get() = featureRegistry.count { it.classification == FeatureClassification.AUTHENTICATION_REQUIRED }
}

/**
 * Exact real-time lifecycle stages for live video generation jobs.
 * Never fakes percentage progress — only displays percentages reported by the connected service.
 */
@Serializable
enum class LiveGenerationStage(val label: String) {
    GENERATION_STARTED("Generation Started"),
    REQUEST_SUBMITTED("Request Submitted"),
    REQUEST_ACCEPTED("Request Accepted"),
    QUEUED("Waiting in Queue"),
    PROCESSING_STARTED("Processing Started"),
    RENDERING("Video Rendering"),
    FINALIZING("Finalizing Video"),
    COMPLETED("Video Completed"),
    FAILED("Video Generation Failed"),
    CANCEL_REQUESTED("Cancellation Requested"),
    CANCEL_UNAVAILABLE("Cancellation Unavailable"),
    CANCEL_FAILED("Cancellation Failed"),
    CANCELLED("Cancelled (Confirmed)"),
}

@Serializable
data class LiveJobResourceInfo(
    val processingEngine: String = "",
    val renderingStatus: String = "",
    val computeInfo: String = "", // Only populated if actually reported by the connected service
    val queuePosition: Int? = null,
    val queueName: String = "",
) {
    val hasAnyInfo: Boolean
        get() = processingEngine.isNotBlank() ||
            renderingStatus.isNotBlank() ||
            computeInfo.isNotBlank() ||
            queuePosition != null ||
            queueName.isNotBlank()
}

/**
 * Independent live generation job with its own timer, progress, cancellation, and error state.
 * Persists across screen navigation without resetting timers or mixing jobs.
 */
@Serializable
data class LiveProcessingJob(
    val localId: String,
    val remoteJobId: String = "",
    val providerName: String,
    val providerType: ProviderType,
    val modelId: String,
    val modelName: String,
    val prompt: String,
    val stage: LiveGenerationStage = LiveGenerationStage.GENERATION_STARTED,
    val stageDetail: String = "",
    val reportedProgressPercent: Int? = null, // null when service does not report a percentage
    val estimatedRemainingSeconds: Int? = null, // null when service does not provide ETA
    val startedAtMillis: Long = System.currentTimeMillis(),
    val queueEnteredAtMillis: Long? = null,
    val processingStartedAtMillis: Long? = null,
    val completedAtMillis: Long? = null,
    val cancelRequested: Boolean = false,
    val cancelSupported: Boolean = true,
    val cancelStatusMessage: String = "",
    val networkInterrupted: Boolean = false,
    val sessionExpired: Boolean = false,
    val videoUrl: String = "",
    val errorMessage: String = "",
    val resourceInfo: LiveJobResourceInfo = LiveJobResourceInfo(),
    val referenceImageUris: List<String> = emptyList(),
    val firstFrameUri: String? = null,
    val lastFrameUri: String? = null,
) {
    val isTerminal: Boolean
        get() = stage == LiveGenerationStage.COMPLETED ||
            stage == LiveGenerationStage.FAILED ||
            stage == LiveGenerationStage.CANCELLED

    val isActive: Boolean
        get() = !isTerminal
}

data class LiveScanState(
    val isScanning: Boolean = false,
    val startedAtMillis: Long = 0L,
    val completedAtMillis: Long = 0L,
    val pagesAnalyzedCount: Int = 0,
    val modulesDiscoveredCount: Int = 0,
    val modelsDiscoveredCount: Int = 0,
    val featuresRecreatedCount: Int = 0,
    val unsupportedFeaturesCount: Int = 0,
    val scanErrorCount: Int = 0,
    val currentStageLabel: String = "",
    val cancelRequested: Boolean = false,
)
