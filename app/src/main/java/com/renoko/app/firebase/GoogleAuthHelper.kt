package com.renoko.app.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.actionCodeSettings
import com.google.firebase.auth.auth
import com.renoko.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")

fun isValidEmail(email: String): Boolean = EMAIL_REGEX.matches(email.trim())

sealed interface EmailLinkResult {
    data object Sent : EmailLinkResult
    data class ProviderNotEnabled(val message: String) : EmailLinkResult
    data class Failure(val message: String) : EmailLinkResult
}

/** Sends a Firebase passwordless email sign-in link (no password or code to remember). */
suspend fun sendEmailSignInLink(context: Context, email: String): EmailLinkResult {
    val trimmed = email.trim()
    if (!isValidEmail(trimmed)) {
        return EmailLinkResult.Failure("Enter an email like name@example.com.")
    }
    return try {
        val projectId = Firebase.app.options.projectId ?: "gen-lang-client-0694295836"
        val settings = actionCodeSettings {
            url = "https://$projectId.firebaseapp.com/finish-sign-in"
            handleCodeInApp = true
            setAndroidPackageName(context.packageName, true, null)
        }
        Firebase.auth.sendSignInLinkToEmail(trimmed, settings).await()
        EmailLinkResult.Sent
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthException) {
        Log.w("Auth", "Email link error code: ${e.errorCode}")
        when (e.errorCode) {
            "ERROR_OPERATION_NOT_ALLOWED", "OPERATION_NOT_ALLOWED" ->
                EmailLinkResult.ProviderNotEnabled(
                    "Email link sign-in needs to be switched ON once in Firebase Console (Authentication → Sign-in method → Email/Password → Email link), or tap Continue with Google below."
                )
            "ERROR_INVALID_EMAIL" ->
                EmailLinkResult.Failure("Enter an email like name@example.com.")
            "ERROR_UNAUTHORIZED_DOMAIN", "UNAUTHORIZED_DOMAIN" ->
                EmailLinkResult.Failure(
                    "This project's sign-in domain is not authorized yet in Firebase Console. Add it under Authentication → Settings → Authorized domains."
                )
            else ->
                EmailLinkResult.Failure(
                    "We could not send the email right now. Check your connection or tap Continue with Google."
                )
        }
    } catch (e: Exception) {
        Log.w("Auth", "Email link send failed: ${e.javaClass.simpleName}")
        EmailLinkResult.Failure(
            "We could not send the email right now. Check your connection or tap Continue with Google."
        )
    }
}

fun isEmailSignInLink(link: String?): Boolean {
    if (link.isNullOrBlank()) return false
    return runCatching { Firebase.auth.isSignInWithEmailLink(link) }.getOrDefault(false)
}

suspend fun completeEmailSignInLink(email: String, link: String): Result<Unit> {
    return try {
        Firebase.auth.signInWithEmailLink(email.trim(), link).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthException) {
        val message = when (e.errorCode) {
            "ERROR_INVALID_ACTION_CODE", "ERROR_EXPIRED_ACTION_CODE" ->
                "This link has expired or was already used. Ask for a new one."
            "ERROR_INVALID_EMAIL" ->
                "This link was sent to a different email. Check the address and try again."
            else ->
                "We could not sign you in. Check your connection and try again."
        }
        Result.failure(Exception(message))
    } catch (e: Exception) {
        Result.failure(Exception("We could not sign you in. Check your connection and try again."))
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val activity = context.findActivity() ?: run {
                onUnauthenticated()
                return@launch
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            onUnauthenticated()
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to start sign-in from this screen.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials available on device: ${e.message}", e)
            onAuthError("No Google account found on this device. Add a Google account in device Settings or sign in with Email.")
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign-in failed. Please try again.")
        }
    }
}

fun signOutFromGoogle(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
