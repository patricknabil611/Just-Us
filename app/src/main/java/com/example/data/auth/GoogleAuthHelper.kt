package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Reactive auth state stream backed by FirebaseAuth.AuthStateListener.
 */
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface GoogleSignInOutcome {
    data class Success(val user: FirebaseUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Failure(val errorRes: Int, val detail: String? = null) : GoogleSignInOutcome
}

/**
 * Google Sign-In helper using Jetpack Credential Manager.
 * Each GetCredentialRequest strictly contains ONE credential option for Android API 36 responsiveness.
 */
object GoogleAuthHelper {

    private const val TAG = "Auth"

    /**
     * Silent startup auto-sign-in for previously authorized Google accounts.
     * Uses exclusively GetGoogleIdOption in a single-option request.
     */
    suspend fun attemptAutoSignIn(
        activity: Activity,
        credentialManager: CredentialManager,
        auth: FirebaseAuth = Firebase.auth,
    ): FirebaseUser? {
        auth.currentUser?.let { return it }
        val clientId = resolveWebClientId(activity) ?: return null

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                auth.currentUser
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Silent auto-sign-in skipped: ${e.message}", e)
            null
        }
    }

    /**
     * Interactive "Continue with Google" flow using GetSignInWithGoogleOption.
     * Catches GetCredentialCancellationException separately for diagnostic observability.
     */
    suspend fun signInWithGoogle(
        activity: Activity,
        credentialManager: CredentialManager,
        auth: FirebaseAuth = Firebase.auth,
    ): GoogleSignInOutcome {
        val clientId = resolveWebClientId(activity)
            ?: return GoogleSignInOutcome.Failure(R.string.auth_error_config_missing)

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val response = credentialManager.getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authResult = auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(idToken, null),
                ).await()
                val user = authResult.user ?: auth.currentUser
                if (user != null) {
                    GoogleSignInOutcome.Success(user)
                } else {
                    GoogleSignInOutcome.Failure(R.string.auth_error_generic)
                }
            } else {
                GoogleSignInOutcome.Failure(R.string.auth_error_unexpected_credential)
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: VirtualMachineError) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Failure(
                errorRes = R.string.auth_error_generic,
                detail = e.localizedMessage,
            )
        }
    }

    /**
     * Clears Credential Manager state before signing out of Firebase Auth inside NonCancellable
     * so UI unmount does not interrupt teardown.
     */
    suspend fun signOut(
        credentialManager: CredentialManager,
        auth: FirebaseAuth = Firebase.auth,
    ) {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    private fun resolveWebClientId(context: Context): String? {
        return try {
            context.getString(R.string.default_web_client_id).takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            Log.e(TAG, "default_web_client_id missing from resources", e)
            null
        }
    }

    /**
     * Extracts the first name from a Google account's display name or email prefix.
     * Never returns a hardcoded persona name.
     */
    fun extractFirstName(displayName: String?, email: String?): String {
        val cleanedDisplay = displayName?.trim().orEmpty()
        if (cleanedDisplay.isNotEmpty()) {
            val token = cleanedDisplay.split(Regex("\\s+")).firstOrNull()?.trim().orEmpty()
            if (token.isNotEmpty()) return token.take(60)
        }
        val localPart = email?.substringBefore('@')?.trim().orEmpty()
            .replace(Regex("[._\\-]+"), " ")
            .split(Regex("\\s+"))
            .firstOrNull()
            ?.trim()
            .orEmpty()
        if (localPart.isNotEmpty()) {
            return localPart.replaceFirstChar { it.uppercaseChar() }.take(60)
        }
        return ""
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
