package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Guarantees a default FirebaseApp instance is initialized even when invoked from
 * a service, OEM-restricted cold start, or context where FirebaseInitProvider did not run.
 */
@Synchronized
fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    try {
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            return FirebaseApp.getInstance()
        }
    } catch (_: Exception) {
    }

    try {
        val defaultApp = FirebaseApp.initializeApp(appContext)
        if (defaultApp != null) {
            Log.d(TAG, "FirebaseApp initialized via default resource config.")
            return defaultApp
        }
    } catch (e: Exception) {
        Log.w(TAG, "Default FirebaseApp.initializeApp(context) failed; trying explicit resource options.", e)
    }

    return try {
        val appId = safeGetString(appContext, "google_app_id")
        val apiKey = safeGetString(appContext, "google_api_key")
        val projectId = safeGetString(appContext, "project_id")
        if (appId.isBlank() || apiKey.isBlank()) {
            Log.e(TAG, "Missing google_app_id or google_api_key in compiled resources.")
            return null
        }
        val builder = FirebaseOptions.Builder()
            .setApplicationId(appId)
            .setApiKey(apiKey)
        if (projectId.isNotBlank()) builder.setProjectId(projectId)
        safeGetString(appContext, "gcm_defaultSenderId").takeIf { it.isNotBlank() }?.let {
            builder.setGcmSenderId(it)
        }
        safeGetString(appContext, "google_storage_bucket").takeIf { it.isNotBlank() }?.let {
            builder.setStorageBucket(it)
        }
        val app = FirebaseApp.initializeApp(appContext, builder.build())
        Log.d(TAG, "FirebaseApp initialized via explicit FirebaseOptions from google-services resources.")
        app
    } catch (e: Exception) {
        Log.e(TAG, "Explicit FirebaseApp initialization failed", e)
        null
    }
}

private fun safeGetString(context: Context, name: String): String {
    return try {
        val resId = context.resources.getIdentifier(name, "string", context.packageName)
        if (resId != 0) context.getString(resId) else ""
    } catch (_: Exception) {
        ""
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseInitialized(context)
        if (firebaseApp == null) {
            Log.e(TAG, "Skipping App Check setup because FirebaseApp could not be initialized.")
            return
        }

        val appContext = context.applicationContext ?: context
        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit ensures secret is persisted before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val siteKey = safeGetString(appContext, RECAPTCHA_SITE_KEY_RES)
            if (siteKey.isNotBlank()) {
                FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.e(TAG, "recaptcha_site_key string resource is missing or blank.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
