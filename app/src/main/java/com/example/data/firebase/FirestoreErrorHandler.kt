package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

fun logFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providers = JSONArray().apply {
        user?.providerData?.forEach { info ->
            put(
                JSONObject().apply {
                    put("providerId", info.providerId)
                    put("displayName", info.displayName ?: JSONObject.NULL)
                }
            )
        }
    }

    val authInfo = JSONObject().apply {
        put("userId", user?.uid ?: JSONObject.NULL)
        put("emailVerified", user?.isEmailVerified ?: false)
        put("providerInfo", providers)
    }

    val payload = JSONObject().apply {
        put("error", error.message ?: error.toString())
        put("operationType", operationType.name.lowercase())
        put("path", path ?: JSONObject.NULL)
        put("authInfo", authInfo)
    }.toString()

    Log.e("FirestoreError", payload, error)
    return payload
}
