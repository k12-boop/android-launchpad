package com.example.data.network

import com.example.BuildConfig
import com.example.data.model.StoredClassConnectEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class BbbCreatedMeeting(
    val meetingId: String,
    val moderatorJoinUrl: String?,
)

/**
 * Secret-free BigBlueButton client for production Android builds.
 * All BBB shared-secret checksum signing occurs exclusively on the Firebase Functions backend proxy.
 */
class BigBlueButtonClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun proxyBaseUrl(): String? =
        BuildConfig.BACKEND_PROXY_URL.trim().trimEnd('/').takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        }

    suspend fun createMeetingViaProxy(
        stableKey: String,
        event: StoredClassConnectEvent,
        hostName: String,
    ): Result<BbbCreatedMeeting> = withContext(Dispatchers.IO) {
        val base = proxyBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("Backend proxy URL is not configured."))

        val bodyJson = JSONObject().apply {
            put("stableKey", stableKey)
            put("title", event.title.take(120))
            put("record", event.bbbRecord)
            put("guestPolicy", event.bbbGuestPolicy)
            put("hostName", hostName.ifBlank { "Instructor" }.take(80))
        }.toString()

        val req = Request.Builder()
            .url("$base/bbb/create")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()

        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "BigBlueButton proxy returned HTTP ${resp.code}"
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                val json = JSONObject(text)
                val mid = json.optString("meetingId").ifBlank { stableKey }
                val modUrl = json.optString("moderatorJoinUrl").takeIf { it.isNotBlank() }
                Result.success(BbbCreatedMeeting(meetingId = mid, moderatorJoinUrl = modUrl))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach BigBlueButton proxy: ${e.message}"))
        }
    }

    suspend fun requestJoinUrlViaProxy(
        stableKey: String,
        fullName: String,
        isModerator: Boolean,
        isGuest: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = proxyBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("Backend proxy URL is not configured."))

        val bodyJson = JSONObject().apply {
            put("stableKey", stableKey)
            put("fullName", fullName.trim().ifEmpty { "Participant" }.take(80))
            put("isModerator", isModerator)
            put("isGuest", isGuest)
        }.toString()

        val req = Request.Builder()
            .url("$base/bbb/join")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()

        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = runCatching { JSONObject(text).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "BigBlueButton join failed (HTTP ${resp.code})"
                    return@withContext Result.failure(IllegalStateException(errMsg))
                }
                val joinUrl = JSONObject(text).optString("joinUrl")
                if (joinUrl.isBlank()) {
                    Result.failure(IllegalStateException("Backend proxy did not return a join URL."))
                } else {
                    Result.success(joinUrl)
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach BigBlueButton proxy: ${e.message}"))
        }
    }
}
