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
    }

    @Volatile
    private var pendingOAuthState: String? = null

    fun getValidatedCanvasBaseUrl(): String? {
        val raw = BuildConfig.CANVAS_BASE_URL.trim()
        if (raw.isEmpty()) return null
        val withScheme = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        return try {
            val uri = Uri.parse(withScheme)
            val host = uri.host?.takeIf { it.contains(".") } ?: return null
            "https://$host"
        } catch (_: Exception) {
            null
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

    private fun hasOAuthConfig(): Boolean =
        getValidatedCanvasBaseUrl() != null &&
            BuildConfig.CANVAS_CLIENT_ID.trim().isNotEmpty() &&
            BuildConfig.CANVAS_CLIENT_SECRET.trim().isNotEmpty()

    private fun getPersonalToken(): String? =
        BuildConfig.CANVAS_ACCESS_TOKEN.trim().takeIf { it.isNotEmpty() }

    suspend fun getConfigStatus(): CanvasConfigStatus = withContext(Dispatchers.IO) {
        val baseUrl = getValidatedCanvasBaseUrl()
        val domain = baseUrl?.let { Uri.parse(it).host }
        val hasOAuth = hasOAuthConfig()
        val hasPersonal = getPersonalToken() != null
        val configured = baseUrl != null && (hasOAuth || hasPersonal)
        val oauthSession = prefs.getOAuthSession()
        val activeToken = oauthSession?.accessToken ?: getPersonalToken()
        val authenticated = baseUrl != null && !activeToken.isNullOrBlank()
        val activeSessionType = when {
            oauthSession != null -> "oauth"
            hasPersonal -> "token"
            else -> "none"
        }
        val authMode = when {
            hasOAuth -> "oauth"
            hasPersonal -> "token"
            else -> "unconfigured"
        }

        var roles = CanvasUserRoles()
        var schoolName: String? = null

        if (authenticated && baseUrl != null) {
            val token = resolveValidAccessToken(baseUrl)
            if (token != null) {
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
            hasPersonalToken = hasPersonal,
            authMode = authMode,
            authenticated = authenticated,
            activeSessionType = activeSessionType,
            canvasDomain = domain,
            canvasBaseUrl = baseUrl,
            schoolName = schoolName,
            redirectUri = getRedirectUri(),
            bbbConfigured = bbbClient.getValidatedConfig() != null,
            roles = roles,
        )
    }

    fun buildOAuthAuthorizeUrl(): String {
        val baseUrl = getValidatedCanvasBaseUrl()
            ?: throw IllegalStateException("CANVAS_BASE_URL is not configured.")
        val clientId = BuildConfig.CANVAS_CLIENT_ID.trim()
        if (clientId.isEmpty()) {
            throw IllegalStateException("CANVAS_CLIENT_ID is not configured.")
        }
        val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val state = bytes.joinToString("") { "%02x".format(it) }
        pendingOAuthState = state

        val redirectUri = ANDROID_REDIRECT_URI
        val scopes = BuildConfig.CANVAS_SCOPES.trim()
        val builder = Uri.parse("$baseUrl/login/oauth2/auth").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirectUri)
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

        val baseUrl = getValidatedCanvasBaseUrl()
            ?: return@withContext Result.failure(IllegalStateException("CANVAS_BASE_URL is not configured."))
        val clientId = BuildConfig.CANVAS_CLIENT_ID.trim()
        val clientSecret = BuildConfig.CANVAS_CLIENT_SECRET.trim()

        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .add("redirect_uri", ANDROID_REDIRECT_URI)
            .add("code", code)
            .build()

        val req = Request.Builder()
            .url("$baseUrl/login/oauth2/token")
            .post(form)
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
        prefs.saveOAuthSession(null)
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

        // Merge locally scheduled Live Lesson events
        val storedEvents = prefs.loadStoredEvents()
        val courseIds = courses.map { it.id }.toSet()
        for (stored in storedEvents) {
            if (stored.courseId == null || stored.courseId in courseIds || roles.isTeacher || roles.isAdmin) {
                itemsMap[stored.id] = stored.toPlannerItem(
                    bbbClient = bbbClient,
                    participantName = profile.name.ifBlank { "Student" },
                    isModerator = roles.isTeacher || roles.isAdmin,
                )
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
            eventsMap[stored.id] = stored.toPlannerItem(
                bbbClient = bbbClient,
                participantName = profile.name.ifBlank { "Instructor" },
                isModerator = true,
            )
        }

        TeacherPortalData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            teacherName = profile.shortName.ifBlank { profile.name },
            isTeacherRole = courses.isNotEmpty(),
            bbbConfigured = bbbClient.getValidatedConfig() != null,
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
            eventsMap[stored.id] = stored.toPlannerItem(
                bbbClient = bbbClient,
                participantName = profile.name.ifBlank { "Administrator" },
                isModerator = true,
            )
        }

        AdminPortalData(
            syncedAt = Instant.now().toString(),
            canvasBaseUrl = baseUrl,
            adminName = profile.shortName.ifBlank { profile.name },
            isAdminRole = rootAccounts.isNotEmpty(),
            bbbConfigured = bbbClient.getValidatedConfig() != null,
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
            val bbbConfig = bbbClient.getValidatedConfig()
            val seriesId = if (payload.occurrences.size > 1) "ser-${UUID.randomUUID().toString().take(8)}" else null
            val guestToken = if (payload.guestEnabled) "gst-${UUID.randomUUID().toString().replace("-", "").take(12)}" else null

            val occurrences = if (payload.occurrences.isNotEmpty()) {
                payload.occurrences
            } else {
                listOf(com.example.data.model.EventOccurrence(payload.startAt, payload.endAt))
            }

            var bbbCreated = false
            var bbbError: String? = null
            var canvasSynced = true
            var canvasSyncNote: String? = null

            val createdStored = mutableListOf<StoredClassConnectEvent>()
            val existing = prefs.loadStoredEvents().toMutableList()

            val sharedRoom = if (payload.meetingType == "bbb" && bbbConfig != null) {
                bbbClient.deriveDeterministicRoom(seriesId ?: UUID.randomUUID().toString(), bbbConfig.secret)
            } else null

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

                val stored = StoredClassConnectEvent(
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
                    bbbMeetingId = sharedRoom?.meetingId,
                    bbbAttendeePw = sharedRoom?.attendeePw,
                    bbbModeratorPw = sharedRoom?.moderatorPw,
                    bbbRecord = payload.bbbRecord,
                    bbbGuestPolicy = payload.bbbGuestPolicy,
                    repeatSummary = payload.repeatSummary,
                    seriesId = seriesId,
                )

                if (idx == 0 && payload.meetingType == "bbb" && bbbConfig != null && sharedRoom != null) {
                    val createRes = bbbClient.ensureMeetingCreated(bbbConfig, stored)
                    if (createRes.isSuccess) {
                        bbbCreated = true
                    } else {
                        bbbError = createRes.exceptionOrNull()?.message
                    }
                }

                createdStored.add(stored)
                existing.add(0, stored)
            }

            prefs.saveStoredEvents(existing)

            val plannerEvents = createdStored.map {
                it.toPlannerItem(bbbClient, hostName, isModerator = true)
            }
            val moderatorJoinUrl = if (payload.meetingType == "bbb" && bbbConfig != null && sharedRoom != null) {
                bbbClient.buildJoinUrl(bbbConfig, sharedRoom.meetingId, sharedRoom.moderatorPw, hostName, false)
            } else {
                payload.meetingUrl
            }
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
            val token = baseUrl?.let { resolveValidAccessToken(it) }
            val stored = prefs.loadStoredEvents()

            val toDelete = stored.filter { s ->
                s.id == event.id ||
                    (scope == "series" && !event.seriesId.isNullOrBlank() && s.seriesId == event.seriesId)
            }

            val deletedIds = mutableListOf(event.id)
            if (baseUrl != null && token != null) {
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
            bbbConfigured = bbbClient.getValidatedConfig() != null,
            hasDirectLink = !stored.meetingUrl.isNullOrBlank(),
            guestPolicy = stored.bbbGuestPolicy,
        )
    }

    suspend fun joinGuestEvent(token: String, fullName: String): String = withContext(Dispatchers.IO) {
        val stored = prefs.loadStoredEvents().firstOrNull { it.guestToken == token }
            ?: throw IllegalArgumentException("Guest invitation not found or expired.")
        val bbbConfig = bbbClient.getValidatedConfig()
        if (stored.meetingType == "bbb" && bbbConfig != null && !stored.bbbMeetingId.isNullOrBlank() && !stored.bbbAttendeePw.isNullOrBlank()) {
            bbbClient.ensureMeetingCreated(bbbConfig, stored)
            return@withContext bbbClient.buildJoinUrl(
                config = bbbConfig,
                meetingId = stored.bbbMeetingId,
                password = stored.bbbAttendeePw,
                fullName = fullName,
                isGuest = true,
            )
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

    private suspend fun requireAuth(): Pair<String, String> {
        val baseUrl = getValidatedCanvasBaseUrl()
            ?: throw IllegalStateException("CANVAS_BASE_URL is not configured in Settings → Secrets.")
        val token = resolveValidAccessToken(baseUrl)
            ?: throw IllegalStateException("Not authenticated with Canvas.")
        return baseUrl to token
    }

    private suspend fun resolveValidAccessToken(baseUrl: String): String? {
        val session = prefs.getOAuthSession()
        if (session != null) {
            val exp = session.expiresAtMs
            if (exp != null && session.refreshToken != null && System.currentTimeMillis() >= exp - TOKEN_REFRESH_BUFFER_MS) {
                val refreshed = refreshOAuthToken(baseUrl, session.refreshToken)
                if (refreshed != null) {
                    prefs.saveOAuthSession(refreshed)
                    return refreshed.accessToken
                }
            }
            return session.accessToken
        }
        return getPersonalToken()
    }

    private fun refreshOAuthToken(baseUrl: String, refreshToken: String): OAuthSession? {
        val clientId = BuildConfig.CANVAS_CLIENT_ID.trim()
        val clientSecret = BuildConfig.CANVAS_CLIENT_SECRET.trim()
        if (clientId.isEmpty() || clientSecret.isEmpty()) return null
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .add("refresh_token", refreshToken)
            .build()
        val req = Request.Builder()
            .url("$baseUrl/login/oauth2/token")
            .post(form)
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

    private fun canvasGetObject(baseUrl: String, path: String, token: String): JSONObject {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return JSONObject(body.ifBlank { "{}" })
        }
    }

    private fun canvasGetArray(baseUrl: String, path: String, token: String): JSONArray {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return if (body.trim().startsWith("[")) JSONArray(body) else JSONArray()
        }
    }

    private fun canvasPostForm(baseUrl: String, path: String, form: FormBody, token: String): JSONObject {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .post(form)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Canvas API ${resp.code}: ${resp.message}")
            return JSONObject(body.ifBlank { "{}" })
        }
    }

    private fun canvasDelete(baseUrl: String, path: String, token: String) {
        val req = Request.Builder()
            .url("$baseUrl$path")
            .delete("".toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        http.newCall(req).execute().close()
    }

    private fun verifyAdminAccounts(baseUrl: String, accountsArr: JSONArray, token: String): Boolean {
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

    private fun StoredClassConnectEvent.toPlannerItem(
        bbbClient: BigBlueButtonClient,
        participantName: String,
        isModerator: Boolean,
    ): CanvasPlannerItem {
        val bbbCfg = bbbClient.getValidatedConfig()
        val resolvedMeetingUrl = if (
            meetingType == "bbb" &&
            bbbCfg != null &&
            !bbbMeetingId.isNullOrBlank() &&
            (!bbbModeratorPw.isNullOrBlank() || !bbbAttendeePw.isNullOrBlank())
        ) {
            val pw = if (isModerator) (bbbModeratorPw ?: bbbAttendeePw!!) else (bbbAttendeePw ?: bbbModeratorPw!!)
            bbbClient.buildJoinUrl(bbbCfg, bbbMeetingId, pw, participantName, false)
        } else {
            meetingUrl
        }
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
            meetingUrl = resolvedMeetingUrl,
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
