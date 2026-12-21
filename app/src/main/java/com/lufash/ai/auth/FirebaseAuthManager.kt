package com.lufash.ai.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.lufash.ai.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface GoogleSignInResult {
    data class Success(val user: FirebaseUser) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Error(val message: String, val type: AuthWorkflowErrorType = AuthWorkflowErrorType.INVALID_OAUTH_CLIENT) : GoogleSignInResult
}

/**
 * Unwraps ContextWrapper chains (such as Compose LocalContext) to obtain the host Activity
 * required by Jetpack Credential Manager on Android API 34–36.
 */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Official Google Sign-In manager using Jetpack Credential Manager + Firebase Auth.
 * Reads the Web OAuth client ID strictly from the Gradle-generated R.string.default_web_client_id
 * resource produced by com.google.gms.google-services from app/google-services.json.
 * Never logs ID tokens, access tokens, or passwords.
 */
class FirebaseAuthManager {

    private fun resolveWebClientId(context: Context): String? {
        return runCatching {
            context.applicationContext.getString(R.string.default_web_client_id).trim()
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Classifies Firebase/Credential errors into explicit user-facing workflow categories.
     */
    private fun classifyException(e: Exception): Pair<AuthWorkflowErrorType, String> {
        return when (e) {
            is GetCredentialCancellationException ->
                AuthWorkflowErrorType.CANCELLED to "Google sign-in was cancelled. No account was connected."
            is FirebaseNetworkException, is IOException ->
                AuthWorkflowErrorType.NETWORK_ERROR to "Network error during Google Sign-In. Check your internet connection and try again."
            is GoogleIdTokenParsingException, is FirebaseAuthInvalidCredentialsException ->
                AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED to "Google authentication token verification failed. Please try signing in again."
            is FirebaseAuthRecentLoginRequiredException, is FirebaseAuthInvalidUserException ->
                AuthWorkflowErrorType.EXPIRED_SESSION to "Your Google session has expired or was revoked. Please sign in again."
            is FirebaseAuthException -> {
                val code = e.errorCode.uppercase()
                val msg = e.message.orEmpty().lowercase()
                when {
                    code.contains("UNAUTHORIZED_DOMAIN") || msg.contains("unauthorized domain") ->
                        AuthWorkflowErrorType.UNAUTHORIZED_DOMAIN to "This domain is not authorized in Firebase Authentication settings."
                    code.contains("INVALID_API_KEY") || code.contains("APP_NOT_AUTHORIZED") || code.contains("OPERATION_NOT_ALLOWED") ->
                        AuthWorkflowErrorType.INVALID_CONFIGURATION to "Google Sign-In provider is not properly configured in Firebase Console (${e.errorCode})."
                    code.contains("USER_TOKEN_EXPIRED") || code.contains("INVALID_USER_TOKEN") ->
                        AuthWorkflowErrorType.EXPIRED_SESSION to "Your session expired. Please sign in with Google again."
                    else ->
                        AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED to (e.localizedMessage ?: "Firebase authentication failed (${e.errorCode}).")
                }
            }
            is NoCredentialException ->
                AuthWorkflowErrorType.INVALID_OAUTH_CLIENT to "No Google account found on this device. Add a Google account in Android Settings and try again."
            is GetCredentialException ->
                AuthWorkflowErrorType.INVALID_OAUTH_CLIENT to "Google Sign-In could not complete (${e.javaClass.simpleName}). Verify SHA-1 fingerprint and OAuth client settings in Firebase."
            else ->
                AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED to (e.localizedMessage ?: "Google Sign-In failed. Please try again.")
        }
    }

    /**
     * Silent startup attempt using authorized Google accounts on this device.
     * Safe to invoke once at launch when no Firebase session is cached yet.
     */
    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        val current = Firebase.auth.currentUser
        if (current != null) return current

        val activity = context.findActivity() ?: return null
        val webClientId = resolveWebClientId(context) ?: return null

        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = CredentialManager.create(activity).getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                Firebase.auth.signInWithCredential(firebaseCred).await().user
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            null
        } catch (_: GetCredentialCancellationException) {
            Log.w("Auth", "Auto sign-in dismissed by user")
            null
        } catch (e: Exception) {
            Log.w("Auth", "Auto sign-in unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    /**
     * Interactive official Google Sign-In flow launched from "Continue with Google Account".
     * Uses GetSignInWithGoogleOption exclusively (one option per request).
     */
    suspend fun signInWithGoogle(context: Context): GoogleSignInResult {
        val activity = context.findActivity()
            ?: return GoogleSignInResult.Error(
                "Unable to open Google account picker from this screen.",
                AuthWorkflowErrorType.INVALID_CONFIGURATION,
            )

        val webClientId = resolveWebClientId(context)
            ?: return GoogleSignInResult.Error(
                "Google OAuth configuration is missing from app/google-services.json.",
                AuthWorkflowErrorType.INVALID_CONFIGURATION,
            )

        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = CredentialManager.create(activity).getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
                val user = Firebase.auth.signInWithCredential(firebaseCred).await().user
                if (user != null) {
                    GoogleSignInResult.Success(user)
                } else {
                    GoogleSignInResult.Error(
                        "Google sign-in completed without an active user profile.",
                        AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                    )
                }
            } else {
                GoogleSignInResult.Error(
                    "Unsupported credential type returned by Google Sign-In.",
                    AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (type, message) = classifyException(e)
            if (type == AuthWorkflowErrorType.CANCELLED) {
                Log.w("Auth", "Google sign-in cancelled by user")
                GoogleSignInResult.Cancelled
            } else {
                Log.e("Auth", "Google auth error [${type.name}]: ${e.javaClass.simpleName}")
                GoogleSignInResult.Error(message, type)
            }
        }
    }

    /**
     * Verifies the authenticated Firebase user's ID token with Firebase Auth.
     * Never logs or exposes the raw token string.
     */
    suspend fun verifyUserIdToken(
        user: FirebaseUser,
        forceRefresh: Boolean = false,
    ): WorkflowGatewayResult<VerifiedAuthAccount> {
        return try {
            val tokenResult = user.getIdToken(forceRefresh).await()
            val tokenPresent = !tokenResult.token.isNullOrBlank()
            if (!tokenPresent) {
                WorkflowGatewayResult.Failure(
                    AuthWorkflowErrorType.TOKEN_VERIFICATION_FAILED,
                    "Google authentication token could not be verified. Please sign in again.",
                )
            } else {
                WorkflowGatewayResult.Success(user.toVerifiedAccount(tokenVerified = true))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (type, message) = classifyException(e)
            Log.e("Auth", "ID token verification failed [${type.name}]: ${e.javaClass.simpleName}")
            WorkflowGatewayResult.Failure(type, message)
        }
    }

    /**
     * Signs out from Firebase Auth AND clears Credential Manager state inside NonCancellable
     * so closing the screen mid-logout cannot leave a stale session behind.
     */
    suspend fun signOutWithCredentialClear(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context.applicationContext)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: ClearCredentialException) {
                Log.w("Auth", "Credential clear skipped: ${e.javaClass.simpleName}")
            } catch (e: Exception) {
                Log.w("Auth", "Credential clear warning: ${e.javaClass.simpleName}")
            }
            Firebase.auth.signOut()
        }
    }
}

fun FirebaseUser.toVerifiedAccount(tokenVerified: Boolean): VerifiedAuthAccount {
    return VerifiedAuthAccount(
        uid = uid,
        displayName = displayName?.trim().takeUnless { it.isNullOrEmpty() } ?: "Google Account",
        email = email?.trim().orEmpty(),
        photoUrl = photoUrl?.toString()?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
        idTokenVerified = tokenVerified,
    )
}
