package com.lufash.ai.filmstudio.model

import kotlinx.serialization.Serializable

/**
 * Availability state of a Lufash AI model family entry when resolved against
 * live models actually returned by the connected external provider (e.g. VidoGrid).
 */
@Serializable
enum class ModelAvailabilityState(val label: String) {
    AVAILABLE_VERIFIED("Available"),
    UNAVAILABLE_ON_PROVIDER("Unavailable"),
    NOT_VERIFIED("Not Verified"),
    IMAGE_ONLY_NOT_VIDEO("Image-Only"),
    UPGRADE_REQUIRED("Upgrade Required"),
}

/**
 * Logical model family definition used by the dynamic Model Recognition Engine.
 * Never confuses a family with an exact version and never substitutes a different model.
 */
@Serializable
data class RegisteredModelFamily(
    val key: String,
    val displayName: String,
    val exactVersionLabel: String,
    val familyGroup: String,
    val isImageOnlyByDefault: Boolean = false,
    val matchTokens: List<String> = emptyList(),
    val excludedTokens: List<String> = emptyList(),
    val availability: ModelAvailabilityState = ModelAvailabilityState.UNAVAILABLE_ON_PROVIDER,
    val matchedProviderModelId: String = "",
    val matchedProviderModelName: String = "",
    val statusNote: String = "",
)

/**
 * Persisted observed duration record for a specific model ID/version.
 * Used exclusively for clearly-labelled historical approximate estimates — never fabricated.
 */
@Serializable
data class ModelTimingRecord(
    val modelId: String,
    val modelVersion: String = "",
    val sampleCount: Int = 0,
    val averageDurationSeconds: Int = 0,
    val minDurationSeconds: Int = 0,
    val maxDurationSeconds: Int = 0,
    val lastCompletedAtMillis: Long = 0L,
)

@Serializable
enum class GenerationErrorCategory(val label: String, val isRetryable: Boolean) {
    INVALID_CREDENTIALS("Invalid Credentials", false),
    MISSING_PERMISSIONS("Missing Permissions", false),
    ACCESS_DENIED("Website Access Denied", false),
    RATE_LIMITED("API Rate Limit Reached", true),
    MODEL_UNAVAILABLE("Model Unavailable", false),
    UNSUPPORTED_IMAGE_FORMAT("Unsupported Image Format", false),
    UPLOAD_FAILURE("Image Upload Failure", true),
    NETWORK_INTERRUPTION("Connection Interrupted", true),
    TIMEOUT("Generation Timeout", true),
    VIDEO_RETRIEVAL_FAILED("Video Retrieval Failed", true),
    VIDEO_URL_EXPIRED("Video Link Expired", false),
    SERVER_ERROR("Provider Server Error", true),
    UNKNOWN("Generation Error", false),
}

data class StructuredGenerationError(
    val category: GenerationErrorCategory,
    val message: String,
    val errorCode: String = "",
    val retryable: Boolean = category.isRetryable,
    val sessionExpired: Boolean = category == GenerationErrorCategory.INVALID_CREDENTIALS,
)
