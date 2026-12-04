package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CanvasPlannerItem
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpGreenSuccess
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@Composable
fun TodaysFocusWidget(
    items: List<CanvasPlannerItem>,
    courses: List<CanvasCourse>,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(CanvasItemCategory.LESSON) }
    var selectedCourseId by remember { mutableStateOf<Long?>(null) }
    var courseDropdownOpen by remember { mutableStateOf(false) }

    val todaysItems = remember(items, selectedCourseId) {
        items.filter { item ->
            val dateIso = item.startAt ?: item.dueAt
            val isToday = DateTimeUtils.isSameLocalDay(dateIso)
            val matchesCourse = selectedCourseId == null || item.courseId == selectedCourseId
            isToday && matchesCourse
        }
    }

    val lessons = remember(todaysItems) { todaysItems.filter { it.category == CanvasItemCategory.LESSON } }
    val liveLessons = remember(todaysItems) { todaysItems.filter { it.category == CanvasItemCategory.CLASS_CONNECT } }
    val assignments = remember(todaysItems) { todaysItems.filter { it.category == CanvasItemCategory.ASSIGNMENT } }

    val activeItems = when (selectedTab) {
        CanvasItemCategory.LESSON -> lessons
        CanvasItemCategory.CLASS_CONNECT -> liveLessons
        CanvasItemCategory.ASSIGNMENT -> assignments
    }

    val selectedCourseLabel = courses.firstOrNull { it.id == selectedCourseId }?.name ?: "All Courses"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Today's Focus",
                style = MaterialTheme.typography.titleLarge,
                color = lp.textPrimary,
            )

            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lp.subtleFill,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { courseDropdownOpen = true }
                        .testTag("todays_focus_course_filter"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = selectedCourseLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = lp.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Select course",
                            tint = lp.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                DropdownMenu(
                    expanded = courseDropdownOpen,
                    onDismissRequest = { courseDropdownOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("All Courses") },
                        onClick = {
                            selectedCourseId = null
                            courseDropdownOpen = false
                        },
                    )
                    courses.forEach { course ->
                        DropdownMenuItem(
                            text = { Text(course.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                selectedCourseId = course.id
                                courseDropdownOpen = false
                            },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Three-tab bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FocusTabButton(
                label = "Lessons",
                count = lessons.size,
                selected = selectedTab == CanvasItemCategory.LESSON,
                onClick = { selectedTab = CanvasItemCategory.LESSON },
                tag = "focus_tab_lessons",
                modifier = Modifier.weight(1f),
            )
            FocusTabButton(
                label = "Live Lessons",
                count = liveLessons.size,
                selected = selectedTab == CanvasItemCategory.CLASS_CONNECT,
                onClick = { selectedTab = CanvasItemCategory.CLASS_CONNECT },
                tag = "focus_tab_live_lessons",
                modifier = Modifier.weight(1f),
            )
            FocusTabButton(
                label = "Assignments",
                count = assignments.size,
                selected = selectedTab == CanvasItemCategory.ASSIGNMENT,
                onClick = { selectedTab = CanvasItemCategory.ASSIGNMENT },
                tag = "focus_tab_assignments",
                modifier = Modifier.weight(1f),
            )
        }

        HorizontalDivider(
            color = lp.cardBorder,
            modifier = Modifier.padding(vertical = 12.dp),
        )

        if (!connected) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Connect Canvas to view today's live schedule and assignments.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = lp.textSecondary,
                )
            }
        } else if (activeItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                val emptyText = when (selectedTab) {
                    CanvasItemCategory.LESSON -> "No lessons scheduled for today."
                    CanvasItemCategory.CLASS_CONNECT -> "No Live Lessons scheduled for today."
                    CanvasItemCategory.ASSIGNMENT -> "No assignments due today."
                }
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = lp.textSecondary,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                activeItems.take(8).forEach { item ->
                    val targetUrl = item.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                        ?: item.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = lp.itemFill,
                        border = BorderStroke(1.dp, lp.itemBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = targetUrl != null) {
                                SafeUrlHelper.openExternalUrl(context, targetUrl)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.courseName.uppercase().ifBlank { "CANVAS" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lp.accentBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.submitted) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Submitted",
                                            tint = LpGreenSuccess,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    if (item.meetingType == "bbb") {
                                        Icon(
                                            imageVector = Icons.Default.Videocam,
                                            contentDescription = "BigBlueButton",
                                            tint = lp.accentBlue,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = lp.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val timeStr = DateTimeUtils.formatTimeOnly(item.startAt ?: item.dueAt) ?: "Today"
                                val ptsStr = item.pointsPossible?.let { " • ${it.toInt()} pts" }.orEmpty()
                                Text(
                                    text = "$timeStr$ptsStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lp.textSecondary,
                                )
                            }
                            if (targetUrl != null) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open item",
                                    tint = lp.accentBlue,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusTabButton(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) lp.pillButtonBg else lp.subtleFill,
        border = BorderStroke(1.dp, if (selected) lp.pillButtonBg else lp.cardBorder),
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) lp.pillButtonFg else lp.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (selected) lp.pillButtonFg.copy(alpha = 0.2f)
                        else lp.cardBorder
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) lp.pillButtonFg else lp.textSecondary,
                )
            }
        }
    }
}
