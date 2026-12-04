package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasPlannerItem
import com.example.data.model.ClassRecording
import com.example.data.model.CreateClassConnectPayload
import com.example.data.model.CreateClassRecordingPayload
import com.example.data.model.CreatedClassConnectResponse
import com.example.data.model.TeacherPortalData
import com.example.ui.components.CreateEventDialog
import com.example.ui.components.EventTargetOption
import com.example.ui.components.SectionKickerBadge
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherPortalScreen(
    data: TeacherPortalData?,
    recordings: List<ClassRecording>,
    loading: Boolean,
    connected: Boolean,
    onRefresh: () -> Unit,
    onCreateEvent: (CreateClassConnectPayload, (Result<CreatedClassConnectResponse>) -> Unit) -> Unit,
    onDeleteEvent: (CanvasPlannerItem, String) -> Unit,
    onAddRecording: (CreateClassRecordingPayload, (Result<ClassRecording>) -> Unit) -> Unit,
    onDeleteRecording: (String) -> Unit,
    onOpenGuestLobby: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var subTab by remember { mutableStateOf("classes") } // "classes", "calendar", "recordings"
    var createDialogTarget by remember { mutableStateOf<EventTargetOption?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val courseTargets = remember(data?.courses) {
        data?.courses.orEmpty().map { c ->
            EventTargetOption(
                targetType = "course",
                targetId = c.id.toString(),
                label = c.name,
                subtitle = c.courseCode,
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionKickerBadge(text = "TEACHER PORTAL")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (data != null && data.teacherName.isNotBlank()) "Instructor: ${data.teacherName}" else "Teacher Portal",
                            style = MaterialTheme.typography.headlineSmall,
                            color = lp.textPrimary,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("teacher_refresh_button"),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh teacher portal", tint = lp.accentBlue)
                        }
                        if (connected && courseTargets.isNotEmpty()) {
                            Button(
                                onClick = {
                                    createDialogTarget = courseTargets.firstOrNull()
                                    showCreateDialog = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                                modifier = Modifier.testTag("teacher_schedule_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Live Lesson")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = subTab == "classes",
                        onClick = { subTab = "classes" },
                        label = { Text("Classes & Events") },
                        modifier = Modifier.testTag("teacher_tab_classes"),
                    )
                    FilterChip(
                        selected = subTab == "calendar",
                        onClick = { subTab = "calendar" },
                        label = { Text("Calendar") },
                        modifier = Modifier.testTag("teacher_tab_calendar"),
                    )
                    FilterChip(
                        selected = subTab == "recordings",
                        onClick = { subTab = "recordings" },
                        label = { Text("Recordings") },
                        modifier = Modifier.testTag("teacher_tab_recordings"),
                    )
                }
            }
        }

        when {
            !connected -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Connect your Canvas teacher account to schedule BigBlueButton Live Lessons, manage recordings, and view rosters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = lp.textSecondary,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            loading && data == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = lp.accentBlue)
                }
            }
            subTab == "calendar" -> {
                CalendarScreen(
                    items = data?.events.orEmpty(),
                    courses = data?.courses.orEmpty(),
                    canManageEvents = true,
                    onDeleteEvent = onDeleteEvent,
                    onScheduleClick = {
                        createDialogTarget = courseTargets.firstOrNull()
                        showCreateDialog = true
                    },
                )
            }
            subTab == "recordings" -> {
                RecordingsScreen(
                    recordings = recordings,
                    courses = data?.courses.orEmpty(),
                    canManage = true,
                    onAddRecording = onAddRecording,
                    onDeleteRecording = onDeleteRecording,
                )
            }
            else -> {
                // My Classes
                Text(
                    text = "My Classes (${data?.courses?.size ?: 0})",
                    style = MaterialTheme.typography.titleLarge,
                    color = lp.textPrimary,
                )
                if (data?.courses.isNullOrEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = lp.cardBg,
                        border = BorderStroke(1.dp, lp.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No active teacher or TA courses found on this Canvas account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = lp.textSecondary,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        data!!.courses.forEach { c ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = lp.cardBg,
                                border = BorderStroke(1.dp, lp.cardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = c.courseCode.ifBlank { "COURSE" }.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = lp.accentBlue,
                                        )
                                        Text(
                                            text = c.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = lp.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        c.totalStudents?.let { count ->
                                            Text(
                                                text = "$count students enrolled",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = lp.textSecondary,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            createDialogTarget = EventTargetOption("course", c.id.toString(), c.name, c.courseCode)
                                            showCreateDialog = true
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = lp.pillButtonBg,
                                            contentColor = lp.pillButtonFg,
                                        ),
                                        modifier = Modifier.testTag("teacher_course_schedule_${c.id}"),
                                    ) {
                                        Text("Schedule")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Scheduled Live Lessons
                val events = data?.events.orEmpty()
                Text(
                    text = "Scheduled Live Lessons (${events.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = lp.textPrimary,
                )
                if (events.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = lp.cardBg,
                        border = BorderStroke(1.dp, lp.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No scheduled Live Lessons yet. Tap + Live Lesson to create one.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = lp.textSecondary,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        events.forEach { ev ->
                            ScheduledEventCard(
                                event = ev,
                                onJoin = { url -> SafeUrlHelper.openExternalUrl(context, url) },
                                onCopyGuest = { link -> clipboard.setText(AnnotatedString(link)) },
                                onOpenGuestLobby = onOpenGuestLobby,
                                onDelete = onDeleteEvent,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateEventDialog(
            portal = "teacher",
            targets = courseTargets,
            initialTarget = createDialogTarget ?: courseTargets.firstOrNull(),
            bbbConfigured = data?.bbbConfigured ?: false,
            onCreate = onCreateEvent,
            onDismiss = { showCreateDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduledEventCard(
    event: CanvasPlannerItem,
    onJoin: (String) -> Unit,
    onCopyGuest: (String) -> Unit,
    onOpenGuestLobby: (String) -> Unit,
    onDelete: (CanvasPlannerItem, String) -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = event.courseName.ifBlank { "LIVE LESSON" }.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = lp.accentBlue,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = lp.textPrimary,
            )
            Text(
                text = DateTimeUtils.formatDueDateTime(event.startAt ?: event.dueAt),
                style = MaterialTheme.typography.bodySmall,
                color = lp.textSecondary,
            )
            if (!event.repeatSummary.isNullOrBlank()) {
                Text(
                    text = event.repeatSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = lp.accentBlue,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val joinUrl = event.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                    ?: event.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                if (joinUrl != null) {
                    Button(
                        onClick = { onJoin(joinUrl) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = lp.pillButtonBg,
                            contentColor = lp.pillButtonFg,
                        ),
                    ) {
                        Text(if (event.meetingType == "bbb") "Join Room" else "Open")
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                    }
                }
                if (!event.guestJoinUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onCopyGuest(event.guestJoinUrl) },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy Guest")
                    }
                    val token = event.guestJoinUrl.substringAfterLast("/")
                    if (token.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onOpenGuestLobby(token) },
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Guest Lobby")
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onDelete(event, "single") },
                    border = BorderStroke(1.dp, LpRedLive),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = LpRedLive, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = LpRedLive)
                }
                if (!event.seriesId.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onDelete(event, "series") },
                        border = BorderStroke(1.dp, LpRedLive),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Delete Series", color = LpRedLive)
                    }
                }
            }
        }
    }
}
