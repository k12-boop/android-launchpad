package com.example.data.network

import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object IpAddressResolver {
    private val http = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val backendHttp = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val VALID_IP_REGEX = Regex("^[0-9a-fA-F:.]{3,45}$")

    /**
     * Resolves the device's current public IP address (IPv4 or IPv6) for feedback audit logging.
     * Falls back to "unavailable" if the device is offline or the lookup times out.
     */
    suspend fun resolvePublicIp(): String = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "https://api64.ipify.org?format=json",
            "https://api.ipify.org?format=json",
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val raw = resp.body?.string().orEmpty()
                    val ip = JSONObject(raw).optString("ip").trim()
                    if (ip.isNotEmpty() && VALID_IP_REGEX.matches(ip)) {
                        return@withContext ip.take(45)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Try next lookup endpoint
            }
        }
        "unavailable"
    }

    /**
     * Submits guest (no-Google-account) feedback to the Firebase Cloud Functions endpoint,
     * which authoritatively logs the caller's IP address and stores the record in Firestore.
     */
    suspend fun submitGuestFeedbackToBackend(
        categoryKey: String,
        rating: Int,
        message: String,
        submitterLabel: String?,
        screen: String?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val proxyUrl = BuildConfig.BACKEND_PROXY_URL.trim().trimEnd('/')
        if (!proxyUrl.startsWith("https://") && !proxyUrl.startsWith("http://")) {
            return@withContext Result.failure(
                IllegalStateException("Backend feedback endpoint is not configured.")
            )
        }

        val payload = JSONObject().apply {
            put("category", categoryKey)
            put("rating", rating)
            put("message", message.trim())
            put("appVersion", BuildConfig.VERSION_NAME.ifBlank { "1.0.0" }.take(32))
            if (!submitterLabel.isNullOrBlank()) {
                put("submitterLabel", submitterLabel.trim().take(80))
            }
            if (!screen.isNullOrBlank()) {
                put("screen", screen.trim().take(64))
            }
        }.toString()

        val req = Request.Builder()
            .url("$proxyUrl/feedback/submit")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        try {
            backendHttp.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val serverErr = runCatching { JSONObject(text).optString("error") }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                    val friendly = when {
                        serverErr != null -> serverErr
                        resp.code == 404 -> "Guest feedback backend is not deployed yet. Deploy Firebase Functions or switch to Google Account mode."
                        resp.code == 429 -> "Too many submissions from this IP. Please try again in a few minutes."
                        else -> "Unable to submit guest feedback (HTTP ${resp.code})."
                    }
                    Result.failure(IllegalStateException(friendly))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(
                IllegalStateException(
                    "Could not reach the guest feedback server. Make sure Firebase Functions is deployed or use Google Account mode."
                )
            )
        }
    }
}
