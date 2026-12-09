package com.renoko.app.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.renoko.app.BuildConfig
import kotlinx.coroutines.tasks.await

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
private var appCheckInitSummary: String = "not initialized"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before installing DebugAppCheckProviderFactory.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
                appCheckInitSummary = "debug build (token from intent)"
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
                appCheckInitSummary = "debug build (no debug token)"
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    appCheckInitSummary = "release build (reCAPTCHA configured)"
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    appCheckInitSummary = "release build (recaptcha_site_key blank)"
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                appCheckInitSummary = "release build (recaptcha_site_key missing)"
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        appCheckInitSummary = "init error: ${e.javaClass.simpleName}: ${e.localizedMessage.orEmpty()}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Probes App Check token generation after an App Check failure so the underlying provider reason
 * (never the token or key value itself) can be logged and surfaced cleanly.
 */
suspend fun diagnoseAppCheckFailure(): String {
    val summary = appCheckInitSummary
    return try {
        val result = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        if (result.token.isNotBlank()) {
            "$summary; token minted locally but rejected by Firebase backend"
        } else {
            "$summary; provider returned empty token"
        }
    } catch (e: Exception) {
        val detail = generateSequence<Throwable>(e) { it.cause }
            .mapNotNull { it.localizedMessage?.trim()?.takeIf { msg -> msg.isNotEmpty() } }
            .distinct()
            .joinToString(" -> ")
            .ifEmpty { e.javaClass.simpleName }
        "$summary; provider failed: $detail"
    }
}
