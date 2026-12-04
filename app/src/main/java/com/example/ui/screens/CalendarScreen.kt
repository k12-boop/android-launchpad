package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CanvasPlannerItem
import com.example.ui.components.rememberColorFromHex
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpRedCoral
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private enum class CalendarMode(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    items: List<CanvasPlannerItem>,
    courses: List<CanvasCourse>,
    canManageEvents: Boolean,
    onDeleteEvent: (CanvasPlannerItem, String) -> Unit,
    onScheduleClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var mode by remember { mutableStateOf(CalendarMode.DAY) }
    var anchorDate by remember { mutableStateOf(LocalDate.now()) }
    var showFilters by remember { mutableStateOf(false) }
    var enabledCategories by remember {
        mutableStateOf(
            setOf(
                CanvasItemCategory.LESSON,
                CanvasItemCategory.CLASS_CONNECT,
                CanvasItemCategory.ASSIGNMENT,
            )
        )
    }
    var selectedCourseId by remember { mutableStateOf<Long?>(null) }
    var selectedEvent by remember { mutableStateOf<CanvasPlannerItem?>(null) }
    var allDayExpanded by remember { mutableStateOf(false) }

    val courseColorMap = remember(courses) {
        courses.associate { it.id to it.color }
    }

    val filteredItems = remember(items, enabledCategories, selectedCourseId) {
        items.filter { item ->
            item.category in enabledCategories &&
                (selectedCourseId == null || item.courseId == selectedCourseId)
        }
    }

    val headerLabel = when (mode) {
        CalendarMode.DAY -> DateTimeUtils.formatFullDayHeader(anchorDate)
        CalendarMode.WEEK -> {
            val start = anchorDate.with(DayOfWeek.SUNDAY).let { if (it.isAfter(anchorDate)) it.minusWeeks(1) else it }
            DateTimeUtils.formatWeekRangeHeader(start, start.plusDays(6))
        }
        CalendarMode.MONTH -> DateTimeUtils.formatMonthYear(anchorDate)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Top controls bar
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Calendar",
                        style = MaterialTheme.typography.headlineSmall,
                        color = lp.textPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showFilters = !showFilters },
                            modifier = Modifier.testTag("calendar_filter_toggle"),
                        ) {
                            Icon(
                                Icons.Default.FilterList,
                                contentDescription = "Toggle calendar filters",
                                tint = if (showFilters) lp.accentBlue else lp.textSecondary,
                            )
                        }
                        if (canManageEvents && onScheduleClick != null) {
                            Button(
                                onClick = onScheduleClick,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                                modifier = Modifier.testTag("calendar_schedule_button"),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Schedule")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Mode Switcher + Today / Prev / Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CalendarMode.entries.forEach { m ->
                            val selected = mode == m
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) lp.pillButtonBg else lp.subtleFill,
                                border = BorderStroke(1.dp, if (selected) lp.pillButtonBg else lp.cardBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { mode = m }
                                    .testTag("calendar_mode_${m.name.lowercase()}"),
                            ) {
                                Text(
                                    text = m.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) lp.pillButtonFg else lp.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = { anchorDate = LocalDate.now() },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("calendar_today_button"),
                        ) {
                            Text("Today", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = {
                                anchorDate = when (mode) {
                                    CalendarMode.DAY -> anchorDate.minusDays(1)
                                    CalendarMode.WEEK -> anchorDate.minusWeeks(1)
                                    CalendarMode.MONTH -> anchorDate.minusMonths(1)
                                }
                            },
                            modifier = Modifier.testTag("calendar_prev_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous", tint = lp.textPrimary)
                        }
                        IconButton(
                            onClick = {
                                anchorDate = when (mode) {
                                    CalendarMode.DAY -> anchorDate.plusDays(1)
                                    CalendarMode.WEEK -> anchorDate.plusWeeks(1)
                                    CalendarMode.MONTH -> anchorDate.plusMonths(1)
                                }
                            },
                            modifier = Modifier.testTag("calendar_next_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = lp.textPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = headerLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = lp.accentBlue,
                )

                if (showFilters) {
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = lp.cardBorder)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Event Types", style = MaterialTheme.typography.labelMedium, color = lp.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            CanvasItemCategory.LESSON to "Lessons",
                            CanvasItemCategory.CLASS_CONNECT to "Live Lessons",
                            CanvasItemCategory.ASSIGNMENT to "Assignments",
                        ).forEach { (cat, label) ->
                            val active = cat in enabledCategories
                            FilterChip(
                                selected = active,
                                onClick = {
                                    enabledCategories = if (active) enabledCategories - cat else enabledCategories + cat
                                },
                                label = { Text(label) },
                            )
                        }
                    }
                    if (courses.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Courses", style = MaterialTheme.typography.labelMedium, color = lp.textSecondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedCourseId == null,
                                onClick = { selectedCourseId = null },
                                label = { Text("All Courses") },
                            )
                            courses.take(8).forEach { c ->
                                FilterChip(
                                    selected = selectedCourseId == c.id,
                                    onClick = { selectedCourseId = c.id },
                                    label = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Selected Event Action Card
        selectedEvent?.let { ev ->
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = lp.cardBg,
                border = BorderStroke(1.5.dp, lp.accentBlue),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.courseName.ifBlank { ev.category.name }.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.accentBlue,
                            )
                            Text(
                                text = ev.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = lp.textPrimary,
                            )
                            Text(
                                text = DateTimeUtils.formatDueDateTime(ev.startAt ?: ev.dueAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = lp.textSecondary,
                            )
                            if (!ev.repeatSummary.isNullOrBlank()) {
                                Text(
                                    text = ev.repeatSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = lp.accentBlue,
                                )
                            }
                        }
                        OutlinedButton(onClick = { selectedEvent = null }) {
                            Text("Close")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val openUrl = ev.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                            ?: ev.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                        if (openUrl != null) {
                            Button(
                                onClick = { SafeUrlHelper.openExternalUrl(context, openUrl) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                            ) {
                                Text(if (ev.meetingType == "bbb") "Join BigBlueButton" else "Open in Canvas")
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (!ev.guestJoinUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(ev.guestJoinUrl)) },
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy Guest Link")
                            }
                        }
                        if (canManageEvents && ev.category == CanvasItemCategory.CLASS_CONNECT) {
                            OutlinedButton(
                                onClick = {
                                    onDeleteEvent(ev, "single")
                                    selectedEvent = null
                                },
                                border = BorderStroke(1.dp, LpRedLive),
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = LpRedLive, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete", color = LpRedLive)
                            }
                            if (!ev.seriesId.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        onDeleteEvent(ev, "series")
                                        selectedEvent = null
                                    },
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
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (mode) {
            CalendarMode.DAY -> DayTimelineCard(
                date = anchorDate,
                items = filteredItems,
                courseColorMap = courseColorMap,
                allDayExpanded = allDayExpanded,
                onToggleAllDay = { allDayExpanded = !allDayExpanded },
                onSelectEvent = { selectedEvent = it },
            )
            CalendarMode.WEEK -> WeekGridCard(
                anchorDate = anchorDate,
                items = filteredItems,
                courseColorMap = courseColorMap,
                onPickDay = {
                    anchorDate = it
                    mode = CalendarMode.DAY
                },
                onSelectEvent = { selectedEvent = it },
            )
            CalendarMode.MONTH -> MonthGridCard(
                anchorDate = anchorDate,
                items = filteredItems,
                courseColorMap = courseColorMap,
                onPickDay = {
                    anchorDate = it
                    mode = CalendarMode.DAY
                },
            )
        }
    }
}

@Composable
private fun DayTimelineCard(
    date: LocalDate,
    items: List<CanvasPlannerItem>,
    courseColorMap: Map<Long, String>,
    allDayExpanded: Boolean,
    onToggleAllDay: () -> Unit,
    onSelectEvent: (CanvasPlannerItem) -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val dayItems = remember(items, date) {
        items.filter { DateTimeUtils.isSameLocalDay(it.startAt ?: it.dueAt, date) }
    }
    val allDayItems = remember(dayItems) {
        dayItems.filter { item ->
            val zdt = DateTimeUtils.parseIsoToZoned(item.startAt ?: item.dueAt)
            zdt == null || (zdt.hour == 0 && zdt.minute == 0) || (zdt.hour == 23 && zdt.minute >= 55)
        }
    }
    val timedItems = remember(dayItems, allDayItems) {
        val allDayIds = allDayItems.map { it.id }.toSet()
        dayItems.filterNot { it.id in allDayIds }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (allDayItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lp.subtleFill,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleAllDay),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "ALL DAY / DUE (${allDayItems.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.textSecondary,
                            )
                            Text(
                                text = if (allDayExpanded) "Collapse" else "Expand",
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.accentBlue,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val visible = if (allDayExpanded) allDayItems else allDayItems.take(2)
                        visible.forEach { item ->
                            val chipColor = rememberColorFromHex(
                                item.courseId?.let { courseColorMap[it] } ?: "#3A87B8",
                                lp.accentBlue,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = chipColor.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, chipColor.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .clickable { onSelectEvent(item) },
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = lp.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Hourly timeline 6 AM .. 10 PM
            val startHour = 6
            val endHour = 22
            val hourHeight = 56.dp
            val totalHeight = hourHeight * (endHour - startHour + 1)
            val isToday = date == LocalDate.now()
            val nowTime = LocalTime.now()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    for (h in startHour..endHour) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hourHeight),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = DateTimeUtils.formatHourLabel(h),
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.textSecondary,
                                modifier = Modifier.width(52.dp),
                            )
                            HorizontalDivider(
                                color = lp.cardBorder,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 6.dp),
                            )
                        }
                    }
                }

                // Current time coral-red line
                if (isToday && nowTime.hour in startHour..endHour) {
                    val minutesSinceStart = (nowTime.hour - startHour) * 60 + nowTime.minute
                    val offsetDp = (minutesSinceStart / 60f) * hourHeight.value
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 48.dp)
                            .offset(y = offsetDp.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(LpRedCoral),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .background(LpRedCoral),
                        )
                    }
                }

                // Timed event blocks
                timedItems.forEach { item ->
                    val startZdt = DateTimeUtils.parseIsoToZoned(item.startAt ?: item.dueAt) ?: return@forEach
                    val endZdt = DateTimeUtils.parseIsoToZoned(item.endAt)
                    val startMins = ((startZdt.hour - startHour) * 60 + startZdt.minute).coerceIn(0, (endHour - startHour) * 60)
                    val durationMins = if (endZdt != null && endZdt.isAfter(startZdt)) {
                        java.time.Duration.between(startZdt, endZdt).toMinutes().toInt().coerceIn(30, 240)
                    } else 45

                    val topDp = (startMins / 60f) * hourHeight.value
                    val heightDp = (durationMins / 60f) * hourHeight.value
                    val eventColor = rememberColorFromHex(
                        item.courseId?.let { courseColorMap[it] } ?: "#3A87B8",
                        lp.accentBlue,
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = eventColor.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, eventColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 56.dp, end = 4.dp)
                            .offset(y = topDp.dp)
                            .height(heightDp.coerceAtLeast(38f).dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectEvent(item) },
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = lp.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${DateTimeUtils.formatTimeOnly(item.startAt ?: item.dueAt).orEmpty()} • ${item.courseName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekGridCard(
    anchorDate: LocalDate,
    items: List<CanvasPlannerItem>,
    courseColorMap: Map<Long, String>,
    onPickDay: (LocalDate) -> Unit,
    onSelectEvent: (CanvasPlannerItem) -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val sunday = anchorDate.with(DayOfWeek.SUNDAY).let { if (it.isAfter(anchorDate)) it.minusWeeks(1) else it }
    val weekDays = (0..6).map { sunday.plusDays(it.toLong()) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            weekDays.forEach { day ->
                val dayItems = items.filter { DateTimeUtils.isSameLocalDay(it.startAt ?: it.dueAt, day) }
                val isToday = day == LocalDate.now()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isToday) lp.itemFill else lp.subtleFill,
                    border = BorderStroke(1.dp, if (isToday) lp.accentBlue else lp.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPickDay(day) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}, ${day.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${day.dayOfMonth}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isToday) lp.accentBlue else lp.textPrimary,
                            )
                            Text(
                                text = "${dayItems.size} item${if (dayItems.size == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.textSecondary,
                            )
                        }
                        if (dayItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            dayItems.take(4).forEach { ev ->
                                val c = rememberColorFromHex(
                                    ev.courseId?.let { courseColorMap[it] } ?: "#3A87B8",
                                    lp.accentBlue,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectEvent(ev) }
                                        .padding(vertical = 3.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(c),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = ev.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = lp.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = DateTimeUtils.formatTimeOnly(ev.startAt ?: ev.dueAt).orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lp.textSecondary,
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

@Composable
private fun MonthGridCard(
    anchorDate: LocalDate,
    items: List<CanvasPlannerItem>,
    courseColorMap: Map<Long, String>,
    onPickDay: (LocalDate) -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val ym = YearMonth.of(anchorDate.year, anchorDate.month)
    val firstOfMonth = ym.atDay(1)
    val leadingBlanks = firstOfMonth.dayOfWeek.value % 7
    val totalDays = ym.lengthOfMonth()

    val itemsByDate = remember(items) {
        items.groupBy { DateTimeUtils.toLocalDateKey(it.startAt ?: it.dueAt) }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall,
                        color = lp.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            val cells = buildList<LocalDate?> {
                repeat(leadingBlanks) { add(null) }
                for (day in 1..totalDays) add(ym.atDay(day))
                while (size % 7 != 0) add(null)
            }

            cells.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(modifier = Modifier.weight(1f).height(52.dp))
                        } else {
                            val dayEvents = itemsByDate[day.toString()].orEmpty()
                            val isToday = day == LocalDate.now()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isToday) lp.itemFill else lp.subtleFill,
                                border = BorderStroke(1.dp, if (isToday) lp.accentBlue else lp.cardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPickDay(day) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${day.dayOfMonth}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isToday) lp.accentBlue else lp.textPrimary,
                                    )
                                    if (dayEvents.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            dayEvents.take(3).forEach { ev ->
                                                val dotColor = rememberColorFromHex(
                                                    ev.courseId?.let { courseColorMap[it] } ?: "#3A87B8",
                                                    lp.accentBlue,
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor),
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
}
