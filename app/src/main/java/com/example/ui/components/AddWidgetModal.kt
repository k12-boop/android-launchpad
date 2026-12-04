package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.WIDGET_CATALOG
import com.example.data.model.WidgetType
import com.example.ui.theme.LocalLaunchPadColors

@Composable
fun AddWidgetModal(
    isReplaceMode: Boolean,
    onSelect: (WidgetType) -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    var search by remember { mutableStateOf("") }

    val filtered = remember(search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) WIDGET_CATALOG
        else WIDGET_CATALOG.filter {
            it.title.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 600.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isReplaceMode) "Replace Widget" else "Add Widget",
                        style = MaterialTheme.typography.titleLarge,
                        color = lp.textPrimary,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("add_widget_close_button"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = lp.textSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search widgets...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_widget_search_input"),
                )

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    items(filtered, key = { it.type.name }) { entry ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelect(entry.type) }
                                .testTag("catalog_widget_${entry.type.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = lp.textPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = lp.textSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = "Select ${entry.title}",
                                    tint = lp.accentBlue,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
