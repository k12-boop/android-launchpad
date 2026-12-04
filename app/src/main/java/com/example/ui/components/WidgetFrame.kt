package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.WidgetInstance
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpRedLive

@Composable
fun WidgetFrame(
    instance: WidgetInstance,
    editMode: Boolean,
    canMoveBack: Boolean,
    canMoveForward: Boolean,
    onMoveBack: () -> Unit,
    onMoveForward: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    transparentFrame: Boolean = false,
    content: @Composable () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val shape = RoundedCornerShape(22.dp)

    Box(modifier = modifier.fillMaxWidth()) {
        if (transparentFrame) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .then(
                        if (editMode) {
                            Modifier.border(2.dp, lp.accentBlue.copy(alpha = 0.7f), shape)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                content()
            }
        } else {
            Surface(
                shape = shape,
                color = lp.cardBg,
                border = BorderStroke(
                    width = if (editMode) 2.dp else 1.dp,
                    color = if (editMode) lp.accentBlue.copy(alpha = 0.7f) else lp.cardBorder,
                ),
                shadowElevation = if (lp.isDark) 6.dp else 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                content()
            }
        }

        if (editMode) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = lp.cardBg.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, lp.accentBlue.copy(alpha = 0.5f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.DragIndicator,
                        contentDescription = "Reorder widget",
                        tint = lp.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    IconButton(
                        onClick = onMoveBack,
                        enabled = canMoveBack,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("widget_move_prev_${instance.instanceId}"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Move widget earlier",
                            tint = if (canMoveBack) lp.textPrimary else lp.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveForward,
                        enabled = canMoveForward,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("widget_move_next_${instance.instanceId}"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Move widget later",
                            tint = if (canMoveForward) lp.textPrimary else lp.textMuted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onReplace,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("widget_replace_${instance.instanceId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "Replace widget",
                            tint = lp.accentBlue,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("widget_remove_${instance.instanceId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove widget",
                            tint = LpRedLive,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionKickerBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = lp.itemFill,
        border = BorderStroke(1.dp, lp.itemBorder),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = lp.accentBlue,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
