package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CanvasCourse
import com.example.data.model.CanvasItemCategory
import com.example.data.model.WidgetInstance
import com.example.data.model.WidgetType
import com.example.data.model.isQuickLink
import com.example.ui.LaunchPadUiState
import com.example.ui.components.ClassConnectBellWidget
import com.example.ui.components.CoursesSection
import com.example.ui.components.QuickLinkWidget
import com.example.ui.components.TimeWeatherWidget
import com.example.ui.components.TodaysFocusWidget
import com.example.ui.components.UpcomingListWidget
import com.example.ui.components.WidgetFrame
import com.example.ui.theme.LocalLaunchPadColors
import com.example.util.DateTimeUtils

@Composable
fun StudentDashboardContent(
    state: LaunchPadUiState,
    gridColumns: Int,
    onRefresh: () -> Unit,
    onToggleEditMode: () -> Unit,
    onResetLayout: () -> Unit,
    onOpenAddWidget: () -> Unit,
    onOpenReplaceWidget: (String) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onMoveWidget: (String, Int) -> Unit,
    onSelectCourse: (CanvasCourse) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenRecordings: () -> Unit,
    onToggleBellEnabled: () -> Unit,
    onRingBell: () -> Unit,
    onStopBell: () -> Unit,
    onToggleWeatherUnit: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSearchWeatherLocation: (String) -> Unit,
    onUseWeatherGps: (Double, Double) -> Unit,
    onResetWeatherAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val connected = state.config?.authenticated == true && state.dashboard != null
    val shortName = state.dashboard?.profile?.shortName?.takeIf { it.isNotBlank() }
    val greeting = if (shortName != null) "Hi, $shortName!" else "Hi there!"
    val domain = state.config?.canvasDomain
    val syncedLabel = state.dashboard?.syncedAt?.let { DateTimeUtils.formatTimeOnly(it) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Greeting & Action Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineMedium,
                    color = lp.textPrimary,
                )
                val subtitle = when {
                    domain != null && syncedLabel != null -> "$domain • Synced $syncedLabel"
                    domain != null -> domain
                    else -> "Customizable Canvas LMS Dashboard"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = lp.textSecondary,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("dashboard_sync_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync Canvas", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sync")
                }

                if (state.editMode) {
                    OutlinedButton(
                        onClick = onResetLayout,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("dashboard_reset_layout_button"),
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Reset layout", modifier = Modifier.size(16.dp))
                    }
                }

                Button(
                    onClick = onToggleEditMode,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.editMode) lp.pillButtonBg else lp.cardBg,
                        contentColor = if (state.editMode) lp.pillButtonFg else lp.textPrimary,
                    ),
                    border = if (state.editMode) null else BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.testTag("dashboard_edit_mode_button"),
                ) {
                    Icon(
                        imageVector = if (state.editMode) Icons.Default.Check else Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (state.editMode) "Done" else "Edit", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Responsive Widget Grid
        val widgets = state.widgets
        if (gridColumns <= 1) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                widgets.forEachIndexed { index, instance ->
                    RenderWidgetItem(
                        instance = instance,
                        index = index,
                        total = widgets.size,
                        state = state,
                        connected = connected,
                        onOpenReplaceWidget = onOpenReplaceWidget,
                        onRemoveWidget = onRemoveWidget,
                        onMoveWidget = onMoveWidget,
                        onOpenCalendar = onOpenCalendar,
                        onToggleBellEnabled = onToggleBellEnabled,
                        onRingBell = onRingBell,
                        onStopBell = onStopBell,
                        onToggleWeatherUnit = onToggleWeatherUnit,
                        onRefreshWeather = onRefreshWeather,
                        onSearchWeatherLocation = onSearchWeatherLocation,
                        onUseWeatherGps = onUseWeatherGps,
                        onResetWeatherAuto = onResetWeatherAuto,
                    )
                }
                if (state.editMode) {
                    AddWidgetPlaceholderCard(onClick = onOpenAddWidget)
                }
            }
        } else {
            // Pair widgets into responsive rows; TODAYS_FOCUS spans full row on 2-col layout
            val rows = buildList<List<Pair<Int, WidgetInstance>>> {
                var currentRow = mutableListOf<Pair<Int, WidgetInstance>>()
                widgets.forEachIndexed { idx, w ->
                    if (w.type == WidgetType.TODAYS_FOCUS) {
                        if (currentRow.isNotEmpty()) {
                            add(currentRow)
                            currentRow = mutableListOf()
                        }
                        add(listOf(idx to w))
                    } else {
                        currentRow.add(idx to w)
                        if (currentRow.size == gridColumns) {
                            add(currentRow)
                            currentRow = mutableListOf()
                        }
                    }
                }
                if (currentRow.isNotEmpty()) add(currentRow)
            }

            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        rowItems.forEach { (idx, inst) ->
                            RenderWidgetItem(
                                instance = inst,
                                index = idx,
                                total = widgets.size,
                                state = state,
                                connected = connected,
                                onOpenReplaceWidget = onOpenReplaceWidget,
                                onRemoveWidget = onRemoveWidget,
                                onMoveWidget = onMoveWidget,
                                onOpenCalendar = onOpenCalendar,
                                onToggleBellEnabled = onToggleBellEnabled,
                                onRingBell = onRingBell,
                                onStopBell = onStopBell,
                                onToggleWeatherUnit = onToggleWeatherUnit,
                                onRefreshWeather = onRefreshWeather,
                                onSearchWeatherLocation = onSearchWeatherLocation,
                                onUseWeatherGps = onUseWeatherGps,
                                onResetWeatherAuto = onResetWeatherAuto,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowItems.size == 1 && rowItems.first().second.type != WidgetType.TODAYS_FOCUS) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (state.editMode) {
                    AddWidgetPlaceholderCard(onClick = onOpenAddWidget)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Enrolled Courses Section
        CoursesSection(
            courses = state.dashboard?.courses.orEmpty(),
            connected = connected,
            columns = if (gridColumns >= 2) 2 else 1,
            onSelectCourse = onSelectCourse,
            onOpenRecordings = onOpenRecordings,
        )
    }
}

@Composable
private fun RenderWidgetItem(
    instance: WidgetInstance,
    index: Int,
    total: Int,
    state: LaunchPadUiState,
    connected: Boolean,
    onOpenReplaceWidget: (String) -> Unit,
    onRemoveWidget: (String) -> Unit,
    onMoveWidget: (String, Int) -> Unit,
    onOpenCalendar: () -> Unit,
    onToggleBellEnabled: () -> Unit,
    onRingBell: () -> Unit,
    onStopBell: () -> Unit,
    onToggleWeatherUnit: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSearchWeatherLocation: (String) -> Unit,
    onUseWeatherGps: (Double, Double) -> Unit,
    onResetWeatherAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val transparent = instance.type == WidgetType.TIME_WEATHER || instance.type.isQuickLink()
    val items = state.dashboard?.items.orEmpty()
    val courses = state.dashboard?.courses.orEmpty()

    WidgetFrame(
        instance = instance,
        editMode = state.editMode,
        canMoveBack = index > 0,
        canMoveForward = index < total - 1,
        onMoveBack = { onMoveWidget(instance.instanceId, -1) },
        onMoveForward = { onMoveWidget(instance.instanceId, 1) },
        onReplace = { onOpenReplaceWidget(instance.instanceId) },
        onRemove = { onRemoveWidget(instance.instanceId) },
        transparentFrame = transparent,
        modifier = modifier,
    ) {
        when (instance.type) {
            WidgetType.TODAYS_FOCUS -> TodaysFocusWidget(
                items = items,
                courses = courses,
                connected = connected,
            )
            WidgetType.TIME_WEATHER -> TimeWeatherWidget(
                weather = state.weather,
                unit = state.weatherUnit,
                loading = state.weatherLoading,
                error = state.weatherError,
                onToggleUnit = onToggleWeatherUnit,
                onRefresh = onRefreshWeather,
                onSearchLocation = onSearchWeatherLocation,
                onUseGps = onUseWeatherGps,
                onResetAuto = onResetWeatherAuto,
            )
            WidgetType.CLASS_CONNECT_BELL -> ClassConnectBellWidget(
                items = state.allKnownItems,
                nowMs = state.nowMs,
                bellEnabled = state.bellEnabled,
                bellRinging = state.bellRinging,
                onToggleBellEnabled = onToggleBellEnabled,
                onRingBell = onRingBell,
                onStopBell = onStopBell,
            )
            WidgetType.UPCOMING_ASSIGNMENTS -> UpcomingListWidget(
                title = "Upcoming Assignments",
                category = CanvasItemCategory.ASSIGNMENT,
                items = items,
                courses = courses,
                connected = connected,
            )
            WidgetType.UPCOMING_CLASS_CONNECT -> UpcomingListWidget(
                title = "Upcoming Live Lesson",
                category = CanvasItemCategory.CLASS_CONNECT,
                items = items,
                courses = courses,
                connected = connected,
            )
            WidgetType.UPCOMING_LESSONS -> UpcomingListWidget(
                title = "Upcoming Lessons",
                category = CanvasItemCategory.LESSON,
                items = items,
                courses = courses,
                connected = connected,
            )
            WidgetType.QUICK_INBOX,
            WidgetType.QUICK_CALENDAR,
            WidgetType.QUICK_GRADES,
            WidgetType.QUICK_LIBRARY,
            -> QuickLinkWidget(
                type = instance.type,
                canvasBaseUrl = state.dashboard?.canvasBaseUrl ?: state.config?.canvasBaseUrl,
                courses = courses,
                onOpenInAppCalendar = if (instance.type == WidgetType.QUICK_CALENDAR) onOpenCalendar else null,
            )
        }
    }
}

@Composable
private fun AddWidgetPlaceholderCard(onClick: () -> Unit) {
    val lp = LocalLaunchPadColors.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = lp.subtleFill,
        border = BorderStroke(1.5.dp, lp.accentBlue.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("add_widget_card_button"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 26.dp, horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.AddCircleOutline,
                contentDescription = null,
                tint = lp.accentBlue,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Add Widget to Launch Pad",
                style = MaterialTheme.typography.titleMedium,
                color = lp.accentBlue,
            )
        }
    }
}
