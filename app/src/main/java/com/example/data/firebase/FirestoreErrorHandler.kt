package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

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
  val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
    ?: causes.firstOrNull { it !is CancellationException }
    ?: exception

  val currentUser = try {
    Firebase.auth.currentUser
  } catch (_: Exception) {
    null
  }

  val providerInfoList = currentUser?.providerData?.map { provider ->
    JSONObject().apply {
      put("providerId", provider.providerId)
      put("email", provider.email)
    }
  } ?: emptyList()

  val authInfoJson = JSONObject().apply {
    put("userId", currentUser?.uid)
    put("email", currentUser?.email)
    put("emailVerified", currentUser?.isEmailVerified)
    put("tenantId", currentUser?.tenantId)
    put("providerInfo", JSONArray(providerInfoList))
  }

  val errorInfoJson = JSONObject().apply {
    put("error", rootError.message ?: rootError.toString())
    put("operationType", operationType.value)
    put("path", path)
    put("authInfo", authInfoJson)
  }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  return jsonString
}

fun toMarathiFirestoreError(error: Throwable): String {
  val msg = error.message.orEmpty()
  return when {
    msg.contains("PERMISSION_DENIED", ignoreCase = true) ->
      "प्रवेश नाकारला: कृपया पुन्हा लॉगिन करून प्रयत्न करा."
    msg.contains("UNAVAILABLE", ignoreCase = true) || msg.contains("network", ignoreCase = true) ->
      "इंटरनेट कनेक्शन उपलब्ध नाही. बदल स्थानिक पातळीवर जतन होतील व ऑनलाइन झाल्यावर सिंक होतील."
    msg.contains("Quota exceeded", ignoreCase = true) ->
      "दैनिक डेटाबेस मर्यादा पूर्ण झाली आहे. कृपया उद्या पुन्हा प्रयत्न करा."
    else -> "डेटा सिंक करताना त्रुटी आली: ${error.localizedMessage ?: "अज्ञात त्रुटी"}"
  }
}
