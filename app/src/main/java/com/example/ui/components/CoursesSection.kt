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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpGradeCircleNavy
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper
import kotlin.math.roundToInt

@Composable
fun CoursesSection(
    courses: List<CanvasCourse>,
    connected: Boolean,
    columns: Int,
    onSelectCourse: (CanvasCourse) -> Unit,
    onOpenRecordings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = lp.accentBlue,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "My Courses",
                    style = MaterialTheme.typography.headlineSmall,
                    color = lp.textPrimary,
                )
            }
            TextButton(
                onClick = onOpenRecordings,
                modifier = Modifier.testTag("courses_view_recordings_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.VideoLibrary,
                    contentDescription = null,
                    tint = lp.accentBlue,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Class Recordings", color = lp.accentBlue)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!connected) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Connect your Canvas account to display your active enrolled courses, grades, and modules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = lp.textSecondary,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else if (courses.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "No active Canvas courses found for this account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = lp.textSecondary,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            val effectiveCols = columns.coerceIn(1, 3)
            val rows = courses.chunked(effectiveCols)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { rowCourses ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        rowCourses.forEach { course ->
                            CourseCard(
                                course = course,
                                onSeeAll = { onSelectCourse(course) },
                                onOpenRecordings = onOpenRecordings,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(effectiveCols - rowCourses.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CourseCard(
    course: CanvasCourse,
    onSeeAll: () -> Unit,
    onOpenRecordings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val teacherLabel = course.teachers.firstOrNull()?.name ?: course.termName ?: "CANVAS COURSE"
    val accentColor = rememberColorFromHex(course.color, lp.accentBlue)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        shadowElevation = if (lp.isDark) 4.dp else 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
                Text(
                    text = teacherLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = lp.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = course.name,
                style = MaterialTheme.typography.titleMedium,
                color = lp.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(44.dp),
            )

            Text(
                text = "Last accessed: ${DateTimeUtils.formatLastAccessed(course.lastAccessedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = lp.textSecondary,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Outlined Grade Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = lp.subtleFill,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(LpGradeCircleNavy),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = course.currentGrade?.take(2)
                                    ?: course.currentScore?.let { "${it.roundToInt()}%" }
                                    ?: "—",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                            )
                        }
                        Column {
                            Text(
                                text = "Current Grade",
                                style = MaterialTheme.typography.labelSmall,
                                color = lp.textSecondary,
                            )
                            Text(
                                text = course.currentScore?.let { "${it.roundToInt()}%" }
                                    ?: course.currentGrade
                                    ?: "No score yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = lp.textPrimary,
                            )
                        }
                    }

                    TextButton(
                        onClick = onSeeAll,
                        modifier = Modifier.testTag("course_see_all_${course.id}"),
                    ) {
                        Text("See all", color = lp.accentBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { SafeUrlHelper.openExternalUrl(context, course.htmlUrl) },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = lp.pillButtonBg,
                    contentColor = lp.pillButtonFg,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("course_open_canvas_${course.id}"),
            ) {
                Text("Go to Canvas Course")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenRecordings)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "View Class Recordings",
                    style = MaterialTheme.typography.labelMedium,
                    color = lp.accentBlue,
                )
            }
        }
    }
}

fun rememberColorFromHex(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
