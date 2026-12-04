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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CoachPortalData
import com.example.ui.components.CoursesSection
import com.example.ui.components.SectionKickerBadge
import com.example.ui.components.TodaysFocusWidget
import com.example.ui.components.UpcomingListWidget
import com.example.ui.theme.LocalLaunchPadColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachPortalScreen(
    data: CoachPortalData?,
    loading: Boolean,
    connected: Boolean,
    columns: Int,
    onRefresh: () -> Unit,
    onSelectCourse: (CanvasCourse) -> Unit,
    onOpenRecordings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    var selectedObserveeId by remember { mutableStateOf<Long?>(null) }
    var subTab by remember { mutableStateOf("launchpad") } // "launchpad" or "calendar"

    val activeObservees = remember(data, selectedObserveeId) {
        val all = data?.observees.orEmpty()
        if (selectedObserveeId == null) all else all.filter { it.id == selectedObserveeId }
    }
    val combinedCourses = remember(activeObservees) {
        activeObservees.flatMap { it.courses }.distinctBy { it.id }
    }
    val combinedEvents = remember(activeObservees) {
        activeObservees.flatMap { it.events }.distinctBy { it.id }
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
                        SectionKickerBadge(text = "LEARNING COACH PORTAL")
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (data != null && data.coachName.isNotBlank()) "Welcome, ${data.coachName}" else "Learning Coach Portal",
                            style = MaterialTheme.typography.headlineSmall,
                            color = lp.textPrimary,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("coach_refresh_button"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh coach portal", tint = lp.accentBlue)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Sub-tabs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = subTab == "launchpad",
                        onClick = { subTab = "launchpad" },
                        label = { Text("Launch Pad") },
                        modifier = Modifier.testTag("coach_tab_launchpad"),
                    )
                    FilterChip(
                        selected = subTab == "calendar",
                        onClick = { subTab = "calendar" },
                        label = { Text("Calendar") },
                        modifier = Modifier.testTag("coach_tab_calendar"),
                    )
                }

                if (data != null && data.observees.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Observed Students", style = MaterialTheme.typography.labelMedium, color = lp.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedObserveeId == null,
                            onClick = { selectedObserveeId = null },
                            label = { Text("All Students (${data.observees.size})") },
                        )
                        data.observees.forEach { student ->
                            FilterChip(
                                selected = selectedObserveeId == student.id,
                                onClick = { selectedObserveeId = student.id },
                                label = { Text(student.shortName.ifBlank { student.name }) },
                            )
                        }
                    }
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
                        text = "Connect your Canvas observer account to monitor your student's live lessons, assignments, and grades.",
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
            data != null && data.observees.isEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = lp.accentBlue, modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "No linked student observees were found on this Canvas account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = lp.textSecondary,
                        )
                    }
                }
            }
            subTab == "calendar" -> {
                CalendarScreen(
                    items = combinedEvents,
                    courses = combinedCourses,
                    canManageEvents = false,
                    onDeleteEvent = { _, _ -> },
                )
            }
            else -> {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TodaysFocusWidget(
                        items = combinedEvents,
                        courses = combinedCourses,
                        connected = true,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    UpcomingListWidget(
                        title = "Upcoming Live Lessons",
                        category = CanvasItemCategory.CLASS_CONNECT,
                        items = combinedEvents,
                        courses = combinedCourses,
                        connected = true,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    UpcomingListWidget(
                        title = "Upcoming Assignments",
                        category = CanvasItemCategory.ASSIGNMENT,
                        items = combinedEvents,
                        courses = combinedCourses,
                        connected = true,
                    )
                }

                CoursesSection(
                    courses = combinedCourses,
                    connected = true,
                    columns = columns,
                    onSelectCourse = onSelectCourse,
                    onOpenRecordings = onOpenRecordings,
                )
            }
        }
    }
}
