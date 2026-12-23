package com.lufash.ai.filmstudio.model

import kotlinx.serialization.Serializable

@Serializable
enum class WebsiteIntegrationMethod(val label: String) {
    NATIVE_OFFICIAL_API("Authorized Native API"),
    AUTHORIZED_BACKEND_PROXY("Authorized Backend Proxy"),
    NO_AUTHORIZED_API("No Authorized Native API"),
}

@Serializable
enum class NativeIntegrationPhase(val label: String) {
    IDLE("Not Connected"),
    ANALYZING("Deep Analysis Running"),
    ANALYSIS_COMPLETE("Analysis Complete"),
    AUTHENTICATION_COMPLETE("Authentication Complete"),
    MODELS_DISCOVERED("Models Discovered"),
    NATIVE_INTEGRATION_COMPLETE("Native Integration Complete"),
    PARTIALLY_INTEGRATED("Partially Integrated"),
    API_INTEGRATION_REQUIRED("Authorized API Required"),
    CONNECTION_FAILED("Connection Failed"),
}

@Serializable
enum class WebsiteAuthVerificationState(val label: String) {
    UNVERIFIED_LOGIN_REQUIRED("Authorization Required"),
    PUBLIC_SCAN_ONLY("Public Analysis Only — API Auth Needed"),
    SESSION_AUTHORIZED("Authorized API Connected"),
    BLOCKED_BY_SITE("Automated Scanning Blocked"),
    AUTH_EXPIRED("Authentication Expired"),
}

@Serializable
enum class FeatureSupportStatus(val label: String) {
    VERIFIED_SUPPORTED("Verified"),
    REQUIRES_LOGIN_SESSION("Needs Sign-In"),
    NOT_DETECTED("Not Exposed Publicly"),
    UNSUPPORTED("Unsupported"),
}

@Serializable
enum class WebsiteFeatureCategory(val label: String) {
    VIDEO_GENERATION("Video Generation"),
    IMAGE_GENERATION("Image Generation"),
    REFERENCE_UPLOAD("Reference Images"),
    KEYFRAMES("First & Last Frame"),
    PROMPT_CONTROLS("Prompt & Settings"),
    MODELS("AI Models"),
    PROJECTS_HISTORY("Projects & Downloads"),
    ACCOUNT("Account & Dashboard"),
}

@Serializable
enum class WebsiteScanErrorType(val title: String) {
    NO_INTERNET("No Internet Connection"),
    WEBSITE_UNAVAILABLE("Website Unavailable"),
    INVALID_URL("Invalid Website URL"),
    UNSUPPORTED_WEBSITE("Unsupported Website"),
    LOGIN_REQUIRED("Login Required"),
    INVALID_USERNAME("Invalid Website Username"),
    AUTH_EXPIRED("Authentication Expired"),
    SCANNING_BLOCKED("Website Blocks Scanning"),
    UNSUPPORTED_FEATURE("Unsupported Feature"),
    UPLOAD_FAILURE("Upload Failure"),
    GENERATION_FAILURE("Generation Failure"),
    SERVER_TIMEOUT("Server Timeout"),
}

@Serializable
data class DetectedWebsiteFeature(
    val id: String,
    val title: String,
    val category: WebsiteFeatureCategory,
    val status: FeatureSupportStatus,
    val detail: String,
    val integrationMethod: WebsiteIntegrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
)

@Serializable
data class WebsiteModelCapability(
    val id: String,
    val name: String,
    val version: String = "",
    val isVerifiedFromPublicSpec: Boolean = false,
    val featureInfoAvailable: Boolean = true,
    val inspectionLimitation: String = "",
    val maxReferenceImages: Int? = null,
    val supportedImageFormats: List<String> = emptyList(),
    val maxFileSizeMb: Int? = null,
    val supportedDurationsSeconds: List<Int> = emptyList(),
    val supportedResolutions: List<String> = emptyList(),
    val supportedAspectRatios: List<String> = emptyList(),
    val supportsFirstFrame: Boolean? = null,
    val supportsLastFrame: Boolean? = null,
    val supportsImageToVideo: Boolean? = null,
    val supportsTextToVideo: Boolean? = null,
    val supportsNegativePrompt: Boolean? = null,
    val supportsSeed: Boolean? = null,
    val notes: String = "",
)

@Serializable
data class WebsiteScanDiff(
    val comparedAgainstMillis: Long,
    val addedFeatures: List<String> = emptyList(),
    val removedFeatures: List<String> = emptyList(),
    val changedFeatures: List<String> = emptyList(),
    val addedModels: List<String> = emptyList(),
    val removedModels: List<String> = emptyList(),
    val referenceLimitChanged: String? = null,
) {
    val hasChanges: Boolean
        get() = addedFeatures.isNotEmpty() ||
            removedFeatures.isNotEmpty() ||
            changedFeatures.isNotEmpty() ||
            addedModels.isNotEmpty() ||
            removedModels.isNotEmpty() ||
            !referenceLimitChanged.isNullOrBlank()
}

@Serializable
data class ModelCatalogDiff(
    val comparedAgainstMillis: Long,
    val addedModels: List<String> = emptyList(),
    val removedModels: List<String> = emptyList(),
    val changedModels: List<String> = emptyList(),
) {
    val hasChanges: Boolean
        get() = addedModels.isNotEmpty() || removedModels.isNotEmpty() || changedModels.isNotEmpty()
}

@Serializable
data class WebsiteCompatibilityReport(
    val websiteUrl: String,
    val resolvedUrl: String,
    val host: String,
    val websiteName: String,
    val websiteDescription: String = "",
    val redirectChain: List<String> = emptyList(),
    val httpStatusCode: Int = 0,
    val publicScanAllowed: Boolean = false,
    val embedsInWebViewAllowed: Boolean = true,
    val authRequired: Boolean = true,
    val botProtectionDetected: Boolean = false,
    val integrationMethod: WebsiteIntegrationMethod = WebsiteIntegrationMethod.NO_AUTHORIZED_API,
    val authVerificationState: WebsiteAuthVerificationState = WebsiteAuthVerificationState.UNVERIFIED_LOGIN_REQUIRED,
    val publicPagesFound: List<String> = emptyList(),
    val documentationUrls: List<String> = emptyList(),
    val openApiSpecUrl: String = "",
    val features: List<DetectedWebsiteFeature> = emptyList(),
    val models: List<WebsiteModelCapability> = emptyList(),
    val unsupportedReasons: List<String> = emptyList(),
    val referenceImageLimitSummary: String = "Determined after sign-in on connected website",
    val supportedImageFormats: List<String> = listOf("JPEG", "JPG", "PNG", "WebP"),
    val scanTimestampMillis: Long = System.currentTimeMillis(),
    val scanSummary: String = "",
) {
    val verifiedFeatureCount: Int
        get() = features.count { it.status == FeatureSupportStatus.VERIFIED_SUPPORTED }

    val loginRequiredFeatureCount: Int
        get() = features.count { it.status == FeatureSupportStatus.REQUIRES_LOGIN_SESSION }

    val unsupportedFeatureCount: Int
        get() = features.count { it.status == FeatureSupportStatus.UNSUPPORTED || it.status == FeatureSupportStatus.NOT_DETECTED }
}

@Serializable
enum class ExecutionWorkflowType(val label: String) {
    MCP_OAUTH_2_1("Official MCP + OAuth 2.1 (PKCE)"),
    NONE_AVAILABLE("No Authorized Workflow Detected"),
}

@Serializable
data class DiscoveredExecutionWorkflow(
    val type: ExecutionWorkflowType = ExecutionWorkflowType.NONE_AVAILABLE,
    val resourceUrl: String = "",
    val authorizationServerUrl: String = "",
    val authorizationEndpoint: String = "",
    val tokenEndpoint: String = "",
    val registrationEndpoint: String = "",
    val scopesSupported: List<String> = emptyList(),
    val browserAutomationPermitted: Boolean = false,
    val requiresPaidApiKey: Boolean = false,
    val summary: String = "",
    val missingRequirement: String = "",
) {
    val supportsAuthorizedExecution: Boolean
        get() = type == ExecutionWorkflowType.MCP_OAUTH_2_1 &&
            resourceUrl.isNotBlank() &&
            authorizationEndpoint.isNotBlank() &&
            tokenEndpoint.isNotBlank()
}

@Serializable
enum class VerificationStatus(val label: String) {
    VERIFIED("Verified"),
    NOT_VERIFIED("Not Verified"),
    CONNECTION_FAILED("Connection Failed"),
    PERMISSION_REQUIRED("Permission Required"),
    EXTERNAL_BROWSER_REQUIRED("External Browser Required"),
    PROVIDER_UNAVAILABLE("Provider Unavailable"),
}

@Serializable
data class ReadinessItem(
    val key: String,
    val label: String,
    val status: VerificationStatus,
    val detail: String = "",
)

@Serializable
data class StageVerificationItem(
    val stageNumber: Int,
    val title: String,
    val status: VerificationStatus,
    val detail: String = "",
)

@Serializable
data class SixStageStatus(
    val websiteConnection: StageVerificationItem = StageVerificationItem(1, "Website Connection", VerificationStatus.NOT_VERIFIED, "Not checked yet."),
    val publicInterfaceScanning: StageVerificationItem = StageVerificationItem(2, "Public Interface Scanning", VerificationStatus.NOT_VERIFIED, "Not scanned yet."),
    val modelDiscovery: StageVerificationItem = StageVerificationItem(3, "Model Discovery", VerificationStatus.NOT_VERIFIED, "No models scanned yet."),
    val featureDiscovery: StageVerificationItem = StageVerificationItem(4, "Feature Discovery", VerificationStatus.NOT_VERIFIED, "No features scanned yet."),
    val nativeUiIntegration: StageVerificationItem = StageVerificationItem(5, "Native UI Integration", VerificationStatus.NOT_VERIFIED, "Waiting for scan results."),
    val generationExecution: StageVerificationItem = StageVerificationItem(6, "Generation Execution Availability", VerificationStatus.PROVIDER_UNAVAILABLE, "No authorized native generation mechanism connected."),
) {
    fun asList(): List<StageVerificationItem> = listOf(
        websiteConnection,
        publicInterfaceScanning,
        modelDiscovery,
        featureDiscovery,
        nativeUiIntegration,
        generationExecution,
    )
}

@Serializable
data class ConnectionVerificationSnapshot(
    val internetStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val internetDetail: String = "Not checked yet.",
    val websiteStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val websiteDetail: String = "Not checked yet.",
    val websiteHttpCode: Int = 0,
    val websiteLatencyMs: Long = 0L,
    val externalBrowserStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val externalBrowserDetail: String = "Not checked yet.",
    val intentHandlingStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val intentHandlingDetail: String = "Not checked yet.",
    val documentPickerStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val documentPickerDetail: String = "Not checked yet.",
    val notificationPermissionStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val notificationPermissionDetail: String = "Not checked yet.",
    val signInStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val signInDetail: String = "Sign-in cannot be verified without provider confirmation.",
    val generationConnectivityStatus: VerificationStatus = VerificationStatus.PROVIDER_UNAVAILABLE,
    val generationConnectivityDetail: String = "Separate from website accessibility. No authorized native generation mechanism available.",
    val checkedAtMillis: Long = 0L,
    val isChecking: Boolean = false,
)

@Serializable
data class IntegrationReadinessReport(
    val officialApiSupported: Boolean = false,
    val authorizedEmbeddedSupported: Boolean = false,
    val authorizedSessionSupported: Boolean = false,
    val jobStatusRetrievalSupported: Boolean = false,
    val videoRetrievalSupported: Boolean = false,
    val notificationsSupported: Boolean = false,
    val readinessSummary: String = "",
    val missingCapabilitySummary: String = "",
    val items: List<ReadinessItem> = emptyList(),
)

@Serializable
data class AuthorizedSessionStatus(
    val host: String,
    val resourceUrl: String,
    val accountIdentity: String = "",
    val authMethod: String = "OAuth 2.1 + PKCE",
    val planName: String = "Unknown",
    val remainingCredits: Int? = null,
    val resolutionLimit: String = "",
    val supportsFreeExecution: Boolean? = null,
    val limitationMessage: String = "",
    val toolsDiscovered: List<String> = emptyList(),
    val checkedAtMillis: Long = 0L,
)

@Serializable
data class PendingMcpOAuthSession(
    val state: String,
    val codeVerifier: String,
    val clientId: String,
    val tokenEndpoint: String,
    val resourceUrl: String,
    val host: String,
    val redirectUri: String,
    val accountIdentity: String,
    val createdAtMillis: Long,
)

/**
 * Saved website connection record.
 * IMPORTANT: `username` MUST ALWAYS preserve exact spelling and uppercase/lowercase characters.
 */
@Serializable
data class WebsiteConnectionRecord(
    val websiteUrl: String,
    val resolvedUrl: String,
    val host: String,
    val websiteName: String,
    val username: String, // Exact user-entered identity (never lowercased or altered)
    val integrationMethod: WebsiteIntegrationMethod,
    val authState: WebsiteAuthVerificationState,
    val lastScanMillis: Long,
    val latestReport: WebsiteCompatibilityReport,
    val previousReport: WebsiteCompatibilityReport? = null,
    val lastDiff: WebsiteScanDiff? = null,
    val importedFeatureIds: List<String> = emptyList(),
    val sessionVerifiedAtMillis: Long = 0L,
    val universalProfile: UniversalWebsiteProfile? = null,
    val integrationPhase: NativeIntegrationPhase = NativeIntegrationPhase.ANALYSIS_COMPLETE,
    val modelCatalogDiff: ModelCatalogDiff? = null,
    val discoveredModelCount: Int = 0,
    val executionWorkflow: DiscoveredExecutionWorkflow? = null,
    val readinessReport: IntegrationReadinessReport? = null,
    val sixStageStatus: SixStageStatus? = null,
    val lastScanStatus: String = "Not Scanned",
    val lastSuccessfulScanMillis: Long = 0L,
    val modelDiscoveryStatus: String = "Not Verified",
    val featureDiscoveryStatus: String = "Not Verified",
    val scanLimitation: String = "",
) {
    val isAccountVerified: Boolean
        get() = authState == WebsiteAuthVerificationState.SESSION_AUTHORIZED

    val hasNativeApiIntegration: Boolean
        get() = integrationPhase == NativeIntegrationPhase.NATIVE_INTEGRATION_COMPLETE ||
            integrationPhase == NativeIntegrationPhase.MODELS_DISCOVERED
}

@Serializable
data class ManagedWebsiteEntry(
    val id: String,
    val name: String,
    val url: String,
    val username: String = "",
    val addedAtMillis: Long = System.currentTimeMillis(),
)

