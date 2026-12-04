package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PublicGuestEventInfo
import com.example.ui.components.SectionKickerBadge
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpRedLive
import com.example.util.DateTimeUtils
import com.example.util.SafeUrlHelper

@Composable
fun GuestJoinScreen(
    token: String?,
    info: PublicGuestEventInfo?,
    loading: Boolean,
    error: String?,
    onLookupToken: (String) -> Unit,
    onJoin: (String, String, (Result<String>) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current

    var tokenInput by remember(token) { mutableStateOf(token.orEmpty()) }
    var guestName by remember { mutableStateOf("") }
    var joining by remember { mutableStateOf(false) }
    var joinError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                SectionKickerBadge(text = "GUEST LIVE LESSON LOBBY")
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Default.People, contentDescription = null, tint = lp.accentBlue)
                    Text(
                        text = "Join as a Guest",
                        style = MaterialTheme.typography.headlineSmall,
                        color = lp.textPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Paste a Canvas Launch Pad guest invite link or token (gst-...) to enter a BigBlueButton or Live Lesson session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = lp.textSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Guest Token or Invite Link") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("guest_token_input"),
                    )
                    Button(
                        onClick = {
                            val clean = tokenInput.trim().substringAfterLast("/")
                            if (clean.isNotBlank()) onLookupToken(clean)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = lp.pillButtonBg,
                            contentColor = lp.pillButtonFg,
                        ),
                        modifier = Modifier.testTag("guest_lookup_button"),
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Lookup guest invite")
                    }
                }
            }
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = lp.accentBlue)
            }
        } else if (!error.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, LpRedLive.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LpRedLive,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else if (info != null) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = info.courseName.ifBlank { "LIVE SESSION" }.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = lp.accentBlue,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = info.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = lp.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Hosted by ${info.hostName} • ${DateTimeUtils.formatDueDateTime(info.startAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = lp.textSecondary,
                    )
                    if (info.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = info.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = lp.textPrimary,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = guestName,
                        onValueChange = { guestName = it },
                        label = { Text("Your Full Name") },
                        placeholder = { Text("Enter your name to join") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest_name_input"),
                    )

                    if (!joinError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(joinError!!, style = MaterialTheme.typography.bodySmall, color = LpRedLive)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (guestName.trim().isEmpty()) {
                                joinError = "Please enter your name before joining."
                                return@Button
                            }
                            joinError = null
                            joining = true
                            onJoin(info.token, guestName.trim()) { res ->
                                joining = false
                                res.onSuccess { url ->
                                    SafeUrlHelper.openExternalUrl(context, url)
                                }.onFailure { err ->
                                    joinError = err.message ?: "Unable to launch guest session."
                                }
                            }
                        },
                        enabled = !joining,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = lp.pillButtonBg,
                            contentColor = lp.pillButtonFg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest_join_submit_button"),
                    ) {
                        if (joining) {
                            CircularProgressIndicator(
                                color = lp.pillButtonFg,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (joining) "Preparing Seat..." else "Join Live Session",
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
