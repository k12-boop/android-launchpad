package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CanvasCourse
import com.example.data.model.ClassRecording
import com.example.data.model.CreateClassRecordingPayload
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun RecordingsScreen(
    recordings: List<ClassRecording>,
    courses: List<CanvasCourse>,
    canManage: Boolean,
    onAddRecording: (CreateClassRecordingPayload, (Result<ClassRecording>) -> Unit) -> Unit,
    onDeleteRecording: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCourseId by remember { mutableStateOf<Long?>(null) }
    var courseMenuOpen by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val datesWithRecordings = remember(recordings) {
        recordings.mapNotNull { DateTimeUtils.toLocalDateKey(it.recordedAt) }.toSet()
    }

    val filtered = remember(recordings, searchQuery, selectedCourseId, selectedDate) {
        val q = searchQuery.trim().lowercase()
        recordings.filter { rec ->
            val matchesQuery = q.isEmpty() ||
                rec.title.lowercase().contains(q) ||
                rec.courseName.lowercase().contains(q) ||
                rec.teacherName.lowercase().contains(q) ||
                rec.notes.lowercase().contains(q)
            val matchesCourse = selectedCourseId == null || rec.courseId == selectedCourseId
            val matchesDate = selectedDate == null ||
                DateTimeUtils.toLocalDateKey(rec.recordedAt) == selectedDate.toString()
            matchesQuery && matchesCourse && matchesDate
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, tint = lp.accentBlue)
                        Text(
                            text = "Class Recordings",
                            style = MaterialTheme.typography.headlineSmall,
                            color = lp.textPrimary,
                        )
                    }
                    if (canManage) {
                        Button(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = lp.pillButtonBg,
                                contentColor = lp.pillButtonFg,
                            ),
                            modifier = Modifier.testTag("recordings_add_button"),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search recordings by title, course, or teacher...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recordings_search_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { courseMenuOpen = true }
                                .testTag("recordings_course_filter"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = courses.firstOrNull { it.id == selectedCourseId }?.name ?: "All Courses",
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
                            expanded = courseMenuOpen,
                            onDismissRequest = { courseMenuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Courses") },
                                onClick = {
                                    selectedCourseId = null
                                    courseMenuOpen = false
                                },
                            )
                            courses.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        selectedCourseId = c.id
                                        courseMenuOpen = false
                                    },
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("recordings_date_picker_button"),
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(selectedDate?.toString() ?: "Pick Date")
                    }
                }

                if (selectedDate != null || selectedCourseId != null || searchQuery.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            selectedCourseId = null
                            selectedDate = null
                        },
                    ) {
                        Text("Clear filters", color = lp.accentBlue)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No class recordings found",
                        style = MaterialTheme.typography.titleMedium,
                        color = lp.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (canManage) {
                            "Tap Add above to publish a recorded Live Lesson link for your students."
                        } else {
                            "Recorded Live Lesson links posted by your teachers will appear here."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = lp.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                filtered.forEach { rec ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = lp.cardBg,
                        border = BorderStroke(1.dp, lp.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.courseName.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lp.accentBlue,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = rec.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = lp.textPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${DateTimeUtils.formatCardTimestamp(rec.recordedAt)} • ${rec.teacherName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = lp.textSecondary,
                                    )
                                }
                                if (canManage) {
                                    IconButton(
                                        onClick = { onDeleteRecording(rec.id) },
                                        modifier = Modifier.testTag("recording_delete_${rec.id}"),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete recording", tint = LpRedLive)
                                    }
                                }
                            }
                            if (rec.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = rec.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lp.textSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { SafeUrlHelper.openExternalUrl(context, rec.recordingUrl) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                                modifier = Modifier.testTag("recording_open_${rec.id}"),
                            ) {
                                Text("View Recording")
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        RecordingDatePickerDialog(
            initialDate = selectedDate ?: LocalDate.now(),
            datesWithRecordings = datesWithRecordings,
            onSelectDate = {
                selectedDate = it
                showDatePicker = false
            },
            onClear = {
                selectedDate = null
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showAddDialog) {
        AddRecordingDialog(
            courses = courses,
            onSave = { payload, cb ->
                onAddRecording(payload) { res ->
                    cb(res)
                    if (res.isSuccess) showAddDialog = false
                }
            },
            onDismiss = { showAddDialog = false },
        )
    }
}

@Composable
private fun RecordingDatePickerDialog(
    initialDate: LocalDate,
    datesWithRecordings: Set<String>,
    onSelectDate: (LocalDate) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    var monthCursor by remember { mutableStateOf(YearMonth.of(initialDate.year, initialDate.month)) }
    val firstDay = monthCursor.atDay(1)
    val blanks = firstDay.dayOfWeek.value % 7
    val days = monthCursor.lengthOfMonth()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { monthCursor = monthCursor.minusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = lp.textPrimary)
                    }
                    Text(
                        text = DateTimeUtils.formatMonthYear(firstDay),
                        style = MaterialTheme.typography.titleMedium,
                        color = lp.textPrimary,
                    )
                    IconButton(onClick = { monthCursor = monthCursor.plusMonths(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = lp.textPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val cells = buildList<LocalDate?> {
                    repeat(blanks) { add(null) }
                    for (d in 1..days) add(monthCursor.atDay(d))
                    while (size % 7 != 0) add(null)
                }
                cells.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { day ->
                            if (day == null) {
                                Spacer(modifier = Modifier.weight(1f).height(42.dp))
                            } else {
                                val hasRec = day.toString() in datesWithRecordings
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectDate(day) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = "${day.dayOfMonth}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (hasRec) FontWeight.ExtraBold else FontWeight.Normal,
                                        color = if (hasRec) lp.accentBlue else lp.textPrimary,
                                    )
                                    if (hasRec) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(lp.accentBlue),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onClear) { Text("Clear filter") }
                    TextButton(onClick = { onSelectDate(LocalDate.now()) }) { Text("Today") }
                }
            }
        }
    }
}

@Composable
private fun AddRecordingDialog(
    courses: List<CanvasCourse>,
    onSave: (CreateClassRecordingPayload, (Result<ClassRecording>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    var selectedCourse by remember { mutableStateOf(courses.firstOrNull()) }
    var courseDropdownOpen by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(LocalDate.now().toString()) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Add Class Recording", style = MaterialTheme.typography.titleLarge, color = lp.textPrimary)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = lp.textSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                if (courses.isNotEmpty()) {
                    Box {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { courseDropdownOpen = true },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = selectedCourse?.name ?: "All Classes",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = lp.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = lp.textSecondary)
                            }
                        }
                        DropdownMenu(
                            expanded = courseDropdownOpen,
                            onDismissRequest = { courseDropdownOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Classes") },
                                onClick = {
                                    selectedCourse = null
                                    courseDropdownOpen = false
                                },
                            )
                            courses.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    onClick = {
                                        selectedCourse = c
                                        courseDropdownOpen = false
                                    },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Recording Title") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("add_recording_title_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Recording URL (https://...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("add_recording_url_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Recorded Date (YYYY-MM-DD)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!errorMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = LpRedLive)
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        if (title.trim().isEmpty()) {
                            errorMsg = "Please enter a recording title."
                            return@Button
                        }
                        if (!SafeUrlHelper.isSafeHttpUrl(url)) {
                            errorMsg = "Please enter a valid https:// recording URL."
                            return@Button
                        }
                        val parsed = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull() ?: LocalDate.now()
                        val recordedIso = ZonedDateTime.of(parsed, LocalTime.NOON, ZoneId.systemDefault()).toInstant().toString()
                        onSave(
                            CreateClassRecordingPayload(
                                title = title.trim(),
                                courseId = selectedCourse?.id,
                                courseName = selectedCourse?.name ?: "All Classes",
                                recordingUrl = url.trim(),
                                recordedAt = recordedIso,
                                notes = notes.trim(),
                            )
                        ) { res ->
                            res.onFailure { errorMsg = it.message ?: "Failed to save recording." }
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = lp.pillButtonBg,
                        contentColor = lp.pillButtonFg,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("add_recording_save_button"),
                ) {
                    Text("Save Recording", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
