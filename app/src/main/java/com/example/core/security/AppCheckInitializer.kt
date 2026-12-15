package com.example.core.security

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

private const val TAG = "AppCheckInit"

// App Check contract keys defined by the Firebase SDK and runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val GOOGLE_APP_ID_RES = "google_app_id"
private const val PROJECT_ID_RES = "project_id"

enum class FirebaseAvailabilityState {
    /** google-services configuration resources are present, default FirebaseApp initialized, and App Check installed. */
    CONFIGURED_AND_INITIALIZED,
    /** google-services configuration resources are absent or default FirebaseApp returned null. */
    UNCONFIGURED,
    /** Initialization or release App Check configuration failed. */
    INITIALIZATION_FAILED
}

enum class AppCheckProviderMode {
    NONE,
    DEBUG_FACTORY,
    RECAPTCHA_RELEASE
}

data class FirebaseRuntimeStatus(
    val state: FirebaseAvailabilityState = FirebaseAvailabilityState.UNCONFIGURED,
    val isConfigResourcePresent: Boolean = false,
    val isDefaultAppInitialized: Boolean = false,
    val isAppCheckInstalled: Boolean = false,
    val appCheckMode: AppCheckProviderMode = AppCheckProviderMode.NONE,
    val hasDebugTokenExtra: Boolean = false,
    val diagnosticSummary: String = "Firebase has not been initialized yet."
) {
    val isAiAvailable: Boolean
        get() = state == FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED &&
            isDefaultAppInitialized &&
            isAppCheckInstalled
}

object FirebaseRuntimeRegistry {
    private val _status = MutableStateFlow(FirebaseRuntimeStatus())
    val status: StateFlow<FirebaseRuntimeStatus> = _status.asStateFlow()

    internal fun update(status: FirebaseRuntimeStatus) {
        _status.value = status
    }

    @VisibleForTesting
    internal fun overrideForTesting(status: FirebaseRuntimeStatus) {
        _status.value = status
    }

    @VisibleForTesting
    internal fun resetForTesting() {
        _status.value = FirebaseRuntimeStatus()
    }
}

/**
 * Returns this installation's debug-only App Check token for owner registration in Firebase Console.
 * Never exposes a token in release builds.
 */
fun getDebugAppCheckToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    val firebaseApp = runCatching { FirebaseApp.getApps(context).firstOrNull() }.getOrNull() ?: return null
    val prefs = context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
        Context.MODE_PRIVATE
    )
    return prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
}

private fun createLocalDebugToken(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}

internal fun resolveOptionalStringResource(context: Context, resourceName: String): String? {
    val resId = context.resources.getIdentifier(resourceName, "string", context.packageName)
    if (resId == 0) return null
    return runCatching { context.getString(resId).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
}

/**
 * Configures Firebase App Check before any Compose UI, ViewModel, or Firebase AI Logic call.
 * Uses synchronous .commit() in debug mode so DebugAppCheckProviderFactory reads the secret immediately.
 * Updates [FirebaseRuntimeRegistry] without crashing offline or unconfigured builds.
 */
@SuppressLint("ApplySharedPref")
fun configureAppCheck(
    context: Context,
    intent: Intent?,
    isDebugBuild: Boolean = BuildConfig.DEBUG
): FirebaseRuntimeStatus {
    return try {
        val googleAppId = resolveOptionalStringResource(context, GOOGLE_APP_ID_RES)
        val projectId = resolveOptionalStringResource(context, PROJECT_ID_RES)
        val hasConfigResources = !googleAppId.isNullOrBlank() && !projectId.isNullOrBlank()

        val existingApp = runCatching { FirebaseApp.getApps(context).firstOrNull() }.getOrNull()
        val firebaseApp: FirebaseApp? = existingApp ?: if (hasConfigResources) {
            runCatching { FirebaseApp.initializeApp(context) }
                .onFailure { err -> Log.e(TAG, "FirebaseApp.initializeApp threw an exception.", err) }
                .getOrNull()
        } else {
            null
        }

        if (firebaseApp == null) {
            val status = if (!hasConfigResources) {
                Log.w(TAG, "Firebase config missing (google_app_id/project_id unavailable). Core offline features remain operational; Cloud AI disabled.")
                FirebaseRuntimeStatus(
                    state = FirebaseAvailabilityState.UNCONFIGURED,
                    isConfigResourcePresent = false,
                    isDefaultAppInitialized = false,
                    isAppCheckInstalled = false,
                    appCheckMode = AppCheckProviderMode.NONE,
                    hasDebugTokenExtra = false,
                    diagnosticSummary = "Firebase configuration missing for this build. Core Explore, Stay, Experiences, and Trip Planner work offline; Cloud AI is unavailable."
                )
            } else {
                Log.e(TAG, "Firebase resources present but default FirebaseApp could not be initialized.")
                FirebaseRuntimeStatus(
                    state = FirebaseAvailabilityState.INITIALIZATION_FAILED,
                    isConfigResourcePresent = true,
                    isDefaultAppInitialized = false,
                    isAppCheckInstalled = false,
                    appCheckMode = AppCheckProviderMode.NONE,
                    hasDebugTokenExtra = false,
                    diagnosticSummary = "Default FirebaseApp failed to initialize. Cloud AI is unavailable."
                )
            }
            FirebaseRuntimeRegistry.update(status)
            return status
        }

        val status = if (isDebugBuild) {
            val suppliedDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.takeIf { it.isNotBlank() }
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
                Context.MODE_PRIVATE
            )
            // Generate a stable per-installation token so tablet-only developers can register it
            // without needing Android Studio/ADB Logcat. This token exists only in debug builds.
            val debugToken = suppliedDebugToken
                ?: prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
                ?: createLocalDebugToken()
            check(prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()) {
                "Could not persist the local App Check debug token."
            }
            Log.d(TAG, "A device-specific App Check debug token is ready for Firebase Console registration.")

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            FirebaseRuntimeStatus(
                state = FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED,
                isConfigResourcePresent = hasConfigResources,
                isDefaultAppInitialized = true,
                isAppCheckInstalled = true,
                appCheckMode = AppCheckProviderMode.DEBUG_FACTORY,
                hasDebugTokenExtra = suppliedDebugToken != null,
                diagnosticSummary = "Firebase initialized with a device-specific debug App Check token. Register it in Firebase Console before using Cloud AI."
            )
        } else {
            val siteKey = resolveOptionalStringResource(context, RECAPTCHA_SITE_KEY_RES)
            if (!siteKey.isNullOrBlank()) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                )
                Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                FirebaseRuntimeStatus(
                    state = FirebaseAvailabilityState.CONFIGURED_AND_INITIALIZED,
                    isConfigResourcePresent = hasConfigResources,
                    isDefaultAppInitialized = true,
                    isAppCheckInstalled = true,
                    appCheckMode = AppCheckProviderMode.RECAPTCHA_RELEASE,
                    hasDebugTokenExtra = false,
                    diagnosticSummary = "Firebase initialized with release reCAPTCHA App Check provider."
                )
            } else {
                Log.e(TAG, "recaptcha_site_key string resource is missing or blank in release build.")
                FirebaseRuntimeStatus(
                    state = FirebaseAvailabilityState.INITIALIZATION_FAILED,
                    isConfigResourcePresent = hasConfigResources,
                    isDefaultAppInitialized = true,
                    isAppCheckInstalled = false,
                    appCheckMode = AppCheckProviderMode.NONE,
                    hasDebugTokenExtra = false,
                    diagnosticSummary = "Release reCAPTCHA App Check site key is missing; Cloud AI is disabled."
                )
            }
        }
        FirebaseRuntimeRegistry.update(status)
        status
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        val failed = FirebaseRuntimeStatus(
            state = FirebaseAvailabilityState.INITIALIZATION_FAILED,
            isConfigResourcePresent = false,
            isDefaultAppInitialized = false,
            isAppCheckInstalled = false,
            appCheckMode = AppCheckProviderMode.NONE,
            hasDebugTokenExtra = false,
            diagnosticSummary = "Firebase initialization failed (${e.javaClass.simpleName}). Local app features remain available."
        )
        FirebaseRuntimeRegistry.update(failed)
        failed
    }
}
