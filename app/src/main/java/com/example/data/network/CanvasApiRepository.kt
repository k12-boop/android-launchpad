package com.example.data.network

import android.net.Uri
import com.example.BuildConfig
import com.example.data.local.LaunchPadPreferences
import com.example.data.local.OAuthSession
import com.example.data.model.AdminPortalData
import com.example.data.model.AdminTeacherCourseRef
import com.example.data.model.AdminTeacherSummary
import com.example.data.model.CanvasConfigStatus
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasDashboardData
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CanvasModule
import com.example.data.model.CanvasModuleItem
import com.example.data.model.CanvasPlannerItem
import com.example.data.model.CanvasProfile
import com.example.data.model.CanvasSubAccount
import com.example.data.model.CanvasUserRoles
import com.example.data.model.ClassRecording
import com.example.data.model.CoachPortalData
import com.example.data.model.CourseTeacher
import com.example.data.model.CreateClassConnectPayload
import com.example.data.model.CreateClassRecordingPayload
import com.example.data.model.CreatedClassConnectResponse
import com.example.data.model.ObserveeStudent
import com.example.data.model.PublicGuestEventInfo
import com.example.data.model.StoredClassConnectEvent
import com.example.data.model.TeacherPortalData
import com.example.ui.theme.CourseSwatchHexes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.SecureRandom
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private data class ProxyConfigSnapshot(
    val configured: Boolean = false,
    val hasOAuth: Boolean = false,
    val hasServerToken: Boolean = false,
    val canvasBaseUrl: String? = null,
    val clientId: String? = null,
    val scopes: String = "",
    val bbbConfigured: Boolean = false,
)

/**
 * Production Canvas repository with zero private credentials bundled in the APK.
 * All OAuth secret exchanges, server-token requests, and BigBlueButton signings route
 * through BuildConfig.BACKEND_PROXY_URL (Firebase Cloud Functions).
 */
class CanvasApiRepository(
    private val prefs: LaunchPadPreferences,
    private val bbbClient: BigBlueButtonClient = BigBlueButtonClient(),
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    companion object {
        const val ANDROID_REDIRECT_URI = "canvaslaunchpad://auth/callback"
        private const val TOKEN_REFRESH_BUFFER_MS = 120_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    @Volatile
    private var pendingOAuthState: String? = null

    @Volatile
    private var cachedProxyConfig: ProxyConfigSnapshot = ProxyConfigSnapshot()

    @Volatile
    private var cachedUserBaseUrl: String? = null

    private fun getProxyBaseUrl(): String? =
        BuildConfig.BACKEND_PROXY_URL.trim().trimEnd('/').takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        }

    fun normalizeCanvasUrl(rawInput: String): String? {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return null
        val withScheme = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        return try {
            val uri = Uri.parse(withScheme)
            val host = uri.host?.lowercase()?.takeIf { it.contains(".") } ?: return null
            if (host == "localhost" ||
                host.startsWith("127.") ||
                host.startsWith("10.") ||
                host.startsWith("192.168.") ||
                host.startsWith("169.254.") ||
                host == "::1"
            ) {
                return null
            }
            "https://$host"
        } catch (_: Exception) {
            null
        }
    }

    fun getValidatedCanvasBaseUrl(): String? {
        val raw = (cachedUserBaseUrl ?: cachedProxyConfig.canvasBaseUrl ?: BuildConfig.CANVAS_BASE_URL).trim()
        return normalizeCanvasUrl(raw)
    }

    suspend fun connectWithPersonalToken(rawBaseUrl: String, rawToken: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeCanvasUrl(rawBaseUrl)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid school Canvas domain (for example, myschool.instructure.com).")
                )
            val token = rawToken.trim()
            if (token.length < 10) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid Canvas access token.")
                )
            }

            val req = Request.Builder()
                .url("$baseUrl/api/v1/users/self/profile")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()

            try {
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val msg = when (resp.code) {
                            401 -> "Invalid or expired Canvas access token."
                            404 -> "Canvas API was not found at $baseUrl."
                            else -> "Canvas rejected the connection (HTTP ${resp.code})."
                        }
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    cachedUserBaseUrl = baseUrl
                    prefs.saveUserCanvasConnection(baseUrl, token)
                    Result.success(Unit)
                }
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Could not reach $baseUrl. Check the school URL and your connection."))
            }
        }

    fun getRedirectUri(): String {
        val pub = BuildConfig.PUBLIC_APP_URL.trim().trimEnd('/')
        return if (pub.startsWith("https://") || pub.startsWith("http://")) {
            "$pub/auth/callback"
        } else {
            ANDROID_REDIRECT_URI
        }
    }

    private fun fetchProxyConfig(): ProxyConfigSnapshot {
        val proxyUrl = getProxyBaseUrl() ?: return ProxyConfigSnapshot()
        return try {
            val req = Request.Builder()
                .url("$proxyUrl/canvas/config")
                .header("Accept", "application/json")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return ProxyConfigSnapshot()
                val json = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" })
                ProxyConfigSnapshot(
                    configured = json.optBoolean("configured", false),
                    hasOAuth = json.optBoolean("hasOAuth", false),
                    hasServerToken = json.optBoolean("hasPersonalToken", false),
                    canvasBaseUrl = json.optString("canvasBaseUrl").takeIf { it.isNotBlank() },
                    clientId = json.optString("clientId").takeIf { it.isNotBlank() },
                    scopes = json.optString("scopes", ""),
                    bbbConfigured = json.optBoolean("bbbConfigured", false),
                )
            }
        } catch (_: Exception) {
            ProxyConfigSnapshot()
        }
    }

    suspend fun getConfigStatus(): CanvasConfigStatus = withContext(Dispatchers.IO) {
        val proxyCfg = fetchProxyConfig()
        cachedProxyConfig = proxyCfg

        val userConn = prefs.getUserCanvasConnection()
        cachedUserBaseUrl = userConn?.first

        val baseUrl = getValidatedCanvasBaseUrl()
        val domain = baseUrl?.let { Uri.parse(it).host }
        val hasOAuth = proxyCfg.hasOAuth
        val hasServerToken = proxyCfg.hasServerToken
        val hasUserPersonal = userConn != null
        val configured = baseUrl != null && (hasOAuth || hasServerToken || hasUserPersonal)
        val oauthSession = prefs.getOAuthSession()
        val authenticated = baseUrl != null && (oauthSession != null || hasUserPersonal || hasServerToken)
        val activeSessionType = when {
            oauthSession != null -> "oauth"
            hasUserPersonal -> "personal"
            hasServerToken -> "token"
            else -> "none"
        }
        val authMode = when {
            hasOAuth -> "oauth"
            hasUserPersonal || hasServerToken -> "token"
            else -> "unconfigured"
        }

        var roles = CanvasUserRoles()
        var schoolName: String? = null

        if (authenticated && baseUrl != null) {
            val token = resolveValidAccessToken()
            if (token != null || hasServerToken) {
                val coursesArr = runCatching {
                    canvasGetArray(baseUrl, "/api/v1/courses?enrollment_state=active&include[]=account&per_page=50", token)
                }.getOrNull() ?: JSONArray()
                val accountsArr = runCatching {
                    canvasGetArray(baseUrl, "/api/v1/accounts?per_page=20", token)
                }.getOrNull() ?: JSONArray()
                val observeesArr = runCatching {
                    canvasGetArray(baseUrl, "/api/v1/users/self/observees?per_page=10", token)
                }.getOrNull() ?: JSONArray()

                val isAdmin = accountsArr.length() > 0 && verifyAdminAccounts(baseUrl, accountsArr, token)
                roles = extractRoles(coursesArr, isAdmin, observeesArr)
                schoolName = resolveSchoolName(coursesArr, accountsArr)
            }
        }

        CanvasConfigStatus(
            configured = configured,
            hasOAuth = hasOAuth,
            hasPersonalToken = hasUserPersonal || hasServerToken,
            authMode = authMode,
            authenticated = authenticated,
            activeSessionType = activeSessionType,
            canvasDomain = domain,
            canvasBaseUrl = baseUrl,
            schoolName = schoolName,
            redirectUri = getRedirectUri(),
            bbbConfigured = proxyCfg.bbbConfigured,
            roles = roles,
        )
    }

    fun buildOAuthAuthorizeUrl(): String {
        val baseUrl = getValidatedCanvasBaseUrl()
            ?: throw IllegalStateException("Canvas backend is not configured yet.")
        val clientId = cachedProxyConfig.clientId?.trim().orEmpty()
        if (clientId.isEmpty()) {
            throw IllegalStateException("Canvas OAuth is not configured on the backend.")
        }
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val state = bytes.joinToString("") { "%02x".format(it) }
        pendingOAuthState = state

        val scopes = cachedProxyConfig.scopes.trim()
        val builder = Uri.parse("$baseUrl/login/oauth2/auth").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", ANDROID_REDIRECT_URI)
            .appendQueryParameter("state", state)
        if (scopes.isNotEmpty()) {
            builder.appendQueryParameter("scope", scopes)
        }
        return builder.build().toString()
    }

    suspend fun handleOAuthCallback(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Canvas OAuth error: $error"))
        }
        val code = uri.getQueryParameter("code")
            ?: return@withContext Result.failure(IllegalStateException("Missing OAuth authorization code."))
        val returnedState = uri.getQueryParameter("state")
        if (pendingOAuthState != null && returnedState != pendingOAuthState) {
            return@withContext Result.failure(IllegalStateException("OAuth state mismatch. Please retry."))
        }
        pendingOAuthState = null

        val proxyUrl = getProxyBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("Backend proxy URL is not configured."))

        val payload = JSONObject().apply {
            put("code", code)
            put("redirectUri", ANDROID_REDIRECT_URI)
        }.toString()

        val req = Request.Builder()
            .url("$proxyUrl/canvas/oauth/exchange")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()

        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Token exchange failed (${resp.code})."))
                }
                val json = JSONObject(text)
                val accessToken = json.optString("access_token")
                if (accessToken.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Canvas did not return an access token."))
                }
                val refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() }
                val expiresIn = json.optLong("expires_in", 3300L)
                prefs.saveOAuthSession(
                    OAuthSession(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
                    )
                )
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun disconnectSession() {
        cachedUserBaseUrl = null
        prefs.saveOAuthSession(null)
        prefs.saveUserCanvasConnection(null, null)
    }

    suspend fun fetchDashboard(): CanvasDashboardData = withContext(Dispatchers.IO) {
        val (baseUrl, token) = requireAuth()
        val now = Instant.now()
        val startIso = now.minus(14, ChronoUnit.DAYS).toString()
        val endIso = now.plus(45, ChronoUnit.DAYS).toString()

        val profileObj = runCatching {
            canvasGetObject(baseUrl, "/api/v1/users/self/profile", token)
        }.getOrNull() ?: JSONObject()

        val coursesArr = runCatching {
            canvasGetArray(
                baseUrl,
                "/api/v1/courses?enrollment_state=active&include[]=total_scores&include[]=teachers&include[]=enrollments&include[]=course_image&include[]=term&include[]=account&per_page=100",
                token,
            )
        }.getOrNull() ?: JSONArray()

        val plannerArr = runCatching {
            canvasGetArray(
                baseUrl,
                "/api/v1/planner/items?start_date=${enc(startIso)}&end_date=${enc(endIso)}&per_page=100",
                token,
            )
        }.getOrNull() ?: JSONArray()

        val calEventsArr = runCatching {
            canvasGetArray(
                baseUrl,
                "/api/v1/calendar_events?type=event&start_date=${enc(startIso)}&end_date=${enc(endIso)}&per_page=50",
                token,
            )
        }.getOrNull() ?: JSONArray()

        val upcomingArr = runCatching {
            canvasGetArray(baseUrl, "/api/v1/users/self/upcoming_events", token)
        }.getOrNull() ?: JSONArray()

        val accountsArr = runCatching {
            canvasGetArray(baseUrl, "/api/v1/accounts?per_page=20", token)
        }.getOrNull() ?: JSONArray()

        val observeesArr = runCatching {
            canvasGetArray(baseUrl, "/api/v1/users/self/observees?per_page=10", token)
        }.getOrNull() ?: JSONArray()

        val profile = parseProfile(profileObj)
        val courses = parseCourses(coursesArr, baseUrl)
        val courseNameById = courses.associate { it.id to it.name }
        val isAdmin = accountsArr.length() > 0 && verifyAdminAccounts(baseUrl, accountsArr, token)
        val roles = extractRoles(coursesArr, isAdmin, observeesArr)

        val itemsMap = linkedMapOf<String, CanvasPlannerItem>()
        for (i in 0 until plannerArr.length()) {
            val item = parsePlannerItem(plannerArr.getJSONObject(i), baseUrl, courseNameById)
            itemsMap[item.id] = item
        }
        for (i in 0 until calEventsArr.length()) {
            val ev = parseCalendarEvent(calEventsArr.getJSONObject(i), baseUrl, courseNameById)
            itemsMap.putIfAbsent(ev.id, ev)
        }
        for (i in 0 until upcomingArr.length()) {
            val ev = parseCalendarEvent(upcomingArr.getJSONObject(i), baseUrl, courseNameById)
            itemsMap.putIfAbsent(ev.id, ev)
        }

        val storedEvents = prefs.loadStoredEvents()
        val courseIds = courses.map { it.id }.toSet()
        for (stored in storedEvents) {
            if (stored.courseId == null || stored.courseId in courseIds || roles.isTeacher || roles.isAdmin) {
                itemsMap[stored.id] = stored.toPlannerItem()
            }
        }

        CanvasDashboardData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            schoolName = resolveSchoolName(coursesArr, accountsArr),
            profile = profile,
            roles = roles,
            courses = courses,
            items = itemsMap.values.sortedBy { it.startAt ?: it.dueAt ?: "9999" },
        )
    }

    suspend fun fetchCourseModules(courseId: Long): List<CanvasModule> = withContext(Dispatchers.IO) {
        val (baseUrl, token) = requireAuth()
        val arr = canvasGetArray(baseUrl, "/api/v1/courses/$courseId/modules?include[]=items&per_page=30", token)
        buildList {
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val itemsArr = m.optJSONArray("items") ?: JSONArray()
                val modItems = buildList {
                    for (j in 0 until itemsArr.length()) {
                        val it = itemsArr.getJSONObject(j)
                        add(
                            CanvasModuleItem(
                                id = it.optLong("id", j.toLong()),
                                title = it.optString("title", "Item"),
                                type = it.optString("type", "Page"),
                                htmlUrl = sanitizeCanvasUrl(baseUrl, it.optString("html_url")),
                            )
                        )
                    }
                }
                add(
                    CanvasModule(
                        id = m.optLong("id", i.toLong()),
                        name = m.optString("name", "Module"),
                        position = m.optInt("position", i),
                        items = modItems,
                    )
                )
            }
        }
    }

    suspend fun fetchCoachPortal(): CoachPortalData = withContext(Dispatchers.IO) {
        val (baseUrl, token) = requireAuth()
        val profile = parseProfile(
            runCatching { canvasGetObject(baseUrl, "/api/v1/users/self/profile", token) }.getOrNull() ?: JSONObject()
        )
        val observeesArr = runCatching {
            canvasGetArray(baseUrl, "/api/v1/users/self/observees?per_page=50", token)
        }.getOrNull() ?: JSONArray()

        val now = Instant.now()
        val startIso = now.minus(7, ChronoUnit.DAYS).toString()
        val endIso = now.plus(30, ChronoUnit.DAYS).toString()

        val observees = buildList {
            for (i in 0 until observeesArr.length()) {
                val obs = observeesArr.getJSONObject(i)
                val studentId = obs.optLong("id")
                val name = obs.optString("name", "Student")
                val shortName = obs.optString("short_name").takeIf { it.isNotBlank() } ?: name.substringBefore(" ")
                val studentCoursesArr = runCatching {
                    canvasGetArray(
                        baseUrl,
                        "/api/v1/users/$studentId/courses?enrollment_state=active&include[]=total_scores&include[]=teachers&include[]=course_image&include[]=term&per_page=100",
                        token,
                    )
                }.getOrNull() ?: JSONArray()
                val studentPlannerArr = runCatching {
                    canvasGetArray(
                        baseUrl,
                        "/api/v1/users/$studentId/planner/items?start_date=${enc(startIso)}&end_date=${enc(endIso)}&per_page=60",
                        token,
                    )
                }.getOrNull() ?: JSONArray()
                val studentCalArr = runCatching {
                    canvasGetArray(
                        baseUrl,
                        "/api/v1/users/$studentId/calendar_events?type=event&start_date=${enc(startIso)}&end_date=${enc(endIso)}&per_page=40",
                        token,
                    )
                }.getOrNull() ?: JSONArray()

                val courses = parseCourses(studentCoursesArr, baseUrl)
                val nameMap = courses.associate { it.id to it.name }
                val eventsMap = linkedMapOf<String, CanvasPlannerItem>()
                for (j in 0 until studentPlannerArr.length()) {
                    val item = parsePlannerItem(studentPlannerArr.getJSONObject(j), baseUrl, nameMap)
                    eventsMap[item.id] = item
                }
                for (j in 0 until studentCalArr.length()) {
                    val ev = parseCalendarEvent(studentCalArr.getJSONObject(j), baseUrl, nameMap)
                    eventsMap.putIfAbsent(ev.id, ev)
                }

                add(
                    ObserveeStudent(
                        id = studentId,
                        name = name,
                        shortName = shortName,
                        avatarUrl = obs.optString("avatar_url").takeIf { it.isNotBlank() },
                        courses = courses,
                        events = eventsMap.values.sortedBy { it.startAt ?: it.dueAt ?: "9999" },
                    )
                )
            }
        }

        CoachPortalData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            coachName = profile.shortName.ifBlank { profile.name },
            isObserverRole = observees.isNotEmpty(),
            observees = observees,
        )
    }

    suspend fun fetchTeacherPortal(): TeacherPortalData = withContext(Dispatchers.IO) {
        val (baseUrl, token) = requireAuth()
        val profile = parseProfile(
            runCatching { canvasGetObject(baseUrl, "/api/v1/users/self/profile", token) }.getOrNull() ?: JSONObject()
        )
        val teacherArr = runCatching {
            canvasGetArray(
                baseUrl,
                "/api/v1/courses?enrollment_type=teacher&enrollment_state=active&include[]=total_students&include[]=term&include[]=teachers&include[]=account&per_page=100",
                token,
            )
        }.getOrNull() ?: JSONArray()
        val taArr = runCatching {
            canvasGetArray(
                baseUrl,
                "/api/v1/courses?enrollment_type=ta&enrollment_state=active&include[]=total_students&include[]=term&include[]=teachers&include[]=account&per_page=100",
                token,
            )
        }.getOrNull() ?: JSONArray()

        val courseMap = linkedMapOf<Long, CanvasCourse>()
        parseCourses(teacherArr, baseUrl).forEach { courseMap[it.id] = it }
        parseCourses(taArr, baseUrl).forEach { courseMap.putIfAbsent(it.id, it) }
        val courses = courseMap.values.toList()
        val nameMap = courses.associate { it.id to it.name }

        val now = Instant.now()
        val startIso = now.minus(7, ChronoUnit.DAYS).toString()
        val endIso = now.plus(45, ChronoUnit.DAYS).toString()
        val ctxQuery = courses.take(10).joinToString("&") { "context_codes[]=course_${it.id}" }

        val eventsMap = linkedMapOf<String, CanvasPlannerItem>()
        if (ctxQuery.isNotEmpty()) {
            val calArr = runCatching {
                canvasGetArray(
                    baseUrl,
                    "/api/v1/calendar_events?type=event&start_date=${enc(startIso)}&end_date=${enc(endIso)}&$ctxQuery&per_page=80",
                    token,
                )
            }.getOrNull() ?: JSONArray()
            for (i in 0 until calArr.length()) {
                val ev = parseCalendarEvent(calArr.getJSONObject(i), baseUrl, nameMap)
                eventsMap[ev.id] = ev
            }
        }

        prefs.loadStoredEvents().forEach { stored ->
            eventsMap[stored.id] = stored.toPlannerItem()
        }

        TeacherPortalData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            teacherName = profile.shortName.ifBlank { profile.name },
            isTeacherRole = courses.isNotEmpty(),
            bbbConfigured = cachedProxyConfig.bbbConfigured,
            courses = courses,
            events = eventsMap.values.sortedBy { it.startAt ?: it.dueAt ?: "9999" },
        )
    }

    suspend fun fetchAdminPortal(): AdminPortalData = withContext(Dispatchers.IO) {
        val (baseUrl, token) = requireAuth()
        val profile = parseProfile(
            runCatching { canvasGetObject(baseUrl, "/api/v1/users/self/profile", token) }.getOrNull() ?: JSONObject()
        )
        val accountsArr = runCatching {
            canvasGetArray(baseUrl, "/api/v1/accounts?per_page=100", token)
        }.getOrNull() ?: JSONArray()

        val rootAccounts = buildList {
            for (i in 0 until accountsArr.length()) {
                val a = accountsArr.getJSONObject(i)
                add(
                    CanvasSubAccount(
                        id = a.optLong("id"),
                        name = a.optString("name", "Account"),
                        parentAccountId = a.optLong("parent_account_id").takeIf { it > 0 },
                        rootAccountId = a.optLong("root_account_id").takeIf { it > 0 },
                        workflowState = a.optString("workflow_state", "active"),
                    )
                )
            }
        }

        val subAccounts = mutableListOf<CanvasSubAccount>()
        val coursesMap = linkedMapOf<Long, CanvasCourse>()
        for (root in rootAccounts.take(5)) {
            val subArr = runCatching {
                canvasGetArray(baseUrl, "/api/v1/accounts/${root.id}/sub_accounts?recursive=true&per_page=100", token)
            }.getOrNull() ?: JSONArray()
            for (i in 0 until subArr.length()) {
                val s = subArr.getJSONObject(i)
                subAccounts.add(
                    CanvasSubAccount(
                        id = s.optLong("id"),
                        name = s.optString("name", "Sub-Account"),
                        parentAccountId = s.optLong("parent_account_id").takeIf { it > 0 },
                        rootAccountId = s.optLong("root_account_id").takeIf { it > 0 },
                        workflowState = s.optString("workflow_state", "active"),
                    )
                )
            }
            val accCoursesArr = runCatching {
                canvasGetArray(
                    baseUrl,
                    "/api/v1/accounts/${root.id}/courses?completed=false&include[]=teachers&include[]=total_students&include[]=term&include[]=account&per_page=100",
                    token,
                )
            }.getOrNull() ?: JSONArray()
            parseCourses(accCoursesArr, baseUrl).forEach { coursesMap[it.id] = it }
        }

        val courses = coursesMap.values.toList()
        val teacherCourseRefs = linkedMapOf<Long, MutableList<AdminTeacherCourseRef>>()
        val teacherNames = linkedMapOf<Long, String>()

        for (c in courses) {
            for (t in c.teachers) {
                teacherNames[t.id] = t.name
                teacherCourseRefs.getOrPut(t.id) { mutableListOf() }.add(
                    AdminTeacherCourseRef(
                        id = c.id,
                        name = c.name,
                        courseCode = c.courseCode,
                        accountId = c.accountId,
                        accountName = c.accountName,
                        htmlUrl = c.htmlUrl,
                        totalStudents = c.totalStudents,
                    )
                )
            }
        }

        val teachers = teacherNames.entries.map { (tid, name) ->
            val refs = teacherCourseRefs[tid].orEmpty()
            AdminTeacherSummary(
                id = tid,
                name = name,
                courseIds = refs.map { it.id },
                courseNames = refs.map { it.name },
                courses = refs,
            )
        }.sortedBy { it.name }

        val eventsMap = linkedMapOf<String, CanvasPlannerItem>()
        prefs.loadStoredEvents().forEach { stored ->
            eventsMap[stored.id] = stored.toPlannerItem()
        }

        AdminPortalData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            adminName = profile.shortName.ifBlank { profile.name },
            isAdminRole = rootAccounts.isNotEmpty(),
            bbbConfigured = cachedProxyConfig.bbbConfigured,
            rootAccounts = rootAccounts,
            subAccounts = subAccounts,
            courses = courses,
            teachers = teachers,
            events = eventsMap.values.sortedBy { it.startAt ?: it.dueAt ?: "9999" },
        )
    }

    suspend fun createClassConnectEvent(payload: CreateClassConnectPayload): CreatedClassConnectResponse =
        withContext(Dispatchers.IO) {
            val (baseUrl, token) = requireAuth()
            val profile = parseProfile(
                runCatching { canvasGetObject(baseUrl, "/api/v1/users/self/profile", token) }.getOrNull() ?: JSONObject()
            )
            val hostName = profile.name.ifBlank { "Instructor" }
            val contextCode = when (payload.targetType) {
                "account" -> "account_${payload.targetId}"
                "user" -> "user_${payload.targetId}"
                else -> "course_${payload.targetId}"
            }
            val courseId = if (payload.targetType == "course") payload.targetId.toLongOrNull() else null
            val seriesId = if (payload.occurrences.size > 1) "ser-${UUID.randomUUID().toString().take(8)}" else null
            val guestToken = if (payload.guestEnabled) "gst-${UUID.randomUUID().toString().replace("-", "").take(12)}" else null
            val stableRoomKey = seriesId ?: "room-${UUID.randomUUID().toString().take(12)}"

            val occurrences = if (payload.occurrences.isNotEmpty()) {
                payload.occurrences
            } else {
                listOf(com.example.data.model.EventOccurrence(payload.startAt, payload.endAt))
            }

            var bbbCreated = false
            var bbbError: String? = null
            var moderatorJoinUrl: String? = payload.meetingUrl
            var canvasSynced = true
            var canvasSyncNote: String? = null

            val createdStored = mutableListOf<StoredClassConnectEvent>()
            val existing = prefs.loadStoredEvents().toMutableList()

            for ((idx, occ) in occurrences.withIndex()) {
                val localId = "lp-${UUID.randomUUID().toString().take(10)}"
                var canvasEventId: String? = null
                var htmlUrl = "$baseUrl/calendar"

                val form = FormBody.Builder()
                    .add("calendar_event[context_code]", contextCode)
                    .add("calendar_event[title]", payload.title)
                    .add("calendar_event[start_at]", occ.startAt)
                    .add("calendar_event[end_at]", occ.endAt)
                    .add("calendar_event[description]", payload.description)
                    .add(
                        "calendar_event[location_name]",
                        if (payload.meetingType == "bbb") "BigBlueButton" else "Live Lesson",
                    )
                    .build()

                val postRes = runCatching {
                    canvasPostForm(baseUrl, "/api/v1/calendar_events", form, token)
                }
                if (postRes.isSuccess) {
                    val obj = postRes.getOrNull()
                    canvasEventId = obj?.optLong("id")?.takeIf { it > 0 }?.toString()
                    val returnedUrl = obj?.optString("html_url").orEmpty()
                    if (returnedUrl.isNotBlank()) htmlUrl = sanitizeCanvasUrl(baseUrl, returnedUrl)
                } else {
                    canvasSynced = false
                    canvasSyncNote =
                        "Saved locally in Launch Pad. Canvas calendar API returned: ${postRes.exceptionOrNull()?.message ?: "permission denied"}"
                }

                var stored = StoredClassConnectEvent(
                    id = canvasEventId?.let { "calendar_event-$it" } ?: localId,
                    canvasEventId = canvasEventId,
                    title = payload.title,
                    description = payload.description,
                    courseId = courseId,
                    courseName = payload.targetName,
                    contextCode = contextCode,
                    hostName = hostName,
                    startAt = occ.startAt,
                    endAt = occ.endAt,
                    htmlUrl = htmlUrl,
                    meetingType = payload.meetingType,
                    meetingUrl = payload.meetingUrl,
                    guestEnabled = payload.guestEnabled,
                    guestToken = guestToken,
                    bbbMeetingId = if (payload.meetingType == "bbb") stableRoomKey else null,
                    bbbRecord = payload.bbbRecord,
                    bbbGuestPolicy = payload.bbbGuestPolicy,
                    repeatSummary = payload.repeatSummary,
                    seriesId = seriesId,
                )

                if (idx == 0 && payload.meetingType == "bbb" && cachedProxyConfig.bbbConfigured) {
                    val createRes = bbbClient.createMeetingViaProxy(stableRoomKey, stored, hostName)
                    if (createRes.isSuccess) {
                        bbbCreated = true
                        val created = createRes.getOrNull()
                        if (!created?.moderatorJoinUrl.isNullOrBlank()) {
                            moderatorJoinUrl = created?.moderatorJoinUrl
                            stored = stored.copy(meetingUrl = created?.moderatorJoinUrl)
                        }
                    } else {
                        bbbError = createRes.exceptionOrNull()?.message
                    }
                }

                createdStored.add(stored)
                existing.add(0, stored)
            }

            prefs.saveStoredEvents(existing)

            val plannerEvents = createdStored.map { it.toPlannerItem() }
            val guestJoinUrl = guestToken?.let { "canvaslaunchpad://guest/$it" }

            CreatedClassConnectResponse(
                event = plannerEvents.first(),
                events = plannerEvents,
                createdCount = plannerEvents.size,
                repeatSummary = payload.repeatSummary,
                guestJoinUrl = guestJoinUrl,
                moderatorJoinUrl = moderatorJoinUrl,
                bbbCreated = bbbCreated,
                bbbError = bbbError,
                canvasSynced = canvasSynced,
                canvasSyncNote = canvasSyncNote,
            )
        }

    suspend fun deleteClassConnectEvent(event: CanvasPlannerItem, scope: String): List<String> =
        withContext(Dispatchers.IO) {
            val baseUrl = getValidatedCanvasBaseUrl()
            val token = resolveValidAccessToken()
            val stored = prefs.loadStoredEvents()

            val toDelete = stored.filter { s ->
                s.id == event.id ||
                    (scope == "series" && !event.seriesId.isNullOrBlank() && s.seriesId == event.seriesId)
            }

            val deletedIds = mutableListOf(event.id)
            if (baseUrl != null && (token != null || cachedProxyConfig.hasServerToken)) {
                val canvasIds = buildSet {
                    event.canvasEventId?.let { add(it) }
                    Regex("^calendar_event-(\\d+)$").find(event.id)?.groupValues?.getOrNull(1)?.let { add(it) }
                    toDelete.mapNotNull { it.canvasEventId }.forEach { add(it) }
                }
                for (cid in canvasIds) {
                    runCatching { canvasDelete(baseUrl, "/api/v1/calendar_events/$cid", token) }
                }
            }

            toDelete.forEach { deletedIds.add(it.id) }
            val remaining = stored.filterNot { it.id in deletedIds }
            prefs.saveStoredEvents(remaining)
            deletedIds.distinct()
        }

    suspend fun getGuestEventInfo(token: String): PublicGuestEventInfo = withContext(Dispatchers.IO) {
        val stored = prefs.loadStoredEvents().firstOrNull { it.guestToken == token }
            ?: throw IllegalArgumentException("Guest invitation not found or expired.")
        PublicGuestEventInfo(
            token = token,
            title = stored.title,
            description = stored.description,
            courseName = stored.courseName,
            hostName = stored.hostName,
            startAt = stored.startAt,
            endAt = stored.endAt,
            meetingType = stored.meetingType,
            bbbConfigured = cachedProxyConfig.bbbConfigured,
            hasDirectLink = !stored.meetingUrl.isNullOrBlank(),
            guestPolicy = stored.bbbGuestPolicy,
        )
    }

    suspend fun joinGuestEvent(token: String, fullName: String): String = withContext(Dispatchers.IO) {
        val stored = prefs.loadStoredEvents().firstOrNull { it.guestToken == token }
            ?: throw IllegalArgumentException("Guest invitation not found or expired.")
        if (stored.meetingType == "bbb" && cachedProxyConfig.bbbConfigured && !stored.bbbMeetingId.isNullOrBlank()) {
            val joinRes = bbbClient.requestJoinUrlViaProxy(
                stableKey = stored.bbbMeetingId,
                fullName = fullName,
                isModerator = false,
                isGuest = true,
            )
            if (joinRes.isSuccess) return@withContext joinRes.getOrThrow()
        }
        stored.meetingUrl?.takeIf { it.isNotBlank() }
            ?: stored.htmlUrl.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("No live meeting link is configured for this session.")
    }

    suspend fun loadRecordings(): List<ClassRecording> = prefs.loadRecordings()

    suspend fun addRecording(
        payload: CreateClassRecordingPayload,
        teacherName: String,
        userId: Long,
    ): ClassRecording {
        val rec = ClassRecording(
            id = "rec-${UUID.randomUUID().toString().take(10)}",
            title = payload.title,
            courseId = payload.courseId,
            courseName = payload.courseName,
            recordingUrl = payload.recordingUrl,
            recordedAt = payload.recordedAt,
            notes = payload.notes,
            teacherName = teacherName.ifBlank { "Instructor" },
            createdByUserId = userId,
            createdAt = Instant.now().toString(),
        )
        val current = prefs.loadRecordings().toMutableList()
        current.add(0, rec)
        prefs.saveRecordings(current)
        return rec
    }

    suspend fun deleteRecording(id: String) {
        val next = prefs.loadRecordings().filterNot { it.id == id }
        prefs.saveRecordings(next)
    }

    private suspend fun requireAuth(): Pair<String, String?> {
        val baseUrl = getValidatedCanvasBaseUrl()
            ?: throw IllegalStateException("Canvas backend is not configured yet.")
        val token = resolveValidAccessToken()
        if (token == null && !cachedProxyConfig.hasServerToken) {
            throw IllegalStateException("Not authenticated with Canvas.")
        }
        return baseUrl to token
    }

    private suspend fun resolveValidAccessToken(): String? {
        val session = prefs.getOAuthSession()
        if (session != null) {
            val exp = session.expiresAtMs
            if (exp != null && session.refreshToken != null && System.currentTimeMillis() >= exp - TOKEN_REFRESH_BUFFER_MS) {
                val refreshed = refreshOAuthTokenViaProxy(session.refreshToken)
                if (refreshed != null) {
                    prefs.saveOAuthSession(refreshed)
                    return refreshed.accessToken
                }
            }
            return session.accessToken
        }
        val userConn = prefs.getUserCanvasConnection()
        if (userConn != null) {
            cachedUserBaseUrl = userConn.first
            return userConn.second
        }
        return null
    }

    private fun refreshOAuthTokenViaProxy(refreshToken: String): OAuthSession? {
        val proxyUrl = getProxyBaseUrl() ?: return null
        val body = JSONObject().put("refreshToken", refreshToken).toString()
        val req = Request.Builder()
            .url("$proxyUrl/canvas/oauth/refresh")
            .post(body.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
        return try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val newAccess = json.optString("access_token").takeIf { it.isNotBlank() } ?: return null
                val newRefresh = json.optString("refresh_token").takeIf { it.isNotBlank() } ?: refreshToken
                val expiresIn = json.optLong("expires_in", 3300L)
                OAuthSession(newAccess, newRefresh, System.currentTimeMillis() + expiresIn * 1000L)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildCanvasUrl(baseUrl: String, path: String, token: String?): String {
        val proxyUrl = getProxyBaseUrl()
        val useDirectUserCanvas = !cachedUserBaseUrl.isNullOrBlank() && !token.isNullOrBlank()
        return if (!useDirectUserCanvas && proxyUrl != null && (token == null || cachedProxyConfig.configured)) {
            "$proxyUrl/canvas/proxy$path"
        } else {
            "$baseUrl$path"
        }
    }

    private fun canvasGetObject(baseUrl: String, path: String, token: String?): JSONObject {
        val builder = Request.Builder()
            .url(buildCanvasUrl(baseUrl, path, token))
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        http.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return JSONObject(body.ifBlank { "{}" })
        }
    }

    private fun canvasGetArray(baseUrl: String, path: String, token: String?): JSONArray {
        val builder = Request.Builder()
            .url(buildCanvasUrl(baseUrl, path, token))
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        http.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return if (body.trim().startsWith("[")) JSONArray(body) else JSONArray()
        }
    }

    private fun canvasPostForm(baseUrl: String, path: String, form: FormBody, token: String?): JSONObject {
        val builder = Request.Builder()
            .url(buildCanvasUrl(baseUrl, path, token))
            .post(form)
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        http.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return JSONObject(body.ifBlank { "{}" })
        }
    }

    private fun canvasDelete(baseUrl: String, path: String, token: String?) {
        val builder = Request.Builder()
            .url(buildCanvasUrl(baseUrl, path, token))
            .delete("".toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        http.newCall(builder.build()).execute().close()
    }

    private fun verifyAdminAccounts(baseUrl: String, accountsArr: JSONArray, token: String?): Boolean {
        for (i in 0 until accountsArr.length().coerceAtMost(3)) {
            val accId = accountsArr.getJSONObject(i).optLong("id")
            if (accId <= 0) continue
            val perms = runCatching {
                canvasGetObject(baseUrl, "/api/v1/accounts/$accId/permissions?permissions[]=manage_calendar&permissions[]=read_course_list", token)
            }.getOrNull()
            if (perms != null && (perms.optBoolean("manage_calendar") || perms.optBoolean("read_course_list"))) {
                return true
            }
        }
        return false
    }

    private fun extractRoles(coursesArr: JSONArray, isAdmin: Boolean, observeesArr: JSONArray): CanvasUserRoles {
        var isStudent = false
        var isTeacher = false
        var isCoach = observeesArr.length() > 0
        for (i in 0 until coursesArr.length()) {
            val c = coursesArr.getJSONObject(i)
            val enrollments = c.optJSONArray("enrollments") ?: continue
            for (j in 0 until enrollments.length()) {
                val type = enrollments.getJSONObject(j).optString("type").lowercase()
                when {
                    type.contains("teacher") || type.contains("ta") || type.contains("designer") -> isTeacher = true
                    type.contains("observer") -> isCoach = true
                    type.contains("student") -> isStudent = true
                }
            }
        }
        if (!isStudent && !isTeacher && !isCoach && !isAdmin) isStudent = true
        return CanvasUserRoles(isStudent = isStudent, isCoach = isCoach, isTeacher = isTeacher, isAdmin = isAdmin)
    }

    private fun resolveSchoolName(coursesArr: JSONArray, accountsArr: JSONArray): String? {
        for (i in 0 until accountsArr.length()) {
            val name = accountsArr.getJSONObject(i).optString("name").trim()
            if (name.isNotEmpty()) return name
        }
        for (i in 0 until coursesArr.length()) {
            val accName = coursesArr.getJSONObject(i).optJSONObject("account")?.optString("name")?.trim()
            if (!accName.isNullOrEmpty()) return accName
        }
        return null
    }

    private fun parseProfile(obj: JSONObject): CanvasProfile {
        val name = obj.optString("name", "").trim()
        val shortName = obj.optString("short_name", "").trim().ifEmpty { name.substringBefore(" ") }
        return CanvasProfile(
            id = obj.optLong("id", 0L),
            name = name,
            shortName = shortName,
            avatarUrl = obj.optString("avatar_url").takeIf { it.isNotBlank() },
            primaryEmail = obj.optString("primary_email").takeIf { it.isNotBlank() },
        )
    }

    private fun parseCourses(arr: JSONArray, baseUrl: String): List<CanvasCourse> = buildList {
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            val id = c.optLong("id", 0L)
            val name = c.optString("name", "").trim()
            if (id <= 0 || name.isEmpty()) continue

            var currentScore: Double? = null
            var currentGrade: String? = null
            var role: String? = null
            val enrollments = c.optJSONArray("enrollments")
            if (enrollments != null && enrollments.length() > 0) {
                val enr = enrollments.getJSONObject(0)
                role = enr.optString("type").takeIf { it.isNotBlank() }
                if (enr.has("computed_current_score") && !enr.isNull("computed_current_score")) {
                    currentScore = enr.optDouble("computed_current_score")
                }
                currentGrade = enr.optString("computed_current_grade").takeIf { it.isNotBlank() }
            }

            val teachersArr = c.optJSONArray("teachers") ?: JSONArray()
            val teachers = buildList {
                for (j in 0 until teachersArr.length()) {
                    val t = teachersArr.getJSONObject(j)
                    val tName = t.optString("display_name").ifBlank { t.optString("name") }.trim()
                    if (tName.isNotEmpty()) add(CourseTeacher(t.optLong("id", 0L), tName))
                }
            }

            val accObj = c.optJSONObject("account")
            add(
                CanvasCourse(
                    id = id,
                    name = name,
                    courseCode = c.optString("course_code", ""),
                    htmlUrl = "$baseUrl/courses/$id",
                    currentScore = currentScore,
                    currentGrade = currentGrade,
                    imageUrl = c.optString("image_download_url").takeIf { it.isNotBlank() },
                    termName = c.optJSONObject("term")?.optString("name")?.takeIf { it.isNotBlank() },
                    totalStudents = if (c.has("total_students") && !c.isNull("total_students")) c.optInt("total_students") else null,
                    enrollmentRole = role,
                    accountId = c.optLong("account_id").takeIf { it > 0 },
                    accountName = accObj?.optString("name")?.takeIf { it.isNotBlank() },
                    teachers = teachers,
                    lastAccessedAt = c.optString("last_activity_at").takeIf { it.isNotBlank() },
                    color = CourseSwatchHexes[abs(name.hashCode()) % CourseSwatchHexes.size],
                )
            )
        }
    }

    private fun parsePlannerItem(
        obj: JSONObject,
        baseUrl: String,
        courseNameById: Map<Long, String>,
    ): CanvasPlannerItem {
        val plannable = obj.optJSONObject("plannable") ?: JSONObject()
        val plannableType = obj.optString("plannable_type", "planner_note").lowercase()
        val plannableId = obj.optString("plannable_id", UUID.randomUUID().toString())
        val courseId = obj.optLong("course_id").takeIf { it > 0 }
        val courseName = obj.optString("context_name").takeIf { it.isNotBlank() }
            ?: courseId?.let { courseNameById[it] }
            ?: "General"

        val category = when (plannableType) {
            "calendar_event", "conference" -> CanvasItemCategory.CLASS_CONNECT
            "assignment", "quiz", "assessment_request" -> CanvasItemCategory.ASSIGNMENT
            else -> CanvasItemCategory.LESSON
        }

        val title = plannable.optString("title").ifBlank { plannable.optString("name", "Untitled") }
        val dueAt = plannable.optString("due_at").takeIf { it.isNotBlank() }
            ?: obj.optString("plannable_date").takeIf { it.isNotBlank() }
        val startAt = plannable.optString("start_at").takeIf { it.isNotBlank() } ?: dueAt
        val endAt = plannable.optString("end_at").takeIf { it.isNotBlank() }
        val points = if (plannable.has("points_possible") && !plannable.isNull("points_possible")) {
            plannable.optDouble("points_possible")
        } else null
        val submissions = obj.optJSONObject("submissions")
        val submitted = submissions?.optBoolean("submitted") ?: false

        return CanvasPlannerItem(
            id = "$plannableType-$plannableId",
            title = title,
            courseId = courseId,
            courseName = courseName,
            category = category,
            itemType = plannableType,
            dueAt = dueAt,
            startAt = startAt,
            endAt = endAt,
            pointsPossible = points,
            submitted = submitted,
            htmlUrl = sanitizeCanvasUrl(baseUrl, obj.optString("html_url")),
            canvasEventId = if (plannableType == "calendar_event") plannableId else null,
        )
    }

    private fun parseCalendarEvent(
        obj: JSONObject,
        baseUrl: String,
        courseNameById: Map<Long, String>,
    ): CanvasPlannerItem {
        val idNum = obj.optString("id", UUID.randomUUID().toString())
        val contextCode = obj.optString("context_code", "")
        val courseId = Regex("^course_(\\d+)$").find(contextCode)?.groupValues?.getOrNull(1)?.toLongOrNull()
        val courseName = obj.optString("context_name").takeIf { it.isNotBlank() }
            ?: courseId?.let { courseNameById[it] }
            ?: "Live Lesson"
        val locName = obj.optString("location_name", "")
        val desc = obj.optString("description", "")
        val isBbb = locName.equals("BigBlueButton", ignoreCase = true) || desc.contains("bigbluebutton", ignoreCase = true)
        val firstHref = Regex("href=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(desc)?.groupValues?.getOrNull(1)

        return CanvasPlannerItem(
            id = "calendar_event-$idNum",
            title = obj.optString("title", "Live Session"),
            courseId = courseId,
            courseName = courseName,
            category = CanvasItemCategory.CLASS_CONNECT,
            itemType = "calendar_event",
            dueAt = obj.optString("start_at").takeIf { it.isNotBlank() },
            startAt = obj.optString("start_at").takeIf { it.isNotBlank() },
            endAt = obj.optString("end_at").takeIf { it.isNotBlank() },
            htmlUrl = sanitizeCanvasUrl(baseUrl, obj.optString("html_url")),
            meetingType = if (isBbb) "bbb" else if (firstHref != null) "link" else "none",
            meetingUrl = firstHref,
            contextCode = contextCode,
            canvasEventId = idNum,
        )
    }

    private fun StoredClassConnectEvent.toPlannerItem(): CanvasPlannerItem {
        return CanvasPlannerItem(
            id = id,
            title = title,
            courseId = courseId,
            courseName = courseName,
            category = CanvasItemCategory.CLASS_CONNECT,
            itemType = "calendar_event",
            dueAt = startAt,
            startAt = startAt,
            endAt = endAt,
            htmlUrl = htmlUrl,
            meetingType = meetingType,
            meetingUrl = meetingUrl,
            guestJoinUrl = guestToken?.let { "canvaslaunchpad://guest/$it" },
            hostName = hostName,
            contextCode = contextCode,
            repeatSummary = repeatSummary,
            seriesId = seriesId,
            canvasEventId = canvasEventId,
        )
    }

    private fun sanitizeCanvasUrl(baseUrl: String, raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return baseUrl
        if (trimmed.startsWith("/")) return "$baseUrl$trimmed"
        if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) return trimmed
        return baseUrl
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}
