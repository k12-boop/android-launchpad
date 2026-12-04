package com.example.data.network

import com.example.BuildConfig
import com.example.data.model.StoredClassConnectEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class BbbConfig(
    val apiUrl: String,
    val secret: String,
)

data class BbbRoomCredentials(
    val meetingId: String,
    val attendeePw: String,
    val moderatorPw: String,
)

class BigBlueButtonClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build(),
) {
    companion object {
        private const val DEFAULT_BBB_URL = "https://livelesson.k12onlineacademy.com/bigbluebutton/"
    }

    @Volatile
    private var preferredAlgo: String = "SHA-1"

    fun getValidatedConfig(): BbbConfig? {
        val secret = BuildConfig.BBB_SECRET.trim()
        if (secret.isEmpty()) return null
        val rawUrl = BuildConfig.BBB_URL.trim().ifEmpty { DEFAULT_BBB_URL }.trimEnd('/')
        if (!rawUrl.startsWith("https://")) return null
        val apiUrl = when {
            rawUrl.endsWith("/api") -> rawUrl
            rawUrl.endsWith("/bigbluebutton") -> "$rawUrl/api"
            else -> "$rawUrl/bigbluebutton/api"
        }
        return BbbConfig(apiUrl = apiUrl, secret = secret)
    }

    fun deriveDeterministicRoom(stableKey: String, secret: String): BbbRoomCredentials {
        val meetingHash = hmacSha256Hex("lp-bbb-mid-v1:$stableKey", secret).take(20)
        val attendeePw = hmacSha256Hex("lp-bbb-att-v1:$stableKey", secret).take(16)
        val moderatorPw = hmacSha256Hex("lp-bbb-mod-v1:$stableKey", secret).take(16)
        return BbbRoomCredentials(
            meetingId = "lp-cc-$meetingHash",
            attendeePw = attendeePw,
            moderatorPw = moderatorPw,
        )
    }

    suspend fun ensureMeetingCreated(
        config: BbbConfig,
        event: StoredClassConnectEvent,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val mid = event.bbbMeetingId
        val attPw = event.bbbAttendeePw
        val modPw = event.bbbModeratorPw
        if (mid.isNullOrBlank() || attPw.isNullOrBlank() || modPw.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Missing BigBlueButton room credentials."))
        }

        val params = linkedMapOf(
            "name" to event.title.take(120),
            "meetingID" to mid,
            "attendeePW" to attPw,
            "moderatorPW" to modPw,
            "record" to if (event.bbbRecord) "true" else "false",
            "allowStartStopRecording" to "true",
            "autoStartRecording" to "false",
            "guestPolicy" to event.bbbGuestPolicy,
            "welcome" to "Welcome to ${event.title}",
        )

        val firstAlgo = preferredAlgo
        val firstAttempt = executeCreate(config, params, firstAlgo)
        if (firstAttempt.isSuccess) return@withContext Result.success(Unit)

        val msg = firstAttempt.exceptionOrNull()?.message.orEmpty()
        if (msg.contains("checksum", ignoreCase = true)) {
            val fallback = if (firstAlgo == "SHA-1") "SHA-256" else "SHA-1"
            val retry = executeCreate(config, params, fallback)
            if (retry.isSuccess) {
                preferredAlgo = fallback
                return@withContext Result.success(Unit)
            }
            return@withContext retry
        }
        firstAttempt
    }

    fun buildJoinUrl(
        config: BbbConfig,
        meetingId: String,
        password: String,
        fullName: String,
        isGuest: Boolean = false,
    ): String {
        val params = linkedMapOf(
            "fullName" to fullName.trim().ifEmpty { "Participant" }.take(80),
            "meetingID" to meetingId,
            "password" to password,
            "redirect" to "true",
        )
        if (isGuest) {
            params["guest"] = "true"
        }
        return buildSignedUrl(config, "join", params, preferredAlgo)
    }

    private fun executeCreate(
        config: BbbConfig,
        params: Map<String, String>,
        algo: String,
    ): Result<Unit> {
        return try {
            val url = buildSignedUrl(config, "create", params, algo)
            val req = Request.Builder().url(url).build()
            http.newCall(req).execute().use { resp ->
                val xml = resp.body?.string().orEmpty()
                if (resp.isSuccessful && xml.contains("<returncode>SUCCESS</returncode>")) {
                    Result.success(Unit)
                } else {
                    val key = extractTag(xml, "messageKey").orEmpty()
                    val msg = extractTag(xml, "message")
                        ?: "BigBlueButton returned HTTP ${resp.code} ($key)"
                    Result.failure(IllegalStateException(msg))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach BigBlueButton server: ${e.message}"))
        }
    }

    private fun buildSignedUrl(
        config: BbbConfig,
        method: String,
        params: Map<String, String>,
        algo: String,
    ): String {
        val query = params.entries.joinToString("&") { (k, v) ->
            "${urlEncode(k)}=${urlEncode(v)}"
        }
        val checksum = hashHex("$method$query${config.secret}", algo)
        return "${config.apiUrl}/$method?$query&checksum=$checksum"
    }

    private fun extractTag(xml: String, tag: String): String? {
        val regex = Regex("<$tag>([\\s\\S]*?)</$tag>", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun hashHex(input: String, algo: String): String {
        val bytes = MessageDigest.getInstance(algo).digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hmacSha256Hex(data: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
