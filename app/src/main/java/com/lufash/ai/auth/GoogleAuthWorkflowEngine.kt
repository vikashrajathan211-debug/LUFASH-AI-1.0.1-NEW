package com.lufash.ai.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Dependency boundary connecting the pure-Kotlin Google Authentication Workflow engine
 * to platform services (Credential Manager, Firebase Auth, Firestore, and LocalStudioStore).
 */
interface AuthWorkflowGateway {
    fun validateConfiguration(): AuthConfigValidationResult
    suspend fun getCachedGoogleAccount(): VerifiedAuthAccount?
    suspend fun launchGoogleSignIn(): WorkflowGatewayResult<VerifiedAuthAccount>
    suspend fun verifyIdToken(account: VerifiedAuthAccount, forceRefresh: Boolean = false): WorkflowGatewayResult<VerifiedAuthAccount>
    suspend fun syncBackendProfile(account: VerifiedAuthAccount): WorkflowGatewayResult<Unit>
    fun persistGoogleSession()
    fun persistGuestSession()
    fun hasActiveGuestSession(): Boolean
    fun getGuestCreationCount(): Int
    fun hasHandledGuestMigration(uid: String): Boolean
    fun markGuestMigrationHandled(uid: String)
    suspend fun migrateGuestHistory(account: VerifiedAuthAccount): WorkflowGatewayResult<Int>
    suspend fun signOutCompletely()
}

/**
 * Orchestrates the complete 13-step Lufash AI Google Authentication Workflow:
 * Welcome -> Config Validation -> Google Picker -> Token Verification ->
 * Backend Profile Sync -> Persistent Session -> Optional Consent-Based Guest Migration ->
 * Dashboard -> Explicit Logout.
 *
 * Strictly forbids turning any error or cancellation into a fake success.
 */
class GoogleAuthWorkflowEngine(
    private val gateway: AuthWorkflowGateway,
) {
    private val _state = MutableStateFlow(AuthWorkflowState())
    val state: StateFlow<AuthWorkflowState> = _state.asStateFlow()

    /**
     * Checks existing persistent Google or Guest session at app startup without forcing logout.
     */
    suspend fun restoreSessionOnStartup(): AuthWorkflowStep {
        val config = gateway.validateConfiguration()
        val cachedGoogle = try {
            gateway.getCachedGoogleAccount()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        if (cachedGoogle != null) {
            val verified = gateway.verifyIdToken(cachedGoogle, forceRefresh = false)
            return when (verified) {
                is WorkflowGatewayResult.Success -> {
                    gateway.persistGoogleSession()
                    val pendingMigration = pendingMigrationCountFor(verified.data.uid)
                    transition(
                        step = if (pendingMigration > 0) AuthWorkflowStep.CHECK_GUEST_MIGRATION else AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
                        sessionMode = AuthSessionMode.GOOGLE,
                        configValidation = config,
                        account = verified.data,
                        isLoading = false,
                        error = null,
                        pendingGuestMigrationCount = pendingMigration,
                    )
                    _state.value.step
                }
                is WorkflowGatewayResult.Failure -> {
                    if (verified.type == AuthWorkflowErrorType.EXPIRED_SESSION ||
                        verified.type == AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED
                    ) {
                        gateway.signOutCompletely()
                        transition(
                            step = AuthWorkflowStep.ERROR,
                            sessionMode = AuthSessionMode.NONE,
                            configValidation = config,
                            account = null,
                            isLoading = false,
                            error = AuthWorkflowError(
                                type = verified.type,
                                userMessage = verified.message,
                                failedStep = AuthWorkflowStep.VERIFYING_GOOGLE_TOKEN,
                            ),
                            pendingGuestMigrationCount = 0,
                        )
                    } else {
                        // Preserve session state if offline/network error occurred on restart
                        transition(
                            step = AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
                            sessionMode = AuthSessionMode.GOOGLE,
                            configValidation = config,
                            account = cachedGoogle,
                            isLoading = false,
                            error = null,
                            pendingGuestMigrationCount = 0,
                        )
                    }
                    _state.value.step
                }
            }
        }

        if (gateway.hasActiveGuestSession()) {
            transition(
                step = AuthWorkflowStep.GUEST_DASHBOARD,
                sessionMode = AuthSessionMode.GUEST,
                configValidation = config,
                account = null,
                isLoading = false,
                error = null,
                pendingGuestMigrationCount = 0,
            )
            return AuthWorkflowStep.GUEST_DASHBOARD
        }

        transition(
            step = AuthWorkflowStep.WELCOME_READY,
            sessionMode = AuthSessionMode.NONE,
            configValidation = config,
            account = null,
            isLoading = false,
            error = null,
            pendingGuestMigrationCount = 0,
        )
        return AuthWorkflowStep.WELCOME_READY
    }

    /**
     * Runs the full interactive Google Sign-In Workflow from button tap to Dashboard redirect.
     */
    suspend fun executeGoogleSignInWorkflow(): AuthWorkflowStep {
        if (_state.value.isLoading) return _state.value.step

        // Node 1: Validate Google/Firebase Configuration
        transition(
            step = AuthWorkflowStep.CONFIG_VALIDATING,
            isLoading = true,
            error = null,
            resetAudit = true,
        )
        val config = gateway.validateConfiguration()
        if (!config.isValid) {
            return fail(
                type = AuthWorkflowErrorType.INVALID_CONFIGURATION,
                message = config.summary,
                failedStep = AuthWorkflowStep.CONFIG_VALIDATING,
                configValidation = config,
            )
        }

        // Node 2: Open Official Google Sign-In Picker
        transition(
            step = AuthWorkflowStep.LAUNCHING_GOOGLE_PICKER,
            configValidation = config,
            isLoading = true,
            error = null,
        )
        val signInResult = try {
            gateway.launchGoogleSignIn()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.INVALID_OAUTH_CLIENT,
                "Google Sign-In could not launch on this device.",
            )
        }
        val rawAccount = when (signInResult) {
            is WorkflowGatewayResult.Success -> signInResult.data
            is WorkflowGatewayResult.Failure -> {
                return fail(
                    type = signInResult.type,
                    message = signInResult.message,
                    failedStep = AuthWorkflowStep.LAUNCHING_GOOGLE_PICKER,
                    configValidation = config,
                )
            }
        }

        // Node 3: Verify Google / Firebase Authentication Token
        transition(
            step = AuthWorkflowStep.VERIFYING_GOOGLE_TOKEN,
            configValidation = config,
            isLoading = true,
            error = null,
        )
        val tokenResult = try {
            gateway.verifyIdToken(rawAccount, forceRefresh = false)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                "Unable to verify your Google authentication token. Please sign in again.",
            )
        }
        val verifiedAccount = when (tokenResult) {
            is WorkflowGatewayResult.Success -> tokenResult.data
            is WorkflowGatewayResult.Failure -> {
                gateway.signOutCompletely()
                return fail(
                    type = tokenResult.type,
                    message = tokenResult.message,
                    failedStep = AuthWorkflowStep.VERIFYING_GOOGLE_TOKEN,
                    configValidation = config,
                )
            }
        }

        // Node 4: Create or Load User Profile in Firestore Backend
        transition(
            step = AuthWorkflowStep.SYNCING_BACKEND_PROFILE,
            configValidation = config,
            isLoading = true,
            error = null,
        )
        val profileResult = try {
            gateway.syncBackendProfile(verifiedAccount)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.NETWORK_ERROR,
                "Could not reach cloud database to sync your profile.",
            )
        }
        if (profileResult is WorkflowGatewayResult.Failure) {
            return fail(
                type = profileResult.type,
                message = profileResult.message,
                failedStep = AuthWorkflowStep.SYNCING_BACKEND_PROFILE,
                configValidation = config,
                keepAccount = verifiedAccount,
            )
        }

        // Node 5: Establish Persistent Session
        transition(
            step = AuthWorkflowStep.ESTABLISHING_SESSION,
            configValidation = config,
            account = verifiedAccount,
            sessionMode = AuthSessionMode.GOOGLE,
            isLoading = true,
            error = null,
        )
        gateway.persistGoogleSession()

        // Node 6: Check Local Guest History for Consent-Based Migration
        val pendingCount = pendingMigrationCountFor(verifiedAccount.uid)
        if (pendingCount > 0) {
            transition(
                step = AuthWorkflowStep.CHECK_GUEST_MIGRATION,
                configValidation = config,
                account = verifiedAccount,
                sessionMode = AuthSessionMode.GOOGLE,
                isLoading = false,
                error = null,
                pendingGuestMigrationCount = pendingCount,
            )
            return AuthWorkflowStep.CHECK_GUEST_MIGRATION
        }

        // Node 7: Redirect to Authenticated Dashboard
        transition(
            step = AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
            configValidation = config,
            account = verifiedAccount,
            sessionMode = AuthSessionMode.GOOGLE,
            isLoading = false,
            error = null,
            pendingGuestMigrationCount = 0,
        )
        return AuthWorkflowStep.AUTHENTICATED_DASHBOARD
    }

    fun continueAsGuest() {
        gateway.persistGuestSession()
        transition(
            step = AuthWorkflowStep.GUEST_DASHBOARD,
            sessionMode = AuthSessionMode.GUEST,
            account = null,
            isLoading = false,
            error = null,
            pendingGuestMigrationCount = 0,
        )
    }

    suspend fun approveGuestMigration(): WorkflowGatewayResult<Int> {
        val currentAccount = _state.value.account
            ?: return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.EXPIRED_SESSION,
                "Please sign in with Google again before migrating guest history.",
            )
        if (_state.value.isMigratingGuestHistory) {
            return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.NETWORK_ERROR,
                "Migration is already in progress.",
            )
        }

        _state.update { it.copy(isMigratingGuestHistory = true, error = null) }
        val result = gateway.migrateGuestHistory(currentAccount)
        when (result) {
            is WorkflowGatewayResult.Success -> {
                gateway.markGuestMigrationHandled(currentAccount.uid)
                transition(
                    step = AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
                    sessionMode = AuthSessionMode.GOOGLE,
                    account = currentAccount,
                    isLoading = false,
                    error = null,
                    pendingGuestMigrationCount = 0,
                    isMigratingGuestHistory = false,
                )
            }
            is WorkflowGatewayResult.Failure -> {
                _state.update {
                    it.copy(
                        isMigratingGuestHistory = false,
                        error = AuthWorkflowError(
                            type = result.type,
                            userMessage = result.message,
                            failedStep = AuthWorkflowStep.CHECK_GUEST_MIGRATION,
                        ),
                    )
                }
            }
        }
        return result
    }

    fun declineGuestMigration() {
        val currentAccount = _state.value.account
        if (currentAccount != null) {
            gateway.markGuestMigrationHandled(currentAccount.uid)
        }
        transition(
            step = AuthWorkflowStep.AUTHENTICATED_DASHBOARD,
            sessionMode = AuthSessionMode.GOOGLE,
            account = currentAccount,
            isLoading = false,
            error = null,
            pendingGuestMigrationCount = 0,
            isMigratingGuestHistory = false,
        )
    }

    suspend fun logout() {
        transition(
            step = AuthWorkflowStep.LOGGING_OUT,
            isLoading = true,
            error = null,
        )
        gateway.signOutCompletely()
        transition(
            step = AuthWorkflowStep.WELCOME_READY,
            sessionMode = AuthSessionMode.NONE,
            account = null,
            isLoading = false,
            error = null,
            pendingGuestMigrationCount = 0,
            isMigratingGuestHistory = false,
            resetAudit = true,
        )
    }

    fun clearError() {
        _state.update {
            it.copy(
                error = null,
                step = when (it.sessionMode) {
                    AuthSessionMode.GOOGLE -> AuthWorkflowStep.AUTHENTICATED_DASHBOARD
                    AuthSessionMode.GUEST -> AuthWorkflowStep.GUEST_DASHBOARD
                    AuthSessionMode.NONE -> AuthWorkflowStep.WELCOME_READY
                },
            )
        }
    }

    private fun pendingMigrationCountFor(uid: String): Int {
        if (uid.isBlank() || gateway.hasHandledGuestMigration(uid)) return 0
        return gateway.getGuestCreationCount().coerceAtLeast(0)
    }

    private fun fail(
        type: AuthWorkflowErrorType,
        message: String,
        failedStep: AuthWorkflowStep,
        configValidation: AuthConfigValidationResult,
        keepAccount: VerifiedAuthAccount? = null,
    ): AuthWorkflowStep {
        val err = AuthWorkflowError(type = type, userMessage = message, failedStep = failedStep)
        transition(
            step = AuthWorkflowStep.ERROR,
            configValidation = configValidation,
            account = keepAccount,
            sessionMode = if (keepAccount != null) AuthSessionMode.GOOGLE else AuthSessionMode.NONE,
            isLoading = false,
            error = err,
            pendingGuestMigrationCount = 0,
        )
        return AuthWorkflowStep.ERROR
    }

    private fun transition(
        step: AuthWorkflowStep,
        sessionMode: AuthSessionMode = _state.value.sessionMode,
        configValidation: AuthConfigValidationResult? = _state.value.configValidation,
        account: VerifiedAuthAccount? = _state.value.account,
        isLoading: Boolean = _state.value.isLoading,
        error: AuthWorkflowError? = _state.value.error,
        pendingGuestMigrationCount: Int = _state.value.pendingGuestMigrationCount,
        isMigratingGuestHistory: Boolean = _state.value.isMigratingGuestHistory,
        resetAudit: Boolean = false,
    ) {
        _state.update { current ->
            val updatedLog = if (resetAudit) listOf(step.name) else (current.stepAuditLog + step.name).takeLast(20)
            current.copy(
                step = step,
                sessionMode = sessionMode,
                configValidation = configValidation,
                account = account,
                isLoading = isLoading,
                error = error,
                pendingGuestMigrationCount = pendingGuestMigrationCount,
                isMigratingGuestHistory = isMigratingGuestHistory,
                stepAuditLog = updatedLog,
            )
        }
    }
}
