package com.example.data.firebase

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val MODE_PREFS_NAME = "mashik_appcheck_mode_prefs"
private const val KEY_EXPLICIT_DEBUG_TOKEN = "explicit_debug_token"

@Volatile
private var lastLaunchHadIntentDebugToken: Boolean = false

@Volatile
private var activeProviderIsDebug: Boolean = false

@Volatile
private var lastForceRefreshAtMillis: Long = 0L

private const val FORCE_REFRESH_COOLDOWN_MILLIS = 30_000L

private fun ensureFirebaseAppInitialized(context: Context): FirebaseApp {
  if (FirebaseApp.getApps(context).isEmpty()) {
    return FirebaseApp.initializeApp(context) ?: FirebaseApp.getInstance()
  }
  return FirebaseApp.getInstance()
}

private fun debugStorePrefs(context: Context): android.content.SharedPreferences {
  val persistenceKey = ensureFirebaseAppInitialized(context).persistenceKey
  return context.getSharedPreferences(
    "$DEBUG_STORE_PREFIX$persistenceKey",
    Context.MODE_PRIVATE,
  )
}

private fun modePrefs(context: Context): android.content.SharedPreferences {
  return context.getSharedPreferences(MODE_PREFS_NAME, Context.MODE_PRIVATE)
}

private fun resolveRecaptchaSiteKey(context: Context): String {
  val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
  if (resId == 0) return ""
  return context.getString(resId).trim()
}

fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    ensureFirebaseAppInitialized(context)

    if (BuildConfig.DEBUG) {
      val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
      lastLaunchHadIntentDebugToken = !debugToken.isNullOrEmpty()
      if (!debugToken.isNullOrEmpty()) {
        // CRITICAL: synchronous commit() avoids race with DebugAppCheckProviderFactory
        debugStorePrefs(context).edit()
          .putString(DEBUG_SECRET_KEY, debugToken)
          .commit()
        modePrefs(context).edit()
          .putBoolean(KEY_EXPLICIT_DEBUG_TOKEN, true)
          .commit()
        FirebaseAppCheck.getInstance().apply {
          installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
          setTokenAutoRefreshEnabled(true)
        }
        activeProviderIsDebug = true
        Log.d(TAG, "DebugAppCheckProviderFactory installed from launch Intent.")
        return
      }

      val hasExplicitManualToken = modePrefs(context).getBoolean(KEY_EXPLICIT_DEBUG_TOKEN, false) &&
        !readStoredDebugToken(context).isNullOrBlank()
      if (hasExplicitManualToken) {
        FirebaseAppCheck.getInstance().apply {
          installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
          setTokenAutoRefreshEnabled(true)
        }
        activeProviderIsDebug = true
        Log.d(TAG, "DebugAppCheckProviderFactory installed using explicit saved debug token.")
        return
      }

      val siteKey = resolveRecaptchaSiteKey(context)
      if (siteKey.isNotBlank()) {
        FirebaseAppCheck.getInstance().apply {
          installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
          setTokenAutoRefreshEnabled(true)
        }
        activeProviderIsDebug = false
        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed automatically for device use.")
      } else {
        FirebaseAppCheck.getInstance().apply {
          installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
          setTokenAutoRefreshEnabled(true)
        }
        activeProviderIsDebug = true
        Log.w(TAG, "recaptcha_site_key missing; falling back to DebugAppCheckProviderFactory.")
      }
    } else {
      val siteKey = resolveRecaptchaSiteKey(context)
      if (siteKey.isNotBlank()) {
        FirebaseAppCheck.getInstance().apply {
          installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
          setTokenAutoRefreshEnabled(true)
        }
        activeProviderIsDebug = false
        Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
      } else {
        activeProviderIsDebug = false
        Log.e(TAG, "recaptcha_site_key string resource not found or blank in release build.")
      }
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
  }
}

fun isUsingDebugAppCheckProvider(): Boolean = activeProviderIsDebug

suspend fun forceRefreshAppCheckToken(context: Context? = null): Result<String> {
  return try {
    if (context != null) {
      ensureFirebaseAppInitialized(context)
    }
    val now = System.currentTimeMillis()
    val elapsed = now - lastForceRefreshAtMillis
    if (lastForceRefreshAtMillis != 0L && elapsed < FORCE_REFRESH_COOLDOWN_MILLIS) {
      val waitSeconds = ((FORCE_REFRESH_COOLDOWN_MILLIS - elapsed + 999L) / 1000L)
      return Result.failure(
        IllegalStateException("App Check रिफ्रेश थंडावा सुरू आहे; $waitSeconds सेकंदांनंतर पुन्हा प्रयत्न करा.")
      )
    }
    lastForceRefreshAtMillis = now
    suspendCancellableCoroutine { cont ->
      FirebaseAppCheck.getInstance()
        .getAppCheckToken(true)
        .addOnSuccessListener { result ->
          if (cont.isActive) {
            val token = result.token
            if (token.isNotBlank()) {
              cont.resume(Result.success(token))
            } else {
              cont.resume(Result.failure(IllegalStateException("App Check टोकन रिकामा प्राप्त झाला.")))
            }
          }
        }
        .addOnFailureListener { err ->
          Log.w(TAG, "Force App Check token refresh failed: ${err.message}", err)
          if (cont.isActive) cont.resume(Result.failure(err))
        }
        .addOnCanceledListener {
          if (cont.isActive) {
            cont.resume(Result.failure(IllegalStateException("App Check टोकन पडताळणी रद्द झाली.")))
          }
        }
    }
  } catch (e: Exception) {
    Log.w(TAG, "forceRefreshAppCheckToken threw exception", e)
    Result.failure(e)
  }
}

fun readStoredDebugToken(context: Context): String? {
  return try {
    debugStorePrefs(context).getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
  } catch (e: Exception) {
    Log.w(TAG, "Unable to read App Check debug secret", e)
    null
  }
}

suspend fun resolveOrGenerateDebugToken(context: Context): String? {
  if (!BuildConfig.DEBUG) return null
  readStoredDebugToken(context)?.let { return it }
  return try {
    ensureFirebaseAppInitialized(context)
    suspendCancellableCoroutine<Unit> { cont ->
      FirebaseAppCheck.getInstance()
        .getAppCheckToken(false)
        .addOnCompleteListener {
          if (cont.isActive) cont.resume(Unit)
        }
    }
    readStoredDebugToken(context)
  } catch (e: Exception) {
    Log.w(TAG, "Failed resolving App Check debug token", e)
    readStoredDebugToken(context)
  }
}

fun saveManualDebugToken(context: Context, rawToken: String): Result<String> {
  if (!BuildConfig.DEBUG) {
    return Result.failure(IllegalStateException("Debug Token फक्त Debug अ‍ॅप आवृत्तीत जतन करता येतो."))
  }
  val trimmed = rawToken.trim()
  if (trimmed.length < 8 || trimmed.any { it.isWhitespace() }) {
    return Result.failure(IllegalArgumentException("कृपया वैध App Check Debug Token (UUID) प्रविष्ट करा."))
  }
  return try {
    ensureFirebaseAppInitialized(context)
    val committed = debugStorePrefs(context).edit()
      .putString(DEBUG_SECRET_KEY, trimmed)
      .commit()
    if (!committed) {
      return Result.failure(IllegalStateException("Debug Token जतन करता आला नाही."))
    }
    modePrefs(context).edit()
      .putBoolean(KEY_EXPLICIT_DEBUG_TOKEN, true)
      .commit()
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
      DebugAppCheckProviderFactory.getInstance()
    )
    activeProviderIsDebug = true
    Result.success(trimmed)
  } catch (e: Exception) {
    Log.e(TAG, "Failed saving manual debug token", e)
    Result.failure(e)
  }
}

fun resetToRecaptchaProvider(context: Context): Boolean {
  return try {
    ensureFirebaseAppInitialized(context)
    modePrefs(context).edit()
      .putBoolean(KEY_EXPLICIT_DEBUG_TOKEN, false)
      .commit()
    val siteKey = resolveRecaptchaSiteKey(context)
    if (siteKey.isNotBlank()) {
      FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
      )
      activeProviderIsDebug = false
      true
    } else {
      false
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed switching to reCAPTCHA App Check provider", e)
    false
  }
}

fun copyDebugTokenToClipboard(context: Context, token: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", token))
}

fun getAppCheckDiagnosticSummary(context: Context): String {
  val siteKeyPresent = resolveRecaptchaSiteKey(context).isNotBlank()
  return when {
    !BuildConfig.DEBUG && siteKeyPresent ->
      "स्थिती: Release आवृत्ती • सर्व उपकरणांसाठी स्वयंचलित reCAPTCHA Enterprise सुरक्षा सक्रिय आहे."
    !BuildConfig.DEBUG ->
      "स्थिती: Release आवृत्ती • चेतावणी: recaptcha_site_key सापडली नाही."
    !activeProviderIsDebug && siteKeyPresent ->
      "स्थिती: सर्व उपकरणांसाठी स्वयंचलित reCAPTCHA Enterprise सुरक्षा सक्रिय आहे (कोणताही Debug Token कॉपी करण्याची गरज नाही)."
    else -> {
      val stored = readStoredDebugToken(context)
      val masked = when {
        stored.isNullOrBlank() -> "अद्याप तयार नाही"
        stored.length <= 12 -> stored
        else -> "${stored.take(8)}...${stored.takeLast(4)}"
      }
      val source = if (lastLaunchHadIntentDebugToken) "AI Studio Launch Intent" else "जतन केलेला Debug Token"
      "स्थिती: Debug Token मोड ($source: $masked)."
    }
  }
}

