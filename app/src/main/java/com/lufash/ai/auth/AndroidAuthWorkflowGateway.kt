package com.lufash.ai.auth

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.lufash.ai.data.LocalStudioStore

/**
 * Real Android implementation of AuthWorkflowGateway connecting the workflow engine
 * to AuthConfigValidator, Credential Manager, Firebase Auth, Firestore, and LocalStudioStore.
 */
class AndroidAuthWorkflowGateway(
    private val contextProvider: () -> Context,
    private val authManager: FirebaseAuthManager,
    private val userRepo: UserAccountRepository,
    private val localStore: LocalStudioStore,
) : AuthWorkflowGateway {

    override fun validateConfiguration(): AuthConfigValidationResult {
        val snapshot = AuthConfigValidator.readSnapshot(contextProvider())
        return AuthConfigValidator.validate(snapshot)
    }

    override suspend fun getCachedGoogleAccount(): VerifiedAuthAccount? {
        val current = Firebase.auth.currentUser ?: return null
        return current.toVerifiedAccount(tokenVerified = false)
    }

    override suspend fun launchGoogleSignIn(): WorkflowGatewayResult<VerifiedAuthAccount> {
        return when (val result = authManager.signInWithGoogle(contextProvider())) {
            is GoogleSignInResult.Success ->
                WorkflowGatewayResult.Success(result.user.toVerifiedAccount(tokenVerified = false))
            is GoogleSignInResult.Cancelled ->
                WorkflowGatewayResult.Failure(
                    AuthWorkflowErrorType.CANCELLED,
                    "Google sign-in was cancelled. No account was connected.",
                )
            is GoogleSignInResult.Error ->
                WorkflowGatewayResult.Failure(result.type, result.message)
        }
    }

    override suspend fun verifyIdToken(
        account: VerifiedAuthAccount,
        forceRefresh: Boolean,
    ): WorkflowGatewayResult<VerifiedAuthAccount> {
        val current = Firebase.auth.currentUser
            ?: return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.EXPIRED_SESSION,
                "Your Google session expired. Please sign in again.",
            )
        if (current.uid != account.uid) {
            return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                "Authenticated account mismatch detected. Please sign in again.",
            )
        }
        return authManager.verifyUserIdToken(current, forceRefresh = forceRefresh)
    }

    override suspend fun syncBackendProfile(account: VerifiedAuthAccount): WorkflowGatewayResult<Unit> {
        val current = Firebase.auth.currentUser
            ?: return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.EXPIRED_SESSION,
                "Session expired before cloud profile sync.",
            )
        return when (val sync = userRepo.upsertProfile(current)) {
            is CloudSyncResult.Success -> WorkflowGatewayResult.Success(Unit)
            is CloudSyncResult.Error -> WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.NETWORK_ERROR,
                sync.message,
            )
        }
    }

    override fun persistGoogleSession() {
        localStore.setActiveSessionGoogle()
    }

    override fun persistGuestSession() {
        localStore.setHasEnteredAsGuest(true)
    }

    override fun hasActiveGuestSession(): Boolean =
        localStore.getActiveSessionType() == LocalStudioStore.SESSION_GUEST

    override fun getGuestCreationCount(): Int = localStore.loadCreations().size

    override fun hasHandledGuestMigration(uid: String): Boolean =
        localStore.hasHandledGuestMigration(uid)

    override fun markGuestMigrationHandled(uid: String) {
        localStore.markGuestMigrationHandled(uid)
    }

    override suspend fun migrateGuestHistory(account: VerifiedAuthAccount): WorkflowGatewayResult<Int> {
        val current = Firebase.auth.currentUser
            ?: return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.EXPIRED_SESSION,
                "Please sign in again before migrating guest history.",
            )
        if (current.uid != account.uid) {
            return WorkflowGatewayResult.Failure(
                AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                "Refused to merge history across different accounts.",
            )
        }
        val localCreations = localStore.loadCreations()
        userRepo.upsertProfile(current)
        return when (val result = userRepo.migrateGuestHistoryToAccount(current.uid, localStore.getOrCreateGuestId(), localCreations)) {
            is CloudSyncResult.Success -> WorkflowGatewayResult.Success(result.data)
            is CloudSyncResult.Error -> WorkflowGatewayResult.Failure(AuthWorkflowErrorType.NETWORK_ERROR, result.message)
        }
    }

    override suspend fun signOutCompletely() {
        authManager.signOutWithCredentialClear(contextProvider())
        localStore.logoutSession()
    }
}
