package com.lufash.ai.auth

/**
 * Ordered nodes for the Lufash AI Google Authentication Workflow.
 * Tracks every step transparently without exposing tokens, passwords, or PII.
 */
enum class AuthWorkflowStep(val label: String) {
    WELCOME_READY("Ready to sign in"),
    CONFIG_VALIDATING("Validating Google configuration…"),
    LAUNCHING_GOOGLE_PICKER("Opening Google Sign-In…"),
    VERIFYING_GOOGLE_TOKEN("Verifying Google authentication token…"),
    SYNCING_BACKEND_PROFILE("Loading or creating cloud profile…"),
    ESTABLISHING_SESSION("Establishing secure session…"),
    CHECK_GUEST_MIGRATION("Checking local guest history…"),
    AUTHENTICATED_DASHBOARD("Signed in with Google"),
    GUEST_DASHBOARD("Guest session active"),
    LOGGING_OUT("Signing out safely…"),
    ERROR("Authentication failed"),
}

enum class AuthWorkflowErrorType(val title: String) {
    CANCELLED("Sign-In Cancelled"),
    INVALID_CONFIGURATION("Invalid Configuration"),
    NETWORK_ERROR("Network Error"),
    UNAUTHORIZED_DOMAIN("Unauthorized Domain"),
    INVALID_OAUTH_CLIENT("Invalid OAuth Client"),
    EXPIRED_SESSION("Expired Session"),
    TOKEN_VERIFICATION_FAILED("Token Verification Failed"),
}

data class AuthWorkflowError(
    val type: AuthWorkflowErrorType,
    val userMessage: String,
    val failedStep: AuthWorkflowStep,
)

enum class AuthSessionMode {
    NONE,
    GUEST,
    GOOGLE,
}

data class AuthConfigSnapshot(
    val projectId: String,
    val googleAppId: String,
    val defaultWebClientId: String,
    val firestoreDatabaseId: String,
    val packageName: String,
)

data class AuthConfigValidationResult(
    val isValid: Boolean,
    val issues: List<String>,
    val summary: String,
)

data class VerifiedAuthAccount(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?,
    val idTokenVerified: Boolean,
)

data class AuthWorkflowState(
    val step: AuthWorkflowStep = AuthWorkflowStep.WELCOME_READY,
    val sessionMode: AuthSessionMode = AuthSessionMode.NONE,
    val configValidation: AuthConfigValidationResult? = null,
    val account: VerifiedAuthAccount? = null,
    val isLoading: Boolean = false,
    val error: AuthWorkflowError? = null,
    val pendingGuestMigrationCount: Int = 0,
    val isMigratingGuestHistory: Boolean = false,
    val stepAuditLog: List<String> = listOf(AuthWorkflowStep.WELCOME_READY.name),
)

sealed interface WorkflowGatewayResult<out T> {
    data class Success<T>(val data: T) : WorkflowGatewayResult<T>
    data class Failure(val type: AuthWorkflowErrorType, val message: String) : WorkflowGatewayResult<Nothing>
}
