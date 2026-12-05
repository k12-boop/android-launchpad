package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.audio.BellAudioEngine
import com.example.data.local.LaunchPadPreferences
import com.example.data.local.SavedWeatherLocation
import com.example.data.model.AdminPortalData
import com.example.data.model.CanvasConfigStatus
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasDashboardData
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CanvasModule
import com.example.data.model.CanvasPlannerItem
import com.example.data.model.ClassRecording
import com.example.data.model.CoachPortalData
import com.example.data.model.CreateClassConnectPayload
import com.example.data.model.CreateClassRecordingPayload
import com.example.data.model.CreatedClassConnectResponse
import com.example.data.model.DEFAULT_WIDGET_LAYOUT
import com.example.data.model.LocalWeather
import com.example.data.model.PortalRoute
import com.example.data.model.PublicGuestEventInfo
import com.example.data.model.TeacherPortalData
import com.example.data.model.WidgetInstance
import com.example.data.model.WidgetType
import com.example.data.network.CanvasApiRepository
import com.example.data.network.WeatherService
import com.example.util.DateTimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class LaunchPadUiState(
    val darkMode: Boolean = true,
    val widgets: List<WidgetInstance> = DEFAULT_WIDGET_LAYOUT,
    val editMode: Boolean = false,
    val bellEnabled: Boolean = true,
    val bellRinging: Boolean = false,
    val route: PortalRoute = PortalRoute.STUDENT,
    val guestToken: String? = null,
    val config: CanvasConfigStatus? = null,
    val dashboard: CanvasDashboardData? = null,
    val coachData: CoachPortalData? = null,
    val teacherData: TeacherPortalData? = null,
    val adminData: AdminPortalData? = null,
    val recordings: List<ClassRecording> = emptyList(),
    val loadingDashboard: Boolean = false,
    val loadingPortal: Boolean = false,
    val connectingOAuth: Boolean = false,
    val syncError: String? = null,
    val authError: String? = null,
    val nowMs: Long = System.currentTimeMillis(),
    val activeLiveAlert: CanvasPlannerItem? = null,
    val selectedCourse: CanvasCourse? = null,
    val courseModules: List<CanvasModule> = emptyList(),
    val loadingModules: Boolean = false,
    val modulesError: String? = null,
    val weather: LocalWeather? = null,
    val weatherUnit: String = "F",
    val weatherLoading: Boolean = true,
    val weatherError: String? = null,
    val savedWeatherLoc: SavedWeatherLocation? = null,
    val guestInfo: PublicGuestEventInfo? = null,
    val guestLoading: Boolean = false,
    val guestError: String? = null,
) {
    val allKnownItems: List<CanvasPlannerItem>
        get() {
            val map = linkedMapOf<String, CanvasPlannerItem>()
            dashboard?.items?.forEach { map[it.id] = it }
            teacherData?.events?.forEach { map.putIfAbsent(it.id, it) }
            adminData?.events?.forEach { map.putIfAbsent(it.id, it) }
            coachData?.observees?.forEach { obs ->
                obs.events.forEach { map.putIfAbsent(it.id, it) }
            }
            return map.values.toList()
        }

    val allKnownCourses: List<CanvasCourse>
        get() {
            val map = linkedMapOf<Long, CanvasCourse>()
            dashboard?.courses?.forEach { map[it.id] = it }
            teacherData?.courses?.forEach { map.putIfAbsent(it.id, it) }
            adminData?.courses?.forEach { map.putIfAbsent(it.id, it) }
            return map.values.toList()
        }

    val canManageEvents: Boolean
        get() {
            val r = dashboard?.roles ?: config?.roles
            return r?.isTeacher == true || r?.isAdmin == true
        }
}

class LaunchPadViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = LaunchPadPreferences(application.applicationContext)
    private val repository = CanvasApiRepository(prefs)
    private val weatherService = WeatherService()

    private val _uiState = MutableStateFlow(LaunchPadUiState())
    val uiState: StateFlow<LaunchPadUiState> = _uiState.asStateFlow()

    private val triggeredLiveIds = mutableSetOf<String>()
    private var hasAutoRouted = false
    private var weatherInitialized = false

    init {
        observePreferences()
        observeBellEngine()
        startClockTicker()
        loadInitialData()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            prefs.darkModeFlow.collect { dark ->
                _uiState.update { it.copy(darkMode = dark) }
            }
        }
        viewModelScope.launch {
            prefs.widgetsFlow.collect { list ->
                _uiState.update { it.copy(widgets = list) }
            }
        }
        viewModelScope.launch {
            prefs.bellEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(bellEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            prefs.weatherUnitFlow.collect { unit ->
                _uiState.update { it.copy(weatherUnit = unit) }
            }
        }
        viewModelScope.launch {
            prefs.weatherLocationFlow.collect { loc ->
                _uiState.update { it.copy(savedWeatherLoc = loc) }
                if (!weatherInitialized) {
                    weatherInitialized = true
                    fetchWeatherInternal(loc)
                }
            }
        }
    }

    private fun observeBellEngine() {
        viewModelScope.launch {
            BellAudioEngine.isPlaying.collect { playing ->
                _uiState.update { it.copy(bellRinging = playing) }
            }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _uiState.update { it.copy(nowMs = now) }
                evaluateLiveAlerts(now)
                delay(30_000L)
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val recs = repository.loadRecordings()
            _uiState.update { it.copy(recordings = recs) }
        }
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingDashboard = true, syncError = null) }
            try {
                val cfg = repository.getConfigStatus()
                _uiState.update { it.copy(config = cfg) }
                if (cfg.authenticated) {
                    val data = repository.fetchDashboard()
                    _uiState.update { it.copy(dashboard = data, loadingDashboard = false) }
                    evaluateLiveAlerts(System.currentTimeMillis())

                    if (!hasAutoRouted && _uiState.value.route == PortalRoute.STUDENT) {
                        hasAutoRouted = true
                        val autoRoute = when {
                            data.roles.isAdmin -> PortalRoute.ADMIN
                            data.roles.isTeacher -> PortalRoute.TEACHER
                            data.roles.isCoach -> PortalRoute.COACH
                            else -> null
                        }
                        if (autoRoute != null) {
                            navigate(autoRoute)
                        }
                    } else if (_uiState.value.route in setOf(PortalRoute.COACH, PortalRoute.TEACHER, PortalRoute.ADMIN)) {
                        loadPortalForRoute(_uiState.value.route)
                    }
                } else {
                    _uiState.update { it.copy(dashboard = null, loadingDashboard = false) }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        loadingDashboard = false,
                        syncError = e.message ?: "Unable to sync with Canvas.",
                    )
                }
            }
        }
    }

    private fun evaluateLiveAlerts(nowMs: Long) {
        val state = _uiState.value
        val items = state.allKnownItems
        if (items.isEmpty()) return

        val liveItem = items.firstOrNull { item ->
            if (item.category != CanvasItemCategory.CLASS_CONNECT) return@firstOrNull false
            val startMs = DateTimeUtils.parseIsoToMillis(item.startAt ?: item.dueAt) ?: return@firstOrNull false
            val endMs = DateTimeUtils.parseIsoToMillis(item.endAt) ?: (startMs + 60 * 60 * 1000L)
            nowMs in startMs..endMs
        }

        if (liveItem != null && liveItem.id !in triggeredLiveIds) {
            triggeredLiveIds.add(liveItem.id)
            _uiState.update { it.copy(activeLiveAlert = liveItem) }
            if (state.bellEnabled) {
                BellAudioEngine.play(force = false)
            }
        }
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            prefs.setDarkMode(!_uiState.value.darkMode)
        }
    }

    fun setEditMode(enabled: Boolean) {
        _uiState.update { it.copy(editMode = enabled) }
    }

    fun toggleBellEnabled() {
        viewModelScope.launch {
            val next = !_uiState.value.bellEnabled
            prefs.setBellEnabled(next)
            if (!next) BellAudioEngine.stop()
        }
    }

    fun triggerBellNow() {
        BellAudioEngine.play(force = true)
    }

    fun stopBell() {
        BellAudioEngine.stop()
    }

    fun dismissLiveAlert() {
        BellAudioEngine.stop()
        _uiState.update { it.copy(activeLiveAlert = null) }
    }

    fun navigate(route: PortalRoute, guestToken: String? = null) {
        _uiState.update {
            it.copy(
                route = route,
                guestToken = guestToken ?: if (route == PortalRoute.GUEST) it.guestToken else null,
                editMode = false,
            )
        }
        when (route) {
            PortalRoute.COACH, PortalRoute.TEACHER, PortalRoute.ADMIN -> loadPortalForRoute(route)
            PortalRoute.RECORDINGS -> refreshRecordings()
            PortalRoute.GUEST -> {
                val tok = guestToken ?: _uiState.value.guestToken
                if (!tok.isNullOrBlank()) loadGuestEvent(tok)
            }
            else -> Unit
        }
    }

    fun loadPortalForRoute(route: PortalRoute) {
        if (_uiState.value.config?.authenticated != true) return
        viewModelScope.launch {
            _uiState.update { it.copy(loadingPortal = true, syncError = null) }
            try {
                when (route) {
                    PortalRoute.COACH -> {
                        val data = repository.fetchCoachPortal()
                        _uiState.update { it.copy(coachData = data, loadingPortal = false) }
                    }
                    PortalRoute.TEACHER -> {
                        val data = repository.fetchTeacherPortal()
                        _uiState.update { it.copy(teacherData = data, loadingPortal = false) }
                    }
                    PortalRoute.ADMIN -> {
                        val data = repository.fetchAdminPortal()
                        _uiState.update { it.copy(adminData = data, loadingPortal = false) }
                    }
                    else -> _uiState.update { it.copy(loadingPortal = false) }
                }
                evaluateLiveAlerts(System.currentTimeMillis())
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        loadingPortal = false,
                        syncError = e.message ?: "Failed to load portal data.",
                    )
                }
            }
        }
    }

    fun startOAuthSignIn(onAuthorizeUrl: (String) -> Unit) {
        if (_uiState.value.connectingOAuth) return
        viewModelScope.launch {
            _uiState.update { it.copy(connectingOAuth = true, authError = null) }
            runCatching { repository.prepareOAuthAuthorizeUrl() }
                .onSuccess { url ->
                    _uiState.update { it.copy(connectingOAuth = false) }
                    onAuthorizeUrl(url)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            connectingOAuth = false,
                            authError = err.message ?: "Unable to start Canvas OAuth 2 sign-in.",
                        )
                    }
                }
        }
    }

    fun clearBannerError() {
        _uiState.update { it.copy(authError = null, syncError = null) }
    }

    fun handleDeepLink(uri: Uri) {
        if (uri.scheme != "canvaslaunchpad") return
        when (uri.host) {
            "auth" -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(authError = null, loadingDashboard = true) }
                    val res = repository.handleOAuthCallback(uri)
                    if (res.isSuccess) {
                        hasAutoRouted = false
                        refreshAll()
                    } else {
                        _uiState.update {
                            it.copy(
                                loadingDashboard = false,
                                authError = res.exceptionOrNull()?.message ?: "OAuth sign-in failed.",
                            )
                        }
                    }
                }
            }
            "guest" -> {
                val token = uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
                if (token != null) {
                    navigate(PortalRoute.GUEST, guestToken = token)
                }
            }
        }
    }

    fun disconnectCanvas() {
        viewModelScope.launch {
            repository.disconnectSession()
            hasAutoRouted = false
            _uiState.update {
                it.copy(
                    dashboard = null,
                    coachData = null,
                    teacherData = null,
                    adminData = null,
                    route = PortalRoute.STUDENT,
                )
            }
            refreshAll()
        }
    }

    // Widget Layout Management
    fun addWidget(type: WidgetType) {
        viewModelScope.launch {
            val next = _uiState.value.widgets + WidgetInstance(
                instanceId = "w-${UUID.randomUUID().toString().take(8)}",
                type = type,
            )
            prefs.saveWidgets(next)
        }
    }

    fun replaceWidget(instanceId: String, newType: WidgetType) {
        viewModelScope.launch {
            val next = _uiState.value.widgets.map {
                if (it.instanceId == instanceId) it.copy(type = newType) else it
            }
            prefs.saveWidgets(next)
        }
    }

    fun removeWidget(instanceId: String) {
        viewModelScope.launch {
            val next = _uiState.value.widgets.filterNot { it.instanceId == instanceId }
            prefs.saveWidgets(next.ifEmpty { DEFAULT_WIDGET_LAYOUT })
        }
    }

    fun moveWidget(instanceId: String, delta: Int) {
        viewModelScope.launch {
            val list = _uiState.value.widgets.toMutableList()
            val idx = list.indexOfFirst { it.instanceId == instanceId }
            val target = idx + delta
            if (idx >= 0 && target in list.indices) {
                val item = list.removeAt(idx)
                list.add(target, item)
                prefs.saveWidgets(list)
            }
        }
    }

    fun resetLayout() {
        viewModelScope.launch {
            prefs.saveWidgets(DEFAULT_WIDGET_LAYOUT)
        }
    }

    // Course Detail Drawer / Sheet
    fun selectCourse(course: CanvasCourse?) {
        _uiState.update {
            it.copy(
                selectedCourse = course,
                courseModules = emptyList(),
                modulesError = null,
                loadingModules = course != null,
            )
        }
        if (course != null) {
            viewModelScope.launch {
                try {
                    val mods = repository.fetchCourseModules(course.id)
                    _uiState.update { it.copy(courseModules = mods, loadingModules = false) }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            loadingModules = false,
                            modulesError = e.message ?: "Unable to load course modules.",
                        )
                    }
                }
            }
        }
    }

    // Weather
    fun toggleWeatherUnit() {
        viewModelScope.launch {
            val next = if (_uiState.value.weatherUnit == "F") "C" else "F"
            prefs.setWeatherUnit(next)
        }
    }

    fun refreshWeather() {
        viewModelScope.launch {
            fetchWeatherInternal(_uiState.value.savedWeatherLoc)
        }
    }

    fun searchWeatherLocation(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(weatherLoading = true, weatherError = null) }
            try {
                val w = weatherService.fetchByQuery(trimmed)
                val loc = SavedWeatherLocation(type = "query", query = trimmed)
                prefs.saveWeatherLocation(loc)
                _uiState.update { it.copy(weather = w, weatherLoading = false, savedWeatherLoc = loc) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        weatherLoading = false,
                        weatherError = e.message ?: "Location not found.",
                    )
                }
            }
        }
    }

    fun useGpsLocation(lat: Double, lon: Double) {
        viewModelScope.launch {
            _uiState.update { it.copy(weatherLoading = true, weatherError = null) }
            try {
                val w = weatherService.fetchByCoords(lat, lon)
                val loc = SavedWeatherLocation(type = "coords", lat = lat, lon = lon)
                prefs.saveWeatherLocation(loc)
                _uiState.update { it.copy(weather = w, weatherLoading = false, savedWeatherLoc = loc) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        weatherLoading = false,
                        weatherError = e.message ?: "GPS weather unavailable.",
                    )
                }
            }
        }
    }

    fun resetWeatherAuto() {
        viewModelScope.launch {
            prefs.saveWeatherLocation(null)
            fetchWeatherInternal(null)
        }
    }

    private suspend fun fetchWeatherInternal(saved: SavedWeatherLocation?) {
        _uiState.update { it.copy(weatherLoading = true, weatherError = null) }
        try {
            val result = when {
                saved?.type == "coords" && saved.lat != null && saved.lon != null ->
                    weatherService.fetchByCoords(saved.lat, saved.lon)
                saved?.type == "query" && !saved.query.isNullOrBlank() ->
                    weatherService.fetchByQuery(saved.query)
                else -> weatherService.fetchAuto()
            }
            _uiState.update { it.copy(weather = result, weatherLoading = false) }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    weatherLoading = false,
                    weatherError = e.message ?: "Weather unavailable.",
                )
            }
        }
    }

    // Class Connect Events
    fun createClassConnectEvent(
        payload: CreateClassConnectPayload,
        onResult: (Result<CreatedClassConnectResponse>) -> Unit,
    ) {
        viewModelScope.launch {
            val res = runCatching { repository.createClassConnectEvent(payload) }
            if (res.isSuccess) {
                refreshAll()
            }
            onResult(res)
        }
    }

    fun deleteClassConnectEvent(event: CanvasPlannerItem, scope: String = "single") {
        viewModelScope.launch {
            runCatching {
                repository.deleteClassConnectEvent(event, scope)
            }.onSuccess {
                refreshAll()
            }.onFailure { err ->
                _uiState.update { it.copy(syncError = err.message ?: "Failed to delete event.") }
            }
        }
    }

    // Recordings
    fun refreshRecordings() {
        viewModelScope.launch {
            val list = repository.loadRecordings()
            _uiState.update { it.copy(recordings = list) }
        }
    }

    fun addRecording(
        payload: CreateClassRecordingPayload,
        onResult: (Result<ClassRecording>) -> Unit,
    ) {
        viewModelScope.launch {
            val profile = _uiState.value.dashboard?.profile
            val res = runCatching {
                repository.addRecording(
                    payload = payload,
                    teacherName = profile?.name ?: "Instructor",
                    userId = profile?.id ?: 0L,
                )
            }
            if (res.isSuccess) {
                refreshRecordings()
            }
            onResult(res)
        }
    }

    fun deleteRecording(id: String) {
        viewModelScope.launch {
            repository.deleteRecording(id)
            refreshRecordings()
        }
    }

    // Guest Lobby
    fun loadGuestEvent(token: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(guestLoading = true, guestError = null, guestInfo = null) }
            runCatching { repository.getGuestEventInfo(token.trim()) }
                .onSuccess { info ->
                    _uiState.update { it.copy(guestInfo = info, guestLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            guestLoading = false,
                            guestError = err.message ?: "Guest invite not found.",
                        )
                    }
                }
        }
    }

    fun joinGuestEvent(token: String, fullName: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = runCatching { repository.joinGuestEvent(token.trim(), fullName.trim()) }
            onResult(res)
        }
    }
}
