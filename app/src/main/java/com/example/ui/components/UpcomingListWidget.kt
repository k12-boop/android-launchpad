package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@Composable
fun UpcomingListWidget(
    title: String,
    category: CanvasItemCategory,
    items: List<CanvasPlannerItem>,
    courses: List<CanvasCourse>,
    connected: Boolean,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    var sortByTitle by remember { mutableStateOf(false) }
    var selectedCourseId by remember { mutableStateOf<Long?>(null) }
    var courseMenuOpen by remember { mutableStateOf(false) }

    val filtered = remember(items, category, selectedCourseId, sortByTitle) {
        val nowMs = System.currentTimeMillis() - 60 * 60 * 1000L
        items.filter { item ->
            if (item.category != category) return@filter false
            if (selectedCourseId != null && item.courseId != selectedCourseId) return@filter false
            val ts = DateTimeUtils.parseIsoToMillis(item.endAt ?: item.startAt ?: item.dueAt)
            ts == null || ts >= nowMs
        }.let { list ->
            if (sortByTitle) {
                list.sortedBy { it.title.lowercase() }
            } else {
                list.sortedBy { DateTimeUtils.parseIsoToMillis(it.startAt ?: it.dueAt) ?: Long.MAX_VALUE }
            }
        }
    }

    val courseLabel = courses.firstOrNull { it.id == selectedCourseId }?.name ?: "All Courses"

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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = lp.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = lp.itemFill,
                border = BorderStroke(1.dp, lp.itemBorder),
            ) {
                Text(
                    text = "${filtered.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = lp.accentBlue,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Course filter + sort bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lp.subtleFill,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { courseMenuOpen = true }
                        .testTag("upcoming_course_filter_${category.name.lowercase()}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = courseLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = lp.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Default.ArrowDropDown,
                            contentDescription = "Filter by course",
                            tint = lp.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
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

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = lp.subtleFill,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { sortByTitle = !sortByTitle }
                    .testTag("upcoming_sort_${category.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Toggle sort order",
                        tint = lp.accentBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (sortByTitle) "A–Z" else "Date",
                        style = MaterialTheme.typography.labelMedium,
                        color = lp.textPrimary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!connected) {
            Text(
                text = "Connect Canvas to view upcoming items.",
                style = MaterialTheme.typography.bodySmall,
                color = lp.textSecondary,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else if (filtered.isEmpty()) {
            Text(
                text = "All caught up! Nothing upcoming.",
                style = MaterialTheme.typography.bodySmall,
                color = lp.textSecondary,
                modifier = Modifier.padding(vertical = 18.dp),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.take(5).forEach { item ->
                    val targetUrl = item.meetingUrl?.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                        ?: item.htmlUrl.takeIf { SafeUrlHelper.isSafeHttpUrl(it) }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = lp.itemFill,
                        border = BorderStroke(1.dp, lp.itemBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = targetUrl != null) {
                                SafeUrlHelper.openExternalUrl(context, targetUrl)
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.courseName.ifBlank { "Canvas" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = lp.accentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = lp.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = DateTimeUtils.formatDueDateTime(item.startAt ?: item.dueAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lp.textSecondary,
                                )
                            }
                            if (targetUrl != null) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open item",
                                    tint = lp.accentBlue,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
