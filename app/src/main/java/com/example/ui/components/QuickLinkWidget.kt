package com.example.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.WidgetType
import com.example.ui.theme.LpQuickArrowGold
import com.example.ui.theme.LpTileCalendarBg
import com.example.ui.theme.LpTileCalendarFg
import com.example.ui.theme.LpTileGradesBg
import com.example.ui.theme.LpTileGradesFg
import com.example.ui.theme.LpTileInboxBg
import com.example.ui.theme.LpTileInboxFg
import com.example.ui.theme.LpTileLibraryBg
import com.example.ui.theme.LpTileLibraryFg
import com.example.util.SafeUrlHelper
import kotlin.math.roundToInt

private data class QuickTileSpec(
    val title: String,
    val subtitle: String,
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val path: String,
)

@Composable
fun QuickLinkWidget(
    type: WidgetType,
    canvasBaseUrl: String?,
    courses: List<CanvasCourse>,
    onOpenInAppCalendar: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spec = when (type) {
        WidgetType.QUICK_INBOX -> QuickTileSpec(
            title = "Canvas Inbox",
            subtitle = "Teacher messages & announcements",
            bg = LpTileInboxBg,
            fg = LpTileInboxFg,
            icon = Icons.Default.Mail,
            path = "/conversations",
        )
        WidgetType.QUICK_CALENDAR -> QuickTileSpec(
            title = "Canvas Calendar",
            subtitle = "Monthly due dates & live classes",
            bg = LpTileCalendarBg,
            fg = LpTileCalendarFg,
            icon = Icons.Default.CalendarMonth,
            path = "/calendar",
        )
        WidgetType.QUICK_GRADES -> QuickTileSpec(
            title = "Grades Snapshot",
            subtitle = "Current course scores from Canvas",
            bg = LpTileGradesBg,
            fg = LpTileGradesFg,
            icon = Icons.Default.Grade,
            path = "/grades",
        )
        else -> QuickTileSpec(
            title = "Course Library",
            subtitle = "Shared Canvas files & syllabi",
            bg = LpTileLibraryBg,
            fg = LpTileLibraryFg,
            icon = Icons.Default.FolderOpen,
            path = "/files",
        )
    }

    val url = canvasBaseUrl?.takeIf { it.isNotBlank() }?.let { "${it.trimEnd('/')}${spec.path}" }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = spec.bg,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 175.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                if (type == WidgetType.QUICK_CALENDAR && onOpenInAppCalendar != null) {
                    onOpenInAppCalendar()
                } else if (url != null) {
                    SafeUrlHelper.openExternalUrl(context, url)
                }
            }
            .testTag("quick_link_${type.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(spec.fg.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = spec.title,
                        tint = spec.fg,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LpQuickArrowGold),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open ${spec.title}",
                        tint = Color(0xFF111C33),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = spec.fg,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = spec.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = spec.fg.copy(alpha = 0.8f),
                )

                if (type == WidgetType.QUICK_GRADES && courses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        courses.take(5).forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = c.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = spec.fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val gradeDisplay = when {
                                    c.currentScore != null && !c.currentGrade.isNullOrBlank() ->
                                        "${c.currentScore.roundToInt()}% (${c.currentGrade})"
                                    c.currentScore != null -> "${c.currentScore.roundToInt()}%"
                                    !c.currentGrade.isNullOrBlank() -> c.currentGrade
                                    else -> "—"
                                }
                                Text(
                                    text = gradeDisplay,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = spec.fg,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
