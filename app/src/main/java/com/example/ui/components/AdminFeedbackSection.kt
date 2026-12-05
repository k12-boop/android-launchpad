package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FeedbackCategory
import com.example.data.firebase.FeedbackRepository
import com.example.data.firebase.FeedbackSubmission
import com.example.data.firebase.GoogleAuthHelper
import com.example.ui.AdminFeedbackViewModel
import com.example.ui.theme.LocalLaunchPadColors
import com.example.ui.theme.LpGreenSuccess
import com.example.ui.theme.LpLightPrimary
import com.example.ui.theme.LpRedLive
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminFeedbackSection(modifier: Modifier = Modifier) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var signingIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    when {
        user == null -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = lp.accentBlue,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Admin Feedback Inbox",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = lp.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sign in with your verified admin Google account to review all Google and Guest feedback submissions along with logged IP addresses.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lp.textSecondary,
                    )
                    if (!authError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(authError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = LpRedLive)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (signingIn) return@Button
                            scope.launch {
                                signingIn = true
                                authError = null
                                val res = GoogleAuthHelper.signInWithGoogle(context)
                                signingIn = false
                                res.onFailure { err ->
                                    if (err !is GetCredentialCancellationException) {
                                        authError = err.message ?: "Admin Google Sign-In failed."
                                    }
                                }
                            }
                        },
                        enabled = !signingIn,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LpLightPrimary,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_feedback_signin_button"),
                    ) {
                        Text(if (signingIn) "Signing in..." else "Sign in with Admin Google Account")
                    }
                }
            }
        }

        !FeedbackRepository.isVerifiedAdmin(user) -> {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, lp.cardBorder),
                modifier = modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Admin Verification Required",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = lp.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Signed in as ${user.email ?: "unknown account"}. Only the verified administrator Google account can access the full feedback inbox and IP logs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = lp.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch { GoogleAuthHelper.signOut(context) }
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Switch Google Account")
                    }
                }
            }
        }

        else -> {
            key(user.uid) {
                val appContext = context.applicationContext
                val vm: AdminFeedbackViewModel = viewModel(
                    key = "admin_feedback_${user.uid}",
                    factory = viewModelFactory {
                        initializer {
                            val db = FeedbackRepository.resolveFirestore(appContext)
                            AdminFeedbackViewModel(FeedbackRepository(db))
                        }
                    },
                )
                AdminFeedbackInboxContent(viewModel = vm, modifier = modifier)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminFeedbackInboxContent(
    viewModel: AdminFeedbackViewModel,
    modifier: Modifier = Modifier,
) {
    val lp = LocalLaunchPadColors.current
    val clipboard = LocalClipboardManager.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedMode by remember { mutableStateOf<String?>(null) } // null, "google", "guest"
    var copiedIpId by remember { mutableStateOf<String?>(null) }

    val allItems = state.submissions
    val googleCount = remember(allItems) { allItems.count { it.submissionMode != "guest" } }
    val guestCount = remember(allItems) { allItems.count { it.submissionMode == "guest" } }
    val avgRating = remember(allItems) {
        if (allItems.isEmpty()) 0.0 else allItems.map { it.rating }.average()
    }

    val filtered = remember(allItems, searchQuery, selectedCategory, selectedMode) {
        val q = searchQuery.trim().lowercase()
        allItems.filter { item ->
            val matchCat = selectedCategory == null || item.category == selectedCategory
            val matchMode = when (selectedMode) {
                "guest" -> item.submissionMode == "guest"
                "google" -> item.submissionMode != "guest"
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                item.message.lowercase().contains(q) ||
                item.ipAddress.lowercase().contains(q) ||
                item.submitterLabel.lowercase().contains(q) ||
                item.screen.lowercase().contains(q)
            matchCat && matchMode && matchQuery
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Summary KPI strip
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricTile(label = "Total", value = allItems.size.toString(), accent = lp.accentBlue)
                MetricTile(
                    label = "Avg Rating",
                    value = if (allItems.isEmpty()) "—" else String.format(Locale.US, "%.1f★", avgRating),
                    accent = Color(0xFFF59E0B),
                )
                MetricTile(label = "Google", value = googleCount.toString(), accent = LpGreenSuccess)
                MetricTile(label = "Guest", value = guestCount.toString(), accent = lp.textPrimary)
            }
        }

        // Search & filters
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = lp.cardBg,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search feedback, submitter, or IP address...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_feedback_search"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedMode == null,
                        onClick = { selectedMode = null },
                        label = { Text("All Accounts") },
                    )
                    FilterChip(
                        selected = selectedMode == "google",
                        onClick = { selectedMode = if (selectedMode == "google") null else "google" },
                        label = { Text("Google ($googleCount)") },
                    )
                    FilterChip(
                        selected = selectedMode == "guest",
                        onClick = { selectedMode = if (selectedMode == "guest") null else "guest" },
                        label = { Text("No Google ($guestCount)") },
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All Topics") },
                    )
                    FeedbackCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.key,
                            onClick = {
                                selectedCategory = if (selectedCategory == cat.key) null else cat.key
                            },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = lp.cardBg,
                border = BorderStroke(1.dp, LpRedLive.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = LpRedLive,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        when {
            state.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = lp.accentBlue)
                }
            }

            filtered.isEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = lp.cardBg,
                    border = BorderStroke(1.dp, lp.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (allItems.isEmpty()) "No feedback submissions yet." else "No feedback matches your search or filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = lp.textSecondary,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    filtered.forEach { item ->
                        AdminFeedbackCard(
                            submission = item,
                            ipCopied = copiedIpId == item.id,
                            onCopyIp = { ip ->
                                clipboard.setText(AnnotatedString(ip))
                                copiedIpId = item.id
                            },
                            onDelete = { viewModel.deleteSubmission(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, accent: Color) {
    val lp = LocalLaunchPadColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = accent,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = lp.textSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminFeedbackCard(
    submission: FeedbackSubmission,
    ipCopied: Boolean,
    onCopyIp: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val category = FeedbackCategory.fromKey(submission.category)
    val isGuest = submission.submissionMode == "guest"
    val dateLabel = remember(submission.createdAt) {
        val date = submission.createdAt?.toDate()
        if (date != null) {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(date)
        } else {
            "Just now"
        }
    }
    val ipDisplay = submission.ipAddress.ifBlank { "unavailable" }
    val submitterDisplay = submission.submitterLabel.ifBlank { if (isGuest) "Guest" else "Google User" }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = lp.cardBg,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_feedback_card_${submission.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = category.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = lp.accentBlue,
                        )
                        Text(
                            text = "${submission.rating}★",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF59E0B),
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = lp.textMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Account Mode Pill
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.cardBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isGuest) Icons.Default.PersonOutline else Icons.Default.AccountCircle,
                                    contentDescription = null,
                                    tint = if (isGuest) lp.textSecondary else LpGreenSuccess,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${if (isGuest) "Guest" else "Google"} • $submitterDisplay",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = lp.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // IP Address Pill (tap to copy)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = lp.subtleFill,
                            border = BorderStroke(1.dp, lp.accentBlue.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onCopyIp(ipDisplay) }
                                .testTag("admin_feedback_ip_${submission.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = lp.accentBlue,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (ipCopied) "Copied IP" else "IP: $ipDisplay",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = lp.textPrimary,
                                )
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy IP address",
                                    tint = lp.textMuted,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("admin_feedback_delete_${submission.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete feedback entry",
                        tint = lp.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = submission.message,
                style = MaterialTheme.typography.bodyMedium,
                color = lp.textPrimary,
            )

            if (submission.screen.isNotBlank() || submission.appVersion.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = listOfNotNull(
                        submission.screen.takeIf { it.isNotBlank() }?.let { "Screen: $it" },
                        submission.appVersion.takeIf { it.isNotBlank() }?.let { "v$it" },
                    ).joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = lp.textMuted,
                )
            }
        }
    }
}
