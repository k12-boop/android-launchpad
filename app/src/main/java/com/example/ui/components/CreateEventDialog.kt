package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CreateClassConnectPayload
import com.example.data.model.CreatedClassConnectResponse
import com.example.data.model.EventRepeatFrequency
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpGreenSuccess
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class EventTargetOption(
    val targetType: String, // "course", "account", "user"
    val targetId: String,
    val label: String,
    val subtitle: String = "",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateEventDialog(
    portal: String,
    targets: List<EventTargetOption>,
    initialTarget: EventTargetOption? = targets.firstOrNull(),
    bbbConfigured: Boolean,
    onCreate: (CreateClassConnectPayload, (Result<CreatedClassConnectResponse>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedTarget by remember { mutableStateOf(initialTarget ?: targets.firstOrNull()) }
    var targetDropdownOpen by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf(LocalDate.now().toString()) }
    var startHour by remember { mutableIntStateOf(LocalTime.now().plusHours(1).hour) }
    var startMinute by remember { mutableIntStateOf(0) }
    var durationMinutes by remember { mutableIntStateOf(60) }

    var repeatEnabled by remember { mutableStateOf(false) }
    var repeatFreq by remember { mutableStateOf(EventRepeatFrequency.WEEKLY) }
    var repeatCount by remember { mutableIntStateOf(4) }
    var repeatDays by remember { mutableStateOf(setOf(LocalDate.now().dayOfWeek.value % 7)) }

    var meetingType by remember { mutableStateOf(if (bbbConfigured) "bbb" else "link") }
    var customMeetingUrl by remember { mutableStateOf("") }
    var guestEnabled by remember { mutableStateOf(true) }
    var bbbRecord by remember { mutableStateOf(false) }
    var bbbAskModerator by remember { mutableStateOf(false) }

    var submitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var createdResponse by remember { mutableStateOf<CreatedClassConnectResponse?>(null) }
    var copiedGuest by remember { mutableStateOf(false) }

    val parsedDate = remember(dateText) {
        runCatching { LocalDate.parse(dateText.trim()) }.getOrNull() ?: LocalDate.now()
    }
    val startTime = remember(startHour, startMinute) {
        LocalTime.of(startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))
    }
    val endTime = remember(startTime, durationMinutes) {
        val total = startTime.hour * 60 + startTime.minute + durationMinutes
        val capped = total.coerceAtMost(23 * 60 + 55)
        LocalTime.of(capped / 60, capped % 60)
    }

    val previewOccurrences = remember(parsedDate, startTime, endTime, repeatEnabled, repeatFreq, repeatDays, repeatCount) {
        DateTimeUtils.generateOccurrences(
            baseDate = parsedDate,
            startTime = startTime,
            endTime = endTime,
            repeatEnabled = repeatEnabled,
            frequency = repeatFreq,
            daysOfWeek = repeatDays,
            count = repeatCount,
        )
    }

    Dialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (createdResponse != null) "Live Lesson Scheduled" else "Schedule Live Lesson",
                        style = MaterialTheme.typography.titleLarge,
                        color = lp.textPrimary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("create_event_close_button"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = lp.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val done = createdResponse
                if (done != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LpGreenSuccess.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, LpGreenSuccess.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LpGreenSuccess)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${done.createdCount} session(s) scheduled",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = lp.textPrimary,
                                )
                                Text(
                                    text = if (done.canvasSynced) "Synced to Canvas Calendar" else (done.canvasSyncNote ?: "Saved to Launch Pad"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lp.textSecondary,
                                )
                            }
                        }
                    }

                    if (!done.bbbError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "BigBlueButton note: ${done.bbbError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = lp.amberText,
                        )
                    }

                    if (!done.guestJoinUrl.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Guest Invite Link",
                            style = MaterialTheme.typography.labelLarge,
                            color = lp.textPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = done.guestJoinUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lp.accentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(done.guestJoinUrl))
                                        copiedGuest = true
                                    },
                                    modifier = Modifier.testTag("create_event_copy_guest_link"),
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy guest link", tint = lp.accentBlue)
                                }
                            }
                        }
                        if (copiedGuest) {
                            Text(
                                text = "Copied guest invite link!",
                                style = MaterialTheme.typography.labelSmall,
                                color = LpGreenSuccess,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (SafeUrlHelper.isSafeHttpUrl(done.moderatorJoinUrl)) {
                            Button(
                                onClick = { SafeUrlHelper.openExternalUrl(context, done.moderatorJoinUrl) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lp.pillButtonBg,
                                    contentColor = lp.pillButtonFg,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("create_event_launch_moderator"),
                            ) {
                                Text("Launch Room")
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Done")
                        }
                    }
                    return@Column
                }

                // Target selector
                if (targets.isNotEmpty()) {
                    Text("Class / Target", style = MaterialTheme.typography.labelLarge, color = lp.textPrimary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Box {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { targetDropdownOpen = true }
                                .testTag("create_event_target_dropdown"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = selectedTarget?.label ?: "Select target",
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
                            expanded = targetDropdownOpen,
                            onDismissRequest = { targetDropdownOpen = false },
                        ) {
                            targets.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(option.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (option.subtitle.isNotBlank()) {
                                                Text(
                                                    option.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = lp.textSecondary,
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedTarget = option
                                        targetDropdownOpen = false
                                    },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Live Lesson Title") },
                    placeholder = { Text("e.g., Algebra 1 Live Review") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_event_title_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Agenda / Notes (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Date & Start time row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.3f),
                    )
                    OutlinedTextField(
                        value = "%02d:%02d".format(startHour, startMinute),
                        onValueChange = { raw ->
                            val parts = raw.split(":")
                            parts.getOrNull(0)?.toIntOrNull()?.let { startHour = it.coerceIn(0, 23) }
                            parts.getOrNull(1)?.toIntOrNull()?.let { startMinute = it.coerceIn(0, 59) }
                        },
                        label = { Text("Start (24h)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.9f),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text("Duration", style = MaterialTheme.typography.labelLarge, color = lp.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { mins ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins },
                            label = { Text("${mins}m") },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Repeat Schedule toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Repeat Schedule", style = MaterialTheme.typography.labelLarge, color = lp.textPrimary)
                        Text(
                            text = if (repeatEnabled) "${previewOccurrences.size} sessions planned" else "Single session",
                            style = MaterialTheme.typography.bodySmall,
                            color = lp.textSecondary,
                        )
                    }
                    Switch(
                        checked = repeatEnabled,
                        onCheckedChange = { repeatEnabled = it },
                        modifier = Modifier.testTag("create_event_repeat_switch"),
                    )
                }

                if (repeatEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            EventRepeatFrequency.DAILY,
                            EventRepeatFrequency.WEEKDAYS,
                            EventRepeatFrequency.WEEKLY,
                            EventRepeatFrequency.BIWEEKLY,
                            EventRepeatFrequency.MONTHLY,
                        ).forEach { freq ->
                            FilterChip(
                                selected = repeatFreq == freq,
                                onClick = { repeatFreq = freq },
                                label = { Text(freq.label) },
                            )
                        }
                    }

                    if (repeatFreq == EventRepeatFrequency.WEEKLY || repeatFreq == EventRepeatFrequency.BIWEEKLY) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val dayNames = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            dayNames.forEachIndexed { idx, label ->
                                val selected = idx in repeatDays
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        repeatDays = if (selected && repeatDays.size > 1) {
                                            repeatDays - idx
                                        } else {
                                            repeatDays + idx
                                        }
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Sessions:", style = MaterialTheme.typography.labelMedium, color = lp.textSecondary)
                        listOf(2, 4, 8, 12).forEach { cnt ->
                            FilterChip(
                                selected = repeatCount == cnt,
                                onClick = { repeatCount = cnt },
                                label = { Text("$cnt") },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Room Provider
                Text("Live Room Provider", style = MaterialTheme.typography.labelLarge, color = lp.textPrimary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = meetingType == "bbb",
                        onClick = { meetingType = "bbb" },
                        label = { Text(if (bbbConfigured) "BigBlueButton" else "BigBlueButton (Setup Needed)") },
                    )
                    FilterChip(
                        selected = meetingType == "link",
                        onClick = { meetingType = "link" },
                        label = { Text("Custom Link") },
                    )
                    FilterChip(
                        selected = meetingType == "none",
                        onClick = { meetingType = "none" },
                        label = { Text("Calendar Only") },
                    )
                }

                if (meetingType == "link") {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = customMeetingUrl,
                        onValueChange = { customMeetingUrl = it },
                        label = { Text("Meeting URL (https://...)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (meetingType == "bbb") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow Recording", style = MaterialTheme.typography.bodyMedium, color = lp.textPrimary)
                        Switch(checked = bbbRecord, onCheckedChange = { bbbRecord = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Moderator Approves Guests", style = MaterialTheme.typography.bodyMedium, color = lp.textPrimary)
                        Switch(checked = bbbAskModerator, onCheckedChange = { bbbAskModerator = it })
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Generate Shareable Guest Invite", style = MaterialTheme.typography.bodyMedium, color = lp.textPrimary)
                    Switch(checked = guestEnabled, onCheckedChange = { guestEnabled = it })
                }

                if (!errorMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = LpRedLive,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val tgt = selectedTarget
                        if (tgt == null) {
                            errorMsg = "Please select a class or target."
                            return@Button
                        }
                        if (title.trim().isEmpty()) {
                            errorMsg = "Please enter a title for the Live Lesson."
                            return@Button
                        }
                        if (meetingType == "link" && !SafeUrlHelper.isSafeHttpUrl(customMeetingUrl)) {
                            errorMsg = "Please enter a valid https:// meeting URL."
                            return@Button
                        }
                        if (previewOccurrences.isEmpty()) {
                            errorMsg = "End time must be after start time."
                            return@Button
                        }
                        errorMsg = null
                        submitting = true
                        val summary = if (repeatEnabled && previewOccurrences.size > 1) {
                            "${repeatFreq.label} • ${previewOccurrences.size} sessions"
                        } else null
                        val payload = CreateClassConnectPayload(
                            portal = portal,
                            targetType = tgt.targetType,
                            targetId = tgt.targetId,
                            targetName = tgt.label,
                            title = title.trim(),
                            description = description.trim(),
                            startAt = previewOccurrences.first().startAt,
                            endAt = previewOccurrences.first().endAt,
                            meetingType = meetingType,
                            meetingUrl = if (meetingType == "link") customMeetingUrl.trim() else null,
                            guestEnabled = guestEnabled,
                            bbbRecord = bbbRecord,
                            bbbGuestPolicy = if (bbbAskModerator) "ASK_MODERATOR" else "ALWAYS_ACCEPT",
                            repeatSummary = summary,
                            occurrences = previewOccurrences,
                        )
                        onCreate(payload) { res ->
                            submitting = false
                            res.onSuccess { createdResponse = it }
                                .onFailure { err -> errorMsg = err.message ?: "Unable to schedule event." }
                        }
                    },
                    enabled = !submitting,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = lp.pillButtonBg,
                        contentColor = lp.pillButtonFg,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_event_submit_button"),
                ) {
                    if (submitting) {
                        CircularProgressIndicator(
                            color = lp.pillButtonFg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (submitting) "Scheduling..." else "Schedule ${previewOccurrences.size} Session${if (previewOccurrences.size == 1) "" else "s"}",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
