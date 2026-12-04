package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasItemCategory
import com.example.data.model.CanvasPlannerItem
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpAmberBorder
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@Composable
fun ClassConnectBellWidget(
    items: List<CanvasPlannerItem>,
    nowMs: Long,
    bellEnabled: Boolean,
    bellRinging: Boolean,
    onToggleBellEnabled: () -> Unit,
    onRingBell: () -> Unit,
    onStopBell: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val chimedIds = remember { mutableStateOf(setOf<String>()) }

    val imminentEvents = remember(items, nowMs) {
        val eightHoursMs = 8 * 60 * 60 * 1000L
        items.filter { item ->
            if (item.category != CanvasItemCategory.CLASS_CONNECT) return@filter false
            val startMs = DateTimeUtils.parseIsoToMillis(item.startAt ?: item.dueAt) ?: return@filter false
            val endMs = DateTimeUtils.parseIsoToMillis(item.endAt) ?: (startMs + 60 * 60 * 1000L)
            endMs >= nowMs && startMs <= nowMs + eightHoursMs
        }.sortedBy { DateTimeUtils.parseIsoToMillis(it.startAt ?: it.dueAt) ?: Long.MAX_VALUE }
    }

    var activeIdx by remember(imminentEvents.size) { mutableIntStateOf(0) }
    val activeEvent = imminentEvents.getOrNull(activeIdx.coerceIn(0, (imminentEvents.size - 1).coerceAtLeast(0)))

    // Auto-chime when within 5 minutes of start or live
    LaunchedEffect(activeEvent?.id, nowMs, bellEnabled) {
        val ev = activeEvent ?: return@LaunchedEffect
        if (!bellEnabled) return@LaunchedEffect
        val startMs = DateTimeUtils.parseIsoToMillis(ev.startAt ?: ev.dueAt) ?: return@LaunchedEffect
        val diffMs = startMs - nowMs
        if (diffMs <= 5 * 60 * 1000L && ev.id !in chimedIds.value) {
            chimedIds.value = chimedIds.value + ev.id
            onRingBell()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Live Lesson Bell",
                style = MaterialTheme.typography.titleMedium,
                color = lp.textPrimary,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = if (bellRinging) onStopBell else onRingBell,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bell_test_ring_button"),
                ) {
                    Icon(
                        imageVector = if (bellRinging) Icons.Default.Stop else Icons.Default.NotificationsActive,
                        contentDescription = if (bellRinging) "Stop bell" else "Test 15-second bell chime",
                        tint = if (bellRinging) LpRedLive else lp.accentBlue,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onToggleBellEnabled,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("bell_mute_toggle"),
                ) {
                    Icon(
                        imageVector = if (bellEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = if (bellEnabled) "Mute auto bell" else "Unmute auto bell",
                        tint = if (bellEnabled) lp.textPrimary else lp.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        RedSchoolBellIllustration(
            ringing = bellRinging,
            modifier = Modifier.size(92.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (activeEvent == null) {
            Text(
                text = "No Live Lessons within 8 hours",
                style = MaterialTheme.typography.titleSmall,
                color = lp.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (bellEnabled) "Auto-bell armed for upcoming live classes." else "Bell notifications are muted.",
                style = MaterialTheme.typography.bodySmall,
                color = lp.textSecondary,
                textAlign = TextAlign.Center,
            )
        } else {
            val status = DateTimeUtils.formatCountdownLabel(activeEvent.startAt ?: activeEvent.dueAt, activeEvent.endAt, nowMs)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (status.state == "live") LpRedLive.copy(alpha = 0.16f) else lp.amberBg,
                border = BorderStroke(
                    1.dp,
                    if (status.state == "live") LpRedLive else LpAmberBorder,
                ),
            ) {
                Text(
                    text = status.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (status.state == "live") LpRedLive else lp.amberText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = activeEvent.title,
                style = MaterialTheme.typography.titleSmall,
                color = lp.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (activeEvent.courseName.isNotBlank()) {
                Text(
                    text = activeEvent.courseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = lp.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = DateTimeUtils.formatDueDateTime(activeEvent.startAt ?: activeEvent.dueAt),
                style = MaterialTheme.typography.labelSmall,
                color = lp.accentBlue,
                modifier = Modifier.padding(top = 2.dp),
            )

            Spacer(modifier = Modifier.height(12.dp))

            val joinUrl = activeEvent.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                ?: activeEvent.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (joinUrl != null) {
                    Button(
                        onClick = { SafeUrlHelper.openExternalUrl(context, joinUrl) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = lp.pillButtonBg,
                            contentColor = lp.pillButtonFg,
                        ),
                        modifier = Modifier.testTag("bell_go_to_event_button"),
                    ) {
                        Text(if (activeEvent.meetingType == "bbb") "Join Room" else "Go to Event")
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                if (bellRinging) {
                    OutlinedButton(
                        onClick = onStopBell,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, LpRedLive),
                        modifier = Modifier.testTag("bell_stop_alarm_button"),
                    ) {
                        Text("Stop Bell", color = LpRedLive)
                    }
                }
            }

            if (imminentEvents.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = {
                            activeIdx = if (activeIdx <= 0) imminentEvents.lastIndex else activeIdx - 1
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous event",
                            tint = lp.textSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        imminentEvents.indices.forEach { i ->
                            Box(
                                modifier = Modifier
                                    .size(if (i == activeIdx) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (i == activeIdx) lp.accentBlue else lp.cardBorder),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            activeIdx = if (activeIdx >= imminentEvents.lastIndex) 0 else activeIdx + 1
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next event",
                            tint = lp.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RedSchoolBellIllustration(
    ringing: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "bellSwing")
    val swingAngle by transition.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 220, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bellAngle",
    )

    val angle = if (ringing) swingAngle else 0f

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.34f

        // Soft halo behind bell
        drawCircle(
            color = if (ringing) Color(0x33DC2626) else Color(0x222563EB),
            radius = size.minDimension * 0.44f,
            center = Offset(cx, cy),
        )

        rotate(degrees = angle, pivot = Offset(cx, cy - r * 0.7f)) {
            // Top loop
            drawCircle(
                color = Color(0xFFB91C1C),
                radius = r * 0.22f,
                center = Offset(cx, cy - r * 0.75f),
                style = Stroke(width = 4.dp.toPx()),
            )
            // Bell dome body
            val bellPath = Path().apply {
                moveTo(cx - r * 0.85f, cy + r * 0.55f)
                quadraticTo(cx - r * 0.72f, cy - r * 0.65f, cx, cy - r * 0.65f)
                quadraticTo(cx + r * 0.72f, cy - r * 0.65f, cx + r * 0.85f, cy + r * 0.55f)
                close()
            }
            drawPath(bellPath, color = Color(0xFFDC2626))
            // Rim highlight
            drawLine(
                color = Color(0xFFFCA5A5),
                start = Offset(cx - r * 0.92f, cy + r * 0.56f),
                end = Offset(cx + r * 0.92f, cy + r * 0.56f),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            // Golden clapper
            drawCircle(
                color = Color(0xFFFACC15),
                radius = r * 0.24f,
                center = Offset(cx, cy + r * 0.75f),
            )
        }

        if (ringing) {
            // Sound wave arcs
            drawArc(
                color = Color(0xFFF59E0B),
                startAngle = -35f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(cx - r * 1.45f, cy - r * 0.9f),
                size = androidx.compose.ui.geometry.Size(r * 2.9f, r * 1.8f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = Color(0xFFF59E0B),
                startAngle = 145f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(cx - r * 1.45f, cy - r * 0.9f),
                size = androidx.compose.ui.geometry.Size(r * 2.9f, r * 1.8f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
