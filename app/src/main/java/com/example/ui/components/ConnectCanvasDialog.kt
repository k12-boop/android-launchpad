package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpLightPrimary
import com.example.ui.theme.LpRedLive

@Composable
fun ConnectCanvasDialog(
    initialCanvasDomain: String?,
    hasOAuth: Boolean,
    onOAuthConnect: () -> Unit,
    onTokenConnect: (baseUrl: String, token: String, onResult: (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current

    var canvasUrl by remember { mutableStateOf(initialCanvasDomain.orEmpty()) }
    var accessToken by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!connecting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("connect_canvas_dialog"),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(LpLightPrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = lp.accentBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Connect to Canvas",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = lp.textPrimary,
                            )
                            Text(
                                text = "Sync your courses, schedule, and grades",
                                style = MaterialTheme.typography.bodySmall,
                                color = lp.textSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !connecting,
                        modifier = Modifier.testTag("connect_canvas_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close connect dialog",
                            tint = lp.textSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = lp.cardBorder)
                Spacer(modifier = Modifier.height(14.dp))

                if (hasOAuth) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOAuthConnect()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LpLightPrimary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("connect_canvas_oauth_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Login,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with School Canvas OAuth", fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = lp.cardBorder)
                        Text(
                            text = "or use Access Token",
                            style = MaterialTheme.typography.labelSmall,
                            color = lp.textMuted,
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = lp.cardBorder)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                OutlinedTextField(
                    value = canvasUrl,
                    onValueChange = {
                        canvasUrl = it
                        errorMessage = null
                    },
                    label = { Text("School Canvas URL") },
                    placeholder = { Text("myschool.instructure.com") },
                    singleLine = true,
                    enabled = !connecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_canvas_url_input"),
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = accessToken,
                    onValueChange = {
                        accessToken = it
                        errorMessage = null
                    },
                    label = { Text("Canvas Access Token") },
                    placeholder = { Text("Paste your Canvas token") },
                    singleLine = true,
                    enabled = !connecting,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showToken) "Hide token" else "Show token",
                            )
                        }
                    },
                    supportingText = {
                        Text(
                            text = "Find this in Canvas → Account → Settings → + New Access Token. Stored privately on this device.",
                            style = MaterialTheme.typography.labelSmall,
                            color = lp.textMuted,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_canvas_token_input"),
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = LpRedLive,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (connecting) return@Button
                        connecting = true
                        errorMessage = null
                        onTokenConnect(canvasUrl, accessToken) { result ->
                            connecting = false
                            result.onSuccess {
                                onDismiss()
                            }.onFailure { err ->
                                errorMessage = err.message ?: "Unable to connect to Canvas."
                            }
                        }
                    },
                    enabled = !connecting && canvasUrl.trim().isNotEmpty() && accessToken.trim().isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LpLightPrimary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("connect_canvas_submit_button"),
                ) {
                    if (connecting) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connecting...")
                    } else {
                        Text("Connect to Canvas", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
