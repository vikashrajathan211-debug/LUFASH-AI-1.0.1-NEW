package com.lufash.ai.auth

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAuthWorkflowGateway : AuthWorkflowGateway {
    var configResult = AuthConfigValidationResult(true, emptyList(), "Valid config")
    var cachedAccount: VerifiedAuthAccount? = null
    var signInResult: WorkflowGatewayResult<VerifiedAuthAccount> = WorkflowGatewayResult.Success(
        VerifiedAuthAccount("uid_alice", "Alice Director", "alice@example.com", "https://example.com/a.png", false)
    )
    var tokenResult: WorkflowGatewayResult<VerifiedAuthAccount>? = null
    var profileSyncResult: WorkflowGatewayResult<Unit> = WorkflowGatewayResult.Success(Unit)
    var migrateResult: WorkflowGatewayResult<Int> = WorkflowGatewayResult.Success(2)

    var googleSessionPersisted = false
    var guestSessionPersisted = false
    var guestItemsCount = 0
    val handledMigrationUids = mutableSetOf<String>()

    var profileSyncCalls = 0
    var migrateCalls = 0
    var signOutCalls = 0

    override fun validateConfiguration(): AuthConfigValidationResult = configResult
    override suspend fun getCachedGoogleAccount(): VerifiedAuthAccount? = cachedAccount
    override suspend fun launchGoogleSignIn(): WorkflowGatewayResult<VerifiedAuthAccount> = signInResult
    override suspend fun verifyIdToken(
        account: VerifiedAuthAccount,
        forceRefresh: Boolean,
    ): WorkflowGatewayResult<VerifiedAuthAccount> {
        return tokenResult ?: WorkflowGatewayResult.Success(account.copy(idTokenVerified = true))
    }

    override suspend fun syncBackendProfile(account: VerifiedAuthAccount): WorkflowGatewayResult<Unit> {
        profileSyncCalls++
        return profileSyncResult
    }

    override fun persistGoogleSession() {
        googleSessionPersisted = true
        guestSessionPersisted = false
    }

    override fun persistGuestSession() {
        guestSessionPersisted = true
        googleSessionPersisted = false
    }

    override fun hasActiveGuestSession(): Boolean = guestSessionPersisted
    override fun getGuestCreationCount(): Int = guestItemsCount
    override fun hasHandledGuestMigration(uid: String): Boolean = uid in handledMigrationUids
    override fun markGuestMigrationHandled(uid: String) {
        handledMigrationUids.add(uid)
    }

    override suspend fun migrateGuestHistory(account: VerifiedAuthAccount): WorkflowGatewayResult<Int> {
        migrateCalls++
        return migrateResult
    }

    override suspend fun signOutCompletely() {
        signOutCalls++
        cachedAccount = null
        googleSessionPersisted = false
        guestSessionPersisted = false
    }
}

class GoogleAuthWorkflowTest {

    @Test
    fun `config validator accepts valid snapshot and rejects missing or placeholder values`() {
        val valid = AuthConfigValidator.validate(
            AuthConfigSnapshot(
                projectId = "lufash-prod-123",
                googleAppId = "1:123456789:android:abcdef012345",
                defaultWebClientId = "test-client-id.apps.googleusercontent.com",
                firestoreDatabaseId = "lufash-db-main",
                packageName = "com.aistudio.lufashai.kxqmzp",
            )
        )
        assertTrue(valid.isValid)
        assertTrue(valid.issues.isEmpty())

        val invalid = AuthConfigValidator.validate(
            AuthConfigSnapshot(
                projectId = "remixed-project-id",
                googleAppId = "bad-id",
                defaultWebClientId = "missing",
                firestoreDatabaseId = "",
                packageName = "invalid",
            )
        )
        assertFalse(invalid.isValid)
        assertEquals(5, invalid.issues.size)
    }

    @Test
    fun `complete Google sign-in workflow executes all nodes in order to dashboard`() = runTest {
        val gateway = FakeAuthWorkflowGateway()
        val engine = GoogleAuthWorkflowEngine(gateway)

        val finalStep = engine.executeGoogleSignInWorkflow()
        val state = engine.state.value

        assertEquals(AuthWorkflowStep.AUTHENTICATED_DASHBOARD, finalStep)
        assertEquals(AuthSessionMode.GOOGLE, state.sessionMode)
        assertTrue(state.account?.idTokenVerified == true)
        assertEquals("Alice Director", state.account?.displayName)
        assertTrue(gateway.googleSessionPersisted)
        assertEquals(1, gateway.profileSyncCalls)
        assertNull(state.error)
        assertEquals(
            listOf(
                AuthWorkflowStep.CONFIG_VALIDATING.name,
                AuthWorkflowStep.LAUNCHING_GOOGLE_PICKER.name,
                AuthWorkflowStep.VERIFYING_GOOGLE_TOKEN.name,
                AuthWorkflowStep.SYNCING_BACKEND_PROFILE.name,
                AuthWorkflowStep.ESTABLISHING_SESSION.name,
                AuthWorkflowStep.AUTHENTICATED_DASHBOARD.name,
            ),
            state.stepAuditLog,
        )
    }

    @Test
    fun `all error scenarios stop workflow honestly without fake success`() = runTest {
        val errorCases = listOf(
            AuthWorkflowErrorType.CANCELLED to "Cancelled by user",
            AuthWorkflowErrorType.NETWORK_ERROR to "Offline",
            AuthWorkflowErrorType.UNAUTHORIZED_DOMAIN to "Domain not authorized",
            AuthWorkflowErrorType.INVALID_OAUTH_CLIENT to "Invalid OAuth client",
        )
        for ((type, msg) in errorCases) {
            val gateway = FakeAuthWorkflowGateway().apply {
                signInResult = WorkflowGatewayResult.Failure(type, msg)
            }
            val engine = GoogleAuthWorkflowEngine(gateway)
            val resultStep = engine.executeGoogleSignInWorkflow()
            assertEquals(AuthWorkflowStep.ERROR, resultStep)
            assertEquals(type, engine.state.value.error?.type)
            assertEquals(AuthSessionMode.NONE, engine.state.value.sessionMode)
            assertFalse(gateway.googleSessionPersisted)
            assertEquals(0, gateway.profileSyncCalls)
        }
    }

    @Test
    fun `invalid configuration halts before launching Google picker`() = runTest {
        val gateway = FakeAuthWorkflowGateway().apply {
            configResult = AuthConfigValidationResult(false, listOf("Missing OAuth ID"), "Missing OAuth ID")
        }
        val engine = GoogleAuthWorkflowEngine(gateway)

        val step = engine.executeGoogleSignInWorkflow()
        assertEquals(AuthWorkflowStep.ERROR, step)
        assertEquals(AuthWorkflowErrorType.INVALID_CONFIGURATION, engine.state.value.error?.type)
        assertFalse(gateway.googleSessionPersisted)
    }

    @Test
    fun `token verification failure and expired session sign out cleanly`() = runTest {
        for (tokenErr in listOf(
            AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
            AuthWorkflowErrorType.EXPIRED_SESSION,
        )) {
            val gateway = FakeAuthWorkflowGateway().apply {
                tokenResult = WorkflowGatewayResult.Failure(tokenErr, "Token invalid")
            }
            val engine = GoogleAuthWorkflowEngine(gateway)
            val step = engine.executeGoogleSignInWorkflow()
            assertEquals(AuthWorkflowStep.ERROR, step)
            assertEquals(tokenErr, engine.state.value.error?.type)
            assertEquals(1, gateway.signOutCalls)
            assertFalse(gateway.googleSessionPersisted)
            assertEquals(0, gateway.profileSyncCalls)
        }
    }

    @Test
    fun `session persists on restart and explicit logout clears session`() = runTest {
        val gateway = FakeAuthWorkflowGateway().apply {
            cachedAccount = VerifiedAuthAccount("uid_bob", "Bob", "bob@example.com", null, false)
        }
        val engine = GoogleAuthWorkflowEngine(gateway)

        val restored = engine.restoreSessionOnStartup()
        assertEquals(AuthWorkflowStep.AUTHENTICATED_DASHBOARD, restored)
        assertEquals(AuthSessionMode.GOOGLE, engine.state.value.sessionMode)
        assertNotNull(engine.state.value.account)

        engine.logout()
        assertEquals(AuthWorkflowStep.WELCOME_READY, engine.state.value.step)
        assertEquals(AuthSessionMode.NONE, engine.state.value.sessionMode)
        assertNull(engine.state.value.account)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun `expired session on startup rejects silent fallback to guest`() = runTest {
        val gateway = FakeAuthWorkflowGateway().apply {
            cachedAccount = VerifiedAuthAccount("uid_old", "Old", "old@example.com", null, false)
            guestSessionPersisted = false
            tokenResult = WorkflowGatewayResult.Failure(AuthWorkflowErrorType.EXPIRED_SESSION, "Session expired")
        }
        val engine = GoogleAuthWorkflowEngine(gateway)

        val step = engine.restoreSessionOnStartup()
        assertEquals(AuthWorkflowStep.ERROR, step)
        assertEquals(AuthWorkflowErrorType.EXPIRED_SESSION, engine.state.value.error?.type)
        assertEquals(AuthSessionMode.NONE, engine.state.value.sessionMode)
        assertEquals(1, gateway.signOutCalls)
    }

    @Test
    fun `guest login works and guest history migration requires explicit consent`() = runTest {
        val gateway = FakeAuthWorkflowGateway().apply {
            guestItemsCount = 3
            migrateResult = WorkflowGatewayResult.Success(3)
        }
        val engine = GoogleAuthWorkflowEngine(gateway)

        engine.continueAsGuest()
        assertEquals(AuthWorkflowStep.GUEST_DASHBOARD, engine.state.value.step)
        assertTrue(gateway.guestSessionPersisted)

        // Sign in with Google when guest history exists -> pauses at CHECK_GUEST_MIGRATION
        val stepAfterSignIn = engine.executeGoogleSignInWorkflow()
        assertEquals(AuthWorkflowStep.CHECK_GUEST_MIGRATION, stepAfterSignIn)
        assertEquals(3, engine.state.value.pendingGuestMigrationCount)
        assertEquals(0, gateway.migrateCalls) // NEVER auto-merges!

        // Approve migration -> copies & redirects to dashboard
        val migrateOutcome = engine.approveGuestMigration()
        assertTrue(migrateOutcome is WorkflowGatewayResult.Success && migrateOutcome.data == 3)
        assertEquals(1, gateway.migrateCalls)
        assertEquals(AuthWorkflowStep.AUTHENTICATED_DASHBOARD, engine.state.value.step)
        assertEquals(0, engine.state.value.pendingGuestMigrationCount)

        // Second account with decline -> NEVER migrates Guest history
        val gateway2 = FakeAuthWorkflowGateway().apply {
            guestItemsCount = 2
            signInResult = WorkflowGatewayResult.Success(
                VerifiedAuthAccount("uid_other", "Other User", "other@example.com", null, false)
            )
        }
        val engine2 = GoogleAuthWorkflowEngine(gateway2)
        assertEquals(AuthWorkflowStep.CHECK_GUEST_MIGRATION, engine2.executeGoogleSignInWorkflow())
        engine2.declineGuestMigration()
        assertEquals(0, gateway2.migrateCalls)
        assertEquals(AuthWorkflowStep.AUTHENTICATED_DASHBOARD, engine2.state.value.step)
        assertTrue("uid_other" in gateway2.handledMigrationUids)
    }
}
