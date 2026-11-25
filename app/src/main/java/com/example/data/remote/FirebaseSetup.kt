package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

private const val TAG_APP_CHECK = "AppCheckInit"
private const val TAG_CRASHLYTICS = "CrashlyticsInit"
private const val PLAY_STORE_PACKAGE = "com.android.vending"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun isInstalledFromGooglePlay(context: Context): Boolean {
  return try {
    val installer =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getInstallerPackageName(context.packageName)
      }
    installer == PLAY_STORE_PACKAGE
  } catch (_: Exception) {
    false
  }
}

fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }

    if (BuildConfig.DEBUG) {
      val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
      if (!debugToken.isNullOrEmpty()) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs =
          context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE,
          )
        // Synchronous commit() is required before DebugAppCheckProviderFactory initializes
        prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
        Log.d(TAG_APP_CHECK, "App Check debug secret configured successfully.")
      } else {
        Log.w(TAG_APP_CHECK, "No debug token found in Intent extra.")
      }

      FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
      )
    } else if (isInstalledFromGooglePlay(context)) {
      FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        PlayIntegrityAppCheckProviderFactory.getInstance()
      )
      Log.d(TAG_APP_CHECK, "PlayIntegrityAppCheckProviderFactory installed for Google Play release.")
    } else {
      val resId =
        context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
      if (resId != 0) {
        val siteKey = context.getString(resId)
        if (siteKey.isNotBlank()) {
          FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
          )
          Log.d(TAG_APP_CHECK, "RecaptchaAppCheckProviderFactory installed for release build.")
        } else {
          Log.e(TAG_APP_CHECK, "recaptcha_site_key resource string is blank.")
        }
      } else {
        Log.e(TAG_APP_CHECK, "recaptcha_site_key string resource not found in package.")
      }
    }
  } catch (e: Exception) {
    Log.e(TAG_APP_CHECK, "Failed to initialize Firebase App Check", e)
  }
}

fun configureCrashlytics(context: Context) {
  try {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }
    val crashlytics = FirebaseCrashlytics.getInstance()
    crashlytics.isCrashlyticsCollectionEnabled = !BuildConfig.DEBUG
    crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
    crashlytics.setCustomKey(
      "install_source",
      if (isInstalledFromGooglePlay(context)) "google_play" else "sideload_or_debug",
    )
    crashlytics.setCustomKey("map_engine", "osmdroid")
  } catch (e: Exception) {
    Log.w(TAG_CRASHLYTICS, "Crashlytics initialization skipped", e)
  }
}

fun setCrashlyticsScreenBreadcrumb(route: String) {
  try {
    val crashlytics = FirebaseCrashlytics.getInstance()
    crashlytics.setCustomKey("active_tab", route)
    crashlytics.log("Navigated to $route")
  } catch (_: Exception) {
    // Ignore when Firebase isn't initialized in unit tests
  }
}

fun recordNonFatalError(tag: String, throwable: Throwable, note: String? = null) {
  try {
    val crashlytics = FirebaseCrashlytics.getInstance()
    crashlytics.setCustomKey("last_error_tag", tag)
    if (!note.isNullOrBlank()) {
      crashlytics.log("$tag: $note")
    }
    crashlytics.recordException(throwable)
  } catch (_: Exception) {
    // Safe fallback if Crashlytics is unavailable
  }
}

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?,
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError =
    causes.firstOrNull { it is FirebaseFirestoreException }
      ?: causes.firstOrNull { it !is CancellationException }
      ?: exception

  val currentUser = FirebaseAuth.getInstance().currentUser

  val providerInfoList =
    currentUser?.providerData?.map { provider ->
      JSONObject().apply {
        put("providerId", provider.providerId)
        put("email", provider.email)
      }
    } ?: emptyList()

  val authInfoJson =
    JSONObject().apply {
      put("userId", currentUser?.uid)
      put("email", currentUser?.email)
      put("emailVerified", currentUser?.isEmailVerified)
      put("tenantId", currentUser?.tenantId)
      put("providerInfo", JSONArray(providerInfoList))
    }

  val errorInfoJson =
    JSONObject().apply {
      put("error", rootError.message ?: rootError.toString())
      put("operationType", operationType.value)
      put("path", path)
      put("authInfo", authInfoJson)
    }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  recordNonFatalError(
    tag = "FirestoreError",
    throwable = rootError,
    note = "${operationType.value} failed on ${path ?: "unknown_path"}",
  )
  return jsonString
}
