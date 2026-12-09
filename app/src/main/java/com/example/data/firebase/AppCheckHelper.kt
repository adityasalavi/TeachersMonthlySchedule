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

@Volatile
private var lastLaunchHadIntentDebugToken: Boolean = false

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
        Log.d(TAG, "App Check debug secret configured from launch Intent.")
      } else {
        Log.w(TAG, "No debug token found in Intent extra; keeping stored/local debug secret.")
      }

      FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
      )
      Log.d(TAG, "DebugAppCheckProviderFactory installed.")
    } else {
      val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
      if (resId != 0) {
        val siteKey = context.getString(resId)
        if (siteKey.isNotBlank()) {
          FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
          )
          Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        } else {
          Log.e(TAG, "recaptcha_site_key resource string is blank.")
        }
      } else {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
      }
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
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
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
      DebugAppCheckProviderFactory.getInstance()
    )
    Result.success(trimmed)
  } catch (e: Exception) {
    Log.e(TAG, "Failed saving manual debug token", e)
    Result.failure(e)
  }
}

fun copyDebugTokenToClipboard(context: Context, token: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", token))
}

fun getAppCheckDiagnosticSummary(context: Context): String {
  return if (BuildConfig.DEBUG) {
    val stored = readStoredDebugToken(context)
    val masked = when {
      stored.isNullOrBlank() -> "अद्याप तयार नाही"
      stored.length <= 12 -> stored
      else -> "${stored.take(8)}...${stored.takeLast(4)}"
    }
    val source = when {
      lastLaunchHadIntentDebugToken -> "AI Studio Launch Intent मधून प्राप्त"
      !stored.isNullOrBlank() -> "डिव्हाइसमध्ये जतन केलेला Debug Token"
      else -> "अद्याप स्थानिक Token तयार झालेला नाही"
    }
    "मोड: Debug APK • सद्य स्थिती: $source ($masked). थेट मोबाईलवर APK वापरताना हा डिव्हाइस Token Firebase Console -> App Check (Manage debug tokens) मध्ये नोंदणीकृत असणे आवश्यक आहे."
  } else {
    val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
    val siteKey = if (resId != 0) context.getString(resId) else ""
    if (siteKey.isNotBlank()) {
      "मोड: Release APK • reCAPTCHA Enterprise की सक्रिय आहे."
    } else {
      "मोड: Release APK • चेतावणी: recaptcha_site_key सेट केलेली नाही, त्यामुळे App Check 403 त्रुटी येऊ शकते."
    }
  }
}

