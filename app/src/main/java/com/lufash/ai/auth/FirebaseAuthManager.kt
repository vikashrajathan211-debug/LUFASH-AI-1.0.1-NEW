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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.lufash.ai.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface GoogleSignInResult {
    data class Success(val user: FirebaseUser) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Error(val message: String) : GoogleSignInResult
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
        } catch (e: NoCredentialException) {
            null
        } catch (e: GetCredentialCancellationException) {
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
            ?: return GoogleSignInResult.Error("Unable to open Google account picker from this screen.")

        val webClientId = resolveWebClientId(context)
            ?: return GoogleSignInResult.Error("Google OAuth configuration is missing from app/google-services.json.")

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
                    GoogleSignInResult.Error("Google sign-in completed without an active user profile.")
                }
            } else {
                GoogleSignInResult.Error("Unsupported credential type returned by Google Sign-In.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google sign-in cancelled by user")
            GoogleSignInResult.Cancelled
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google account available on device")
            GoogleSignInResult.Error("No Google account found on this device. Please add one in Android Settings and try again.")
        } catch (e: GoogleIdTokenParsingException) {
            Log.e("Auth", "Google ID token parsing failed")
            GoogleSignInResult.Error("Could not verify Google account response. Please try again.")
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Credential Manager error: ${e.javaClass.simpleName}")
            GoogleSignInResult.Error("Google Sign-In could not complete (${e.javaClass.simpleName}). Check your SHA-1 fingerprint and Google Sign-In provider settings in Firebase.")
        } catch (e: Exception) {
            Log.e("Auth", "Firebase Google auth error: ${e.javaClass.simpleName}")
            GoogleSignInResult.Error(e.localizedMessage ?: "Google Sign-In failed. Please try again.")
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
