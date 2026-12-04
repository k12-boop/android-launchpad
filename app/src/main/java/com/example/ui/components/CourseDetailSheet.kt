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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasModule
import com.example.ui.theme.LocalLaunchPadColors
import com.example.util.SafeUrlHelper
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailSheet(
    course: CanvasCourse,
    modules: List<CanvasModule>,
    loading: Boolean,
    error: String?,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = lp.cardBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = course.courseCode.ifBlank { "CANVAS COURSE" }.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = lp.accentBlue,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = course.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = lp.textPrimary,
                    )
                    val scoreText = course.currentScore?.let { "${it.roundToInt()}%" }
                    val gradeText = course.currentGrade
                    if (scoreText != null || gradeText != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Current Grade: ${listOfNotNull(scoreText, gradeText).joinToString(" • ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = lp.textSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("course_detail_close"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = lp.textSecondary)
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
                    .testTag("course_detail_open_canvas"),
            ) {
                Text("Open Course in Canvas")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Course Modules",
                style = MaterialTheme.typography.titleMedium,
                color = lp.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))

            when {
                loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = lp.accentBlue)
                    }
                }
                !error.isNullOrBlank() -> {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = lp.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                modules.isEmpty() -> {
                    Text(
                        text = "No published modules available for this course.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = lp.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.heightIn(max = 380.dp),
                    ) {
                        items(modules, key = { it.id }) { mod ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = lp.subtleFill,
                                border = BorderStroke(1.dp, lp.cardBorder),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = mod.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = lp.textPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (mod.items.isEmpty()) {
                                        Text(
                                            text = "No items in this module.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = lp.textSecondary,
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            mod.items.forEach { item ->
                                                val safe = SafeUrlHelper.isSafeHttpUrl(item.htmlUrl)
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = lp.cardBg,
                                                    border = BorderStroke(1.dp, lp.cardBorder),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable(enabled = safe) {
                                                            SafeUrlHelper.openExternalUrl(context, item.htmlUrl)
                                                        },
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Description,
                                                            contentDescription = null,
                                                            tint = lp.accentBlue,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = item.title,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                color = lp.textPrimary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                            Text(
                                                                text = item.type,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = lp.textSecondary,
                                                            )
                                                        }
                                                        if (safe) {
                                                            Icon(
                                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                                contentDescription = "Open module item",
                                                                tint = lp.textSecondary,
                                                                modifier = Modifier.size(15.dp),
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
        }
    }
}
