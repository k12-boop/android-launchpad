package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminPortalData
import com.example.data.model.CanvasPlannerItem
import com.example.data.model.ClassRecording
import com.example.data.model.CreateClassConnectPayload
import com.example.data.model.CreateClassRecordingPayload
import com.example.data.model.CreatedClassConnectResponse
import com.example.ui.components.AdminFeedbackSection
import com.example.ui.components.CreateEventDialog
import com.example.ui.components.EventTargetOption
import com.example.ui.components.SectionKickerBadge
import com.example.ui.theme.LocalLaunchPadColors
import com.example.util.SafeUrlHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPortalScreen(
    data: AdminPortalData?,
    recordings: List<ClassRecording>,
    loading: Boolean,
    connected: Boolean,
    isFirebaseAdmin: Boolean,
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

    var subTab by remember(connected, isFirebaseAdmin) {
        mutableStateOf(if (!connected && isFirebaseAdmin) "feedback" else "overview")
    } // "overview", "calendar", "recordings", "feedback"
    var selectedSubAccountId by remember { mutableStateOf<Long?>(null) }
    var accountMenuOpen by remember { mutableStateOf(false) }
    var teacherSearch by remember { mutableStateOf("") }
    var expandedTeacherIds by remember { mutableStateOf(setOf<Long>()) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var initialTarget by remember { mutableStateOf<EventTargetOption?>(null) }

    val allAccounts = remember(data) {
        (data?.rootAccounts.orEmpty() + data?.subAccounts.orEmpty()).distinctBy { it.id }
    }

    val allTargets = remember(data, allAccounts) {
        buildList {
            allAccounts.forEach { a ->
                add(EventTargetOption("account", a.id.toString(), a.name, "Sub-Account"))
            }
            data?.courses.orEmpty().forEach { c ->
                add(EventTargetOption("course", c.id.toString(), c.name, "Course • ${c.courseCode}"))
            }
            data?.teachers.orEmpty().forEach { t ->
                add(EventTargetOption("user", t.id.toString(), t.name, "Teacher"))
            }
        }
    }

    val filteredTeachers = remember(data?.teachers, selectedSubAccountId, teacherSearch) {
        val q = teacherSearch.trim().lowercase()
        data?.teachers.orEmpty().filter { t ->
            val matchesQuery = q.isEmpty() ||
                t.name.lowercase().contains(q) ||
                t.courseNames.any { it.lowercase().contains(q) }
            val matchesAcc = selectedSubAccountId == null ||
                t.courses.any { it.accountId == selectedSubAccountId }
            matchesQuery && matchesAcc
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
                        SectionKickerBadge(text = "ADMINISTRATION PORTAL")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (data != null && data.adminName.isNotBlank()) "Admin: ${data.adminName}" else "Admin Portal",
                            style = MaterialTheme.typography.headlineSmall,
                            color = lp.textPrimary,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("admin_refresh_button"),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh admin portal", tint = lp.accentBlue)
                        }
                        if (connected && allTargets.isNotEmpty()) {
                            Button(
                                onClick = {
                                    initialTarget = allTargets.firstOrNull()
                                    showCreateDialog = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                                modifier = Modifier.testTag("admin_schedule_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Schedule")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = subTab == "overview",
                        onClick = { subTab = "overview" },
                        label = { Text("Sub-Accounts & Teachers") },
                        modifier = Modifier.testTag("admin_tab_overview"),
                    )
                    FilterChip(
                        selected = subTab == "calendar",
                        onClick = { subTab = "calendar" },
                        label = { Text("Calendar") },
                        modifier = Modifier.testTag("admin_tab_calendar"),
                    )
                    FilterChip(
                        selected = subTab == "recordings",
                        onClick = { subTab = "recordings" },
                        label = { Text("Recordings") },
                        modifier = Modifier.testTag("admin_tab_recordings"),
                    )
                    FilterChip(
                        selected = subTab == "feedback",
                        onClick = { subTab = "feedback" },
                        label = { Text("Feedback") },
                        modifier = Modifier.testTag("admin_tab_feedback"),
                    )
                }
            }
        }

        when {
            subTab == "feedback" -> {
                AdminFeedbackSection()
            }
            !connected -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Connect a Canvas administrator account to manage sub-accounts, instructors, and school-wide Live Lessons, or open the Feedback tab to review user feedback.",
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
                        initialTarget = allTargets.firstOrNull()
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
                // Sub-Account Filter Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Sub-Account Scope (${allAccounts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = lp.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = lp.subtleFill,
                                    border = BorderStroke(1.dp, lp.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { accountMenuOpen = true },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = allAccounts.firstOrNull { it.id == selectedSubAccountId }?.name ?: "All Sub-Accounts",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = lp.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = lp.textSecondary)
                                    }
                                }
                                DropdownMenu(
                                    expanded = accountMenuOpen,
                                    onDismissRequest = { accountMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All Sub-Accounts") },
                                        onClick = {
                                            selectedSubAccountId = null
                                            accountMenuOpen = false
                                        },
                                    )
                                    allAccounts.forEach { acc ->
                                        DropdownMenuItem(
                                            text = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            onClick = {
                                                selectedSubAccountId = acc.id
                                                accountMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                            if (selectedSubAccountId != null) {
                                val selectedAcc = allAccounts.firstOrNull { it.id == selectedSubAccountId }
                                if (selectedAcc != null) {
                                    OutlinedButton(
                                        onClick = {
                                            initialTarget = EventTargetOption("account", selectedAcc.id.toString(), selectedAcc.name, "Sub-Account")
                                            showCreateDialog = true
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Text("+ Event")
                                    }
                                }
                            }
                        }
                    }
                }

                // Teachers Search & Directory
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Teachers (${filteredTeachers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = lp.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = teacherSearch,
                            onValueChange = { teacherSearch = it },
                            placeholder = { Text("Search teachers or courses...") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("admin_teacher_search"),
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        if (filteredTeachers.isEmpty()) {
                            Text(
                                text = "No matching teachers found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = lp.textSecondary,
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                filteredTeachers.take(20).forEach { teacher ->
                                    val expanded = teacher.id in expandedTeacherIds
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = lp.subtleFill,
                                        border = BorderStroke(1.dp, lp.cardBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        expandedTeacherIds = if (expanded) expandedTeacherIds - teacher.id else expandedTeacherIds + teacher.id
                                                    },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = teacher.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = lp.textPrimary,
                                                    )
                                                    Text(
                                                        text = "${teacher.courses.size} course${if (teacher.courses.size == 1) "" else "s"}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = lp.textSecondary,
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            initialTarget = EventTargetOption("user", teacher.id.toString(), teacher.name, "Teacher")
                                                            showCreateDialog = true
                                                        },
                                                        shape = RoundedCornerShape(999.dp),
                                                    ) {
                                                        Text("+ Event", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Icon(
                                                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                        contentDescription = "Expand teacher courses",
                                                        tint = lp.textSecondary,
                                                    )
                                                }
                                            }
                                            if (expanded && teacher.courses.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    teacher.courses.forEach { ref ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            Text(
                                                                text = ref.name,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = lp.textPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                            Text(
                                                                text = ref.courseCode,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = lp.accentBlue,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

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
                            text = "No scheduled Live Lessons yet.",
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
            portal = "admin",
            targets = allTargets,
            initialTarget = initialTarget ?: allTargets.firstOrNull(),
            bbbConfigured = data?.bbbConfigured ?: false,
            onCreate = onCreateEvent,
            onDismiss = { showCreateDialog = false },
        )
    }
}
