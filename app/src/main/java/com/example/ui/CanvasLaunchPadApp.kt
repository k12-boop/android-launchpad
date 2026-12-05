package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.FeedbackRepository
import com.example.data.model.CanvasPlannerItem
import com.example.data.model.PortalRoute
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.example.ui.components.AddWidgetModal
import com.example.ui.components.CourseDetailSheet
import com.example.ui.components.CreateEventDialog
import com.example.ui.components.EventTargetOption
import com.example.ui.components.FeedbackDialog
import com.example.ui.screens.AdminPortalScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.CoachPortalScreen
import com.example.ui.screens.GuestJoinScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.StudentDashboardContent
import com.example.ui.screens.TeacherPortalScreen
import com.example.ui.theme.CanvasLaunchPadTheme
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpAmberBorder
import com.example.ui.theme.LpLightPrimary
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@Composable
fun CanvasLaunchPadApp(viewModel: LaunchPadViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    CanvasLaunchPadTheme(darkTheme = state.darkMode) {
        LaunchPadShell(
            state = state,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun LaunchPadShell(
    state: LaunchPadUiState,
    viewModel: LaunchPadViewModel,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current

    var widgetModalOpen by remember { mutableStateOf(false) }
    var replaceTargetId by remember { mutableStateOf<String?>(null) }
    var portalsMenuOpen by remember { mutableStateOf(false) }
    var calendarScheduleOpen by remember { mutableStateOf(false) }
    var feedbackDialogOpen by remember { mutableStateOf(false) }
    var currentFirebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentFirebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val roles = state.dashboard?.roles ?: state.config?.roles
    val isTeacher = roles?.isTeacher == true
    val isFirebaseAdmin = FeedbackRepository.isVerifiedAdmin(currentFirebaseUser)
    val isAdmin = roles?.isAdmin == true || isFirebaseAdmin
    val isCoachAutoRedirect = roles?.isCoach == true && !isTeacher && !isAdmin
    val hasStaffPortals = isTeacher || isAdmin
    val homeRoute = if (isCoachAutoRedirect) PortalRoute.COACH else PortalRoute.STUDENT

    BackHandler(enabled = state.route != homeRoute) {
        viewModel.navigate(homeRoute)
    }

    val isStaffPortalRoute = state.route == PortalRoute.TEACHER || state.route == PortalRoute.ADMIN

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(lp.canvasBrush),
    ) {
        val useRail = maxWidth >= 720.dp
        val gridColumns = when {
            maxWidth >= 960.dp -> 2
            maxWidth >= 680.dp -> 2
            else -> 1
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                LaunchPadTopBar(
                    state = state,
                    onGoHome = { viewModel.navigate(homeRoute) },
                    onOpenFeedback = { feedbackDialogOpen = true },
                    onToggleDarkMode = { viewModel.toggleDarkMode() },
                    onConnectCanvas = {
                        viewModel.startOAuthSignIn { url ->
                            SafeUrlHelper.openExternalUrl(context, url)
                        }
                    },
                    onDisconnectCanvas = { viewModel.disconnectCanvas() },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = lp.headerBg,
                        tonalElevation = 0.dp,
                    ) {
                        NavigationBarItem(
                            selected = state.route == homeRoute,
                            onClick = { viewModel.navigate(homeRoute) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Launch Pad") },
                            label = { Text("Launch Pad") },
                            modifier = Modifier.testTag("nav_student"),
                        )
                        NavigationBarItem(
                            selected = state.route == PortalRoute.CALENDAR,
                            onClick = { viewModel.navigate(PortalRoute.CALENDAR) },
                            icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Calendar") },
                            label = { Text("Calendar") },
                            modifier = Modifier.testTag("nav_calendar"),
                        )
                        NavigationBarItem(
                            selected = state.route == PortalRoute.RECORDINGS,
                            onClick = { viewModel.navigate(PortalRoute.RECORDINGS) },
                            icon = { Icon(Icons.Default.VideoLibrary, contentDescription = "Recordings") },
                            label = { Text("Recordings") },
                            modifier = Modifier.testTag("nav_recordings"),
                        )
                        if (isTeacher && isAdmin) {
                            NavigationBarItem(
                                selected = isStaffPortalRoute,
                                onClick = { portalsMenuOpen = true },
                                icon = {
                                    Box {
                                        Icon(Icons.Default.School, contentDescription = "Portals")
                                        StaffPortalsDropdownMenu(
                                            expanded = portalsMenuOpen,
                                            isTeacher = isTeacher,
                                            isAdmin = isAdmin,
                                            onDismiss = { portalsMenuOpen = false },
                                            onSelect = { route ->
                                                portalsMenuOpen = false
                                                viewModel.navigate(route)
                                            },
                                        )
                                    }
                                },
                                label = { Text("Portals") },
                                modifier = Modifier.testTag("nav_portals"),
                            )
                        } else if (isTeacher) {
                            NavigationBarItem(
                                selected = state.route == PortalRoute.TEACHER,
                                onClick = { viewModel.navigate(PortalRoute.TEACHER) },
                                icon = { Icon(Icons.Default.School, contentDescription = "Teacher Portal") },
                                label = { Text("Teacher") },
                                modifier = Modifier.testTag("nav_teacher_portal"),
                            )
                        } else if (isAdmin) {
                            NavigationBarItem(
                                selected = state.route == PortalRoute.ADMIN,
                                onClick = { viewModel.navigate(PortalRoute.ADMIN) },
                                icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = "Admin Portal") },
                                label = { Text("Admin") },
                                modifier = Modifier.testTag("nav_admin_portal"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = lp.headerBg,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = state.route == homeRoute,
                            onClick = { viewModel.navigate(homeRoute) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Launch Pad") },
                            label = { Text("Home") },
                        )
                        NavigationRailItem(
                            selected = state.route == PortalRoute.CALENDAR,
                            onClick = { viewModel.navigate(PortalRoute.CALENDAR) },
                            icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Calendar") },
                            label = { Text("Calendar") },
                        )
                        NavigationRailItem(
                            selected = state.route == PortalRoute.RECORDINGS,
                            onClick = { viewModel.navigate(PortalRoute.RECORDINGS) },
                            icon = { Icon(Icons.Default.VideoLibrary, contentDescription = "Recordings") },
                            label = { Text("Videos") },
                        )
                        if (hasStaffPortals && isTeacher) {
                            NavigationRailItem(
                                selected = state.route == PortalRoute.TEACHER,
                                onClick = { viewModel.navigate(PortalRoute.TEACHER) },
                                icon = { Icon(Icons.Default.School, contentDescription = "Teacher Portal") },
                                label = { Text("Teacher") },
                            )
                        }
                        if (hasStaffPortals && isAdmin) {
                            NavigationRailItem(
                                selected = state.route == PortalRoute.ADMIN,
                                onClick = { viewModel.navigate(PortalRoute.ADMIN) },
                                icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = "Admin Portal") },
                                label = { Text("Admin") },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 1040.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        if (state.loadingDashboard || state.loadingPortal) {
                            LinearProgressIndicator(
                                color = lp.accentBlue,
                                trackColor = Color.Transparent,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Global Live-Event-On-Open Alert Banner
                        state.activeLiveAlert?.let { live ->
                            LiveEventAlertBanner(
                                event = live,
                                ringing = state.bellRinging,
                                onJoin = { url -> SafeUrlHelper.openExternalUrl(context, url) },
                                onRingBell = { viewModel.triggerBellNow() },
                                onStopBell = { viewModel.stopBell() },
                                onDismiss = { viewModel.dismissLiveAlert() },
                            )
                        }

                        // Sync or Auth Error Banner
                        val bannerErr = state.authError ?: state.syncError
                        if (!bannerErr.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = lp.cardBg,
                                border = BorderStroke(1.dp, LpRedLive.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = bannerErr,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LpRedLive,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { viewModel.clearBannerError() }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss error",
                                            tint = LpRedLive,
                                        )
                                    }
                                }
                            }
                        }

                        // Active Route Content
                        when (state.route) {
                            PortalRoute.STUDENT -> StudentDashboardContent(
                                state = state,
                                gridColumns = gridColumns,
                                onRefresh = { viewModel.refreshAll() },
                                onToggleEditMode = { viewModel.setEditMode(!state.editMode) },
                                onResetLayout = { viewModel.resetLayout() },
                                onOpenAddWidget = {
                                    replaceTargetId = null
                                    widgetModalOpen = true
                                },
                                onOpenReplaceWidget = { id ->
                                    replaceTargetId = id
                                    widgetModalOpen = true
                                },
                                onRemoveWidget = { viewModel.removeWidget(it) },
                                onMoveWidget = { id, delta -> viewModel.moveWidget(id, delta) },
                                onSelectCourse = { viewModel.selectCourse(it) },
                                onOpenCalendar = { viewModel.navigate(PortalRoute.CALENDAR) },
                                onOpenRecordings = { viewModel.navigate(PortalRoute.RECORDINGS) },
                                onToggleBellEnabled = { viewModel.toggleBellEnabled() },
                                onRingBell = { viewModel.triggerBellNow() },
                                onStopBell = { viewModel.stopBell() },
                                onToggleWeatherUnit = { viewModel.toggleWeatherUnit() },
                                onRefreshWeather = { viewModel.refreshWeather() },
                                onSearchWeatherLocation = { viewModel.searchWeatherLocation(it) },
                                onUseWeatherGps = { lat, lon -> viewModel.useGpsLocation(lat, lon) },
                                onResetWeatherAuto = { viewModel.resetWeatherAuto() },
                            )

                            PortalRoute.CALENDAR -> CalendarScreen(
                                items = state.allKnownItems,
                                courses = state.allKnownCourses,
                                canManageEvents = state.canManageEvents,
                                onDeleteEvent = { ev, scope -> viewModel.deleteClassConnectEvent(ev, scope) },
                                onScheduleClick = if (state.canManageEvents && state.allKnownCourses.isNotEmpty()) {
                                    { calendarScheduleOpen = true }
                                } else null,
                            )

                            PortalRoute.RECORDINGS -> RecordingsScreen(
                                recordings = state.recordings,
                                courses = state.allKnownCourses,
                                canManage = state.canManageEvents,
                                onAddRecording = { payload, cb -> viewModel.addRecording(payload, cb) },
                                onDeleteRecording = { viewModel.deleteRecording(it) },
                            )

                            PortalRoute.COACH -> CoachPortalScreen(
                                data = state.coachData,
                                loading = state.loadingPortal,
                                connected = state.config?.authenticated == true,
                                columns = gridColumns,
                                onRefresh = { viewModel.loadPortalForRoute(PortalRoute.COACH) },
                                onSelectCourse = { viewModel.selectCourse(it) },
                                onOpenRecordings = { viewModel.navigate(PortalRoute.RECORDINGS) },
                            )

                            PortalRoute.TEACHER -> TeacherPortalScreen(
                                data = state.teacherData,
                                recordings = state.recordings,
                                loading = state.loadingPortal,
                                connected = state.config?.authenticated == true,
                                onRefresh = { viewModel.loadPortalForRoute(PortalRoute.TEACHER) },
                                onCreateEvent = { payload, cb -> viewModel.createClassConnectEvent(payload, cb) },
                                onDeleteEvent = { ev, scope -> viewModel.deleteClassConnectEvent(ev, scope) },
                                onAddRecording = { payload, cb -> viewModel.addRecording(payload, cb) },
                                onDeleteRecording = { viewModel.deleteRecording(it) },
                                onOpenGuestLobby = { tok -> viewModel.navigate(PortalRoute.GUEST, guestToken = tok) },
                            )

                            PortalRoute.ADMIN -> AdminPortalScreen(
                                data = state.adminData,
                                recordings = state.recordings,
                                loading = state.loadingPortal,
                                connected = state.config?.authenticated == true,
                                isFirebaseAdmin = isFirebaseAdmin,
                                onRefresh = { viewModel.loadPortalForRoute(PortalRoute.ADMIN) },
                                onCreateEvent = { payload, cb -> viewModel.createClassConnectEvent(payload, cb) },
                                onDeleteEvent = { ev, scope -> viewModel.deleteClassConnectEvent(ev, scope) },
                                onAddRecording = { payload, cb -> viewModel.addRecording(payload, cb) },
                                onDeleteRecording = { viewModel.deleteRecording(it) },
                                onOpenGuestLobby = { tok -> viewModel.navigate(PortalRoute.GUEST, guestToken = tok) },
                            )

                            PortalRoute.GUEST -> GuestJoinScreen(
                                token = state.guestToken,
                                info = state.guestInfo,
                                loading = state.guestLoading,
                                error = state.guestError,
                                onLookupToken = { viewModel.loadGuestEvent(it) },
                                onJoin = { tok, name, cb -> viewModel.joinGuestEvent(tok, name, cb) },
                            )
                        }

                        Spacer(modifier = Modifier.height(28.dp))
                    }
                }
            }
        }
    }

    // Course Modules Bottom Sheet
    state.selectedCourse?.let { course ->
        CourseDetailSheet(
            course = course,
            modules = state.courseModules,
            loading = state.loadingModules,
            error = state.modulesError,
            onDismiss = { viewModel.selectCourse(null) },
        )
    }

    // Add / Replace Widget Modal
    if (widgetModalOpen) {
        AddWidgetModal(
            isReplaceMode = replaceTargetId != null,
            onSelect = { type ->
                val target = replaceTargetId
                if (target != null) viewModel.replaceWidget(target, type)
                else viewModel.addWidget(type)
                widgetModalOpen = false
                replaceTargetId = null
            },
            onDismiss = {
                widgetModalOpen = false
                replaceTargetId = null
            },
        )
    }

    // Quick Schedule Dialog from Calendar tab
    if (calendarScheduleOpen) {
        val targets = state.allKnownCourses.map { c ->
            EventTargetOption("course", c.id.toString(), c.name, c.courseCode)
        }
        CreateEventDialog(
            portal = if (state.dashboard?.roles?.isAdmin == true) "admin" else "teacher",
            targets = targets,
            initialTarget = targets.firstOrNull(),
            bbbConfigured = state.config?.bbbConfigured == true,
            onCreate = { payload, cb -> viewModel.createClassConnectEvent(payload, cb) },
            onDismiss = { calendarScheduleOpen = false },
        )
    }

    if (feedbackDialogOpen) {
        FeedbackDialog(
            activeScreen = state.route.name,
            onDismiss = { feedbackDialogOpen = false },
        )
    }
}

@Composable
private fun LaunchPadTopBar(
    state: LaunchPadUiState,
    onGoHome: () -> Unit,
    onOpenFeedback: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onConnectCanvas: () -> Unit,
    onDisconnectCanvas: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val schoolName = state.dashboard?.schoolName ?: state.config?.schoolName
    val baseUrl = state.dashboard?.canvasBaseUrl ?: state.config?.canvasBaseUrl
    val authenticated = state.config?.authenticated == true

    Surface(
        color = lp.headerBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onGoHome)
                    .padding(end = 8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LpLightPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.RocketLaunch,
                        contentDescription = "Canvas Launch Pad",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Canvas Launch Pad",
                        style = MaterialTheme.typography.titleMedium,
                        color = lp.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!schoolName.isNullOrBlank()) {
                        Text(
                            text = schoolName,
                            style = MaterialTheme.typography.labelSmall,
                            color = lp.accentBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (authenticated && !baseUrl.isNullOrBlank()) {
                    IconButton(
                        onClick = { SafeUrlHelper.openExternalUrl(context, "${baseUrl.trimEnd('/')}/conversations") },
                        modifier = Modifier.testTag("topbar_inbox_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mail,
                            contentDescription = "Open Canvas Inbox",
                            tint = lp.accentBlue,
                        )
                    }
                }

                IconButton(
                    onClick = onOpenFeedback,
                    modifier = Modifier.testTag("topbar_feedback_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Feedback,
                        contentDescription = "Send Feedback",
                        tint = lp.accentBlue,
                    )
                }

                // Sun / Moon theme toggle pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = lp.subtleFill,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleDarkMode)
                        .testTag("topbar_theme_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.LightMode,
                            contentDescription = "Light mode",
                            tint = if (!state.darkMode) Color(0xFFF59E0B) else lp.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Icon(
                            imageVector = Icons.Default.DarkMode,
                            contentDescription = "Dark mode",
                            tint = if (state.darkMode) lp.accentBlue else lp.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (authenticated && state.config?.activeSessionType == "oauth") {
                    IconButton(
                        onClick = onDisconnectCanvas,
                        modifier = Modifier.testTag("topbar_logout_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Disconnect Canvas",
                            tint = lp.textSecondary,
                        )
                    }
                } else if (!authenticated) {
                    TextButton(
                        onClick = onConnectCanvas,
                        enabled = !state.connectingOAuth,
                        modifier = Modifier.testTag("topbar_connect_button"),
                    ) {
                        if (state.connectingOAuth) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = lp.accentBlue,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Text("Connect", color = lp.accentBlue, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffPortalsDropdownMenu(
    expanded: Boolean,
    isTeacher: Boolean,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSelect: (PortalRoute) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (isTeacher) {
            DropdownMenuItem(
                text = { Text("Teacher Portal") },
                leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                onClick = { onSelect(PortalRoute.TEACHER) },
            )
        }
        if (isAdmin) {
            DropdownMenuItem(
                text = { Text("Admin Portal") },
                leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null) },
                onClick = { onSelect(PortalRoute.ADMIN) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveEventAlertBanner(
    event: CanvasPlannerItem,
    ringing: Boolean,
    onJoin: (String) -> Unit,
    onRingBell: () -> Unit,
    onStopBell: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val joinUrl = event.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
        ?: event.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = lp.amberBg,
        border = BorderStroke(1.5.dp, LpAmberBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("live_event_alert_banner"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Live class alert",
                        tint = LpAmberBorder,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "LIVE NOW • ${event.courseName.ifBlank { "CLASS CONNECT" }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = lp.amberText,
                        )
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = lp.textPrimary,
                        )
                        Text(
                            text = DateTimeUtils.formatDueDateTime(event.startAt ?: event.dueAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = lp.textSecondary,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss live alert", tint = lp.amberText)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (joinUrl != null) {
                    Button(
                        onClick = { onJoin(joinUrl) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LpAmberBorder,
                            contentColor = Color(0xFF111C33),
                        ),
                        modifier = Modifier.testTag("live_alert_join_button"),
                    ) {
                        Text(if (event.meetingType == "bbb") "Join BigBlueButton" else "Join Now", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                OutlinedButton(
                    onClick = if (ringing) onStopBell else onRingBell,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, LpAmberBorder),
                    modifier = Modifier.testTag("live_alert_bell_button"),
                ) {
                    Icon(
                        imageVector = if (ringing) Icons.Default.Stop else Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = lp.amberText,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (ringing) "Stop Bell" else "Ring Bell (15s)", color = lp.amberText)
                }
            }
        }
    }
}
