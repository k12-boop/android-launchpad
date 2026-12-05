package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FeedbackCategory
import com.example.data.firebase.FeedbackRepository
import com.example.data.firebase.FeedbackSubmission
import com.example.data.firebase.GoogleAuthHelper
import com.example.ui.FeedbackViewModel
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

private enum class FeedbackAccountMode {
    GOOGLE,
    GUEST,
}

@Composable
fun FeedbackDialog(
    activeScreen: String,
    onDismiss: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var accountMode by remember {
        mutableStateOf(
            if (Firebase.auth.currentUser != null) FeedbackAccountMode.GOOGLE else FeedbackAccountMode.GOOGLE
        )
    }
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

    // Attempt silent Google Sign-In when opening in Google mode
    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            GoogleAuthHelper.attemptAutoSignIn(context)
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
                .fillMaxWidth(0.94f)
                .heightIn(max = 700.dp)
                .testTag("feedback_dialog"),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // Header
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
                                imageVector = Icons.Default.Feedback,
                                contentDescription = null,
                                tint = lp.accentBlue,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Send Feedback",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = lp.textPrimary,
                            )
                            Text(
                                text = "Submit with or without a Google account",
                                style = MaterialTheme.typography.bodySmall,
                                color = lp.textSecondary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("feedback_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close feedback dialog",
                            tint = lp.textSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Mode Switcher: With Google vs Without Google
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = accountMode == FeedbackAccountMode.GOOGLE,
                        onClick = { accountMode = FeedbackAccountMode.GOOGLE },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text("With Google") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("feedback_mode_google"),
                    )
                    FilterChip(
                        selected = accountMode == FeedbackAccountMode.GUEST,
                        onClick = { accountMode = FeedbackAccountMode.GUEST },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.PersonOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text("Without Google") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("feedback_mode_guest"),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = lp.cardBorder)
                Spacer(modifier = Modifier.height(12.dp))

                if (accountMode == FeedbackAccountMode.GUEST) {
                    GuestFeedbackContent(activeScreen = activeScreen)
                } else {
                    val user = currentUser
                    if (user == null) {
                        FeedbackSignInGate(
                            signingIn = signingIn,
                            authError = authError,
                            onSignInClick = {
                                if (signingIn) return@FeedbackSignInGate
                                scope.launch {
                                    signingIn = true
                                    authError = null
                                    val result = GoogleAuthHelper.signInWithGoogle(context)
                                    signingIn = false
                                    result.onFailure { err ->
                                        if (err !is GetCredentialCancellationException) {
                                            authError = err.message ?: "Unable to sign in with Google."
                                        }
                                    }
                                }
                            },
                            onSwitchToGuest = { accountMode = FeedbackAccountMode.GUEST },
                        )
                    } else {
                        // Strictly scope FeedbackViewModel & Firestore listener to the authenticated UID
                        key(user.uid) {
                            val appContext = context.applicationContext
                            val vm: FeedbackViewModel = viewModel(
                                key = user.uid,
                                factory = viewModelFactory {
                                    initializer {
                                        val db = FeedbackRepository.resolveFirestore(appContext)
                                        FeedbackViewModel(
                                            uid = user.uid,
                                            repository = FeedbackRepository(db),
                                        )
                                    }
                                },
                            )

                            AuthenticatedFeedbackContent(
                                displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                                activeScreen = activeScreen,
                                viewModel = vm,
                                onSignOut = {
                                    scope.launch {
                                        GoogleAuthHelper.signOut(context)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IpLoggingNotice() {
    val lp = LocalLaunchPadColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = lp.subtleFill,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = lp.accentBlue,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Your IP address is logged with every submission for admin review and spam protection.",
                style = MaterialTheme.typography.labelSmall,
                color = lp.textSecondary,
            )
        }
    }
}

@Composable
private fun FeedbackSignInGate(
    signingIn: Boolean,
    authError: String?,
    onSignInClick: () -> Unit,
    onSwitchToGuest: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Sign in with Google",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = lp.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Sign in to link feedback to your account and track or remove your past submissions, or switch to Guest mode to submit without an account.",
            style = MaterialTheme.typography.bodySmall,
            color = lp.textSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        IpLoggingNotice()
        if (!authError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = authError,
                style = MaterialTheme.typography.bodySmall,
                color = LpRedLive,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onSignInClick,
            enabled = !signingIn,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = LpLightPrimary,
                contentColor = Color.White,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("feedback_google_signin_button"),
        ) {
            if (signingIn) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Signing in...", fontWeight = FontWeight.SemiBold)
            } else {
                Text("Sign in with Google", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        TextButton(
            onClick = onSwitchToGuest,
            modifier = Modifier.testTag("feedback_continue_without_google_button"),
        ) {
            Text("Continue without a Google account", color = lp.accentBlue)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuestFeedbackContent(activeScreen: String) {
    val lp = LocalLaunchPadColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var guestName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FeedbackCategory.GENERAL) }
    var rating by remember { mutableIntStateOf(5) }
    var message by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            IpLoggingNotice()
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = guestName,
                onValueChange = {
                    if (it.length <= FeedbackRepository.MAX_SUBMITTER_LABEL_LENGTH) {
                        guestName = it
                        errorMessage = null
                        successMessage = null
                    }
                },
                label = { Text("Your name (optional)") },
                placeholder = { Text("Guest") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feedback_guest_name_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            FeedbackFormFields(
                category = category,
                rating = rating,
                message = message,
                onSelectCategory = {
                    category = it
                    errorMessage = null
                    successMessage = null
                },
                onSelectRating = {
                    rating = it
                    errorMessage = null
                    successMessage = null
                },
                onUpdateMessage = {
                    if (it.length <= FeedbackRepository.MAX_MESSAGE_LENGTH) {
                        message = it
                        errorMessage = null
                        successMessage = null
                    }
                },
                errorMessage = errorMessage,
                successMessage = successMessage,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        FeedbackSubmitButton(
            submitting = submitting,
            enabled = !submitting && message.trim().length >= FeedbackRepository.MIN_MESSAGE_LENGTH,
            submitLabel = "Submit Without Google",
            submitTestTag = "feedback_guest_submit_button",
            onSubmit = {
                if (submitting) return@FeedbackSubmitButton
                scope.launch {
                    submitting = true
                    errorMessage = null
                    successMessage = null
                    val res = FeedbackRepository.submitGuestFeedback(
                        context = context,
                        category = category,
                        rating = rating,
                        message = message,
                        submitterName = guestName.ifBlank { null },
                        screen = activeScreen,
                    )
                    submitting = false
                    res.onSuccess {
                        message = ""
                        rating = 5
                        successMessage = "Thank you! Your guest feedback has been saved."
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Unable to submit guest feedback."
                    }
                }
            },
        )
    }
}

@Composable
private fun AuthenticatedFeedbackContent(
    displayName: String,
    activeScreen: String,
    viewModel: FeedbackViewModel,
    onSignOut: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        // Account bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = lp.subtleFill,
            border = BorderStroke(1.dp, lp.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Signed in as $displayName",
                    style = MaterialTheme.typography.labelMedium,
                    color = lp.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("feedback_signout_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = lp.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sign Out", color = lp.textSecondary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        IpLoggingNotice()
        Spacer(modifier = Modifier.height(12.dp))

        FeedbackFormFields(
            category = state.category,
            rating = state.rating,
            message = state.message,
            onSelectCategory = { viewModel.selectCategory(it) },
            onSelectRating = { viewModel.selectRating(it) },
            onUpdateMessage = { viewModel.updateMessage(it) },
            errorMessage = state.errorMessage,
            successMessage = state.successMessage,
        )

        Spacer(modifier = Modifier.height(10.dp))

        FeedbackSubmitButton(
            submitting = state.submitting,
            enabled = !state.submitting && state.message.trim().length >= FeedbackRepository.MIN_MESSAGE_LENGTH,
            submitLabel = "Submit Feedback",
            submitTestTag = "feedback_submit_button",
            onSubmit = { viewModel.submit(submitterLabel = displayName, activeScreen = activeScreen) },
        )

        if (state.submissions.isNotEmpty() || state.loadingSubmissions) {
            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = lp.cardBorder)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Your Recent Feedback",
                style = MaterialTheme.typography.labelLarge,
                color = lp.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (state.loadingSubmissions) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.submissions.take(10).forEach { item ->
                        FeedbackHistoryItem(
                            submission = item,
                            onDelete = { viewModel.deleteSubmission(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackFormFields(
    category: FeedbackCategory,
    rating: Int,
    message: String,
    onSelectCategory: (FeedbackCategory) -> Unit,
    onSelectRating: (Int) -> Unit,
    onUpdateMessage: (String) -> Unit,
    errorMessage: String?,
    successMessage: String?,
) {
    val lp = LocalLaunchPadColors.current

    Text(
        text = "Topic",
        style = MaterialTheme.typography.labelLarge,
        color = lp.textPrimary,
    )
    Spacer(modifier = Modifier.height(4.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        FeedbackCategory.entries.forEach { cat ->
            FilterChip(
                selected = category == cat,
                onClick = { onSelectCategory(cat) },
                label = { Text(cat.label) },
                modifier = Modifier.testTag("feedback_category_${cat.key}"),
            )
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Text(
        text = "Experience Rating",
        style = MaterialTheme.typography.labelLarge,
        color = lp.textPrimary,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (star in 1..5) {
            val filled = star <= rating
            IconButton(
                onClick = { onSelectRating(star) },
                modifier = Modifier.testTag("feedback_star_$star"),
            ) {
                Icon(
                    imageVector = if (filled) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Rate $star out of 5 stars",
                    tint = if (filled) Color(0xFFF59E0B) else lp.textMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$rating/5",
            style = MaterialTheme.typography.labelLarge,
            color = lp.textSecondary,
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
        value = message,
        onValueChange = onUpdateMessage,
        label = { Text("Your feedback") },
        placeholder = { Text("Tell us what worked well or what we should fix...") },
        minLines = 3,
        maxLines = 4,
        supportingText = {
            Text(
                text = "${message.trim().length}/${FeedbackRepository.MAX_MESSAGE_LENGTH} (min ${FeedbackRepository.MIN_MESSAGE_LENGTH} chars)",
                style = MaterialTheme.typography.labelSmall,
                color = lp.textMuted,
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("feedback_message_input"),
    )

    if (!errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = LpRedLive,
        )
    }

    if (!successMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = LpGreenSuccess,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = successMessage,
                style = MaterialTheme.typography.bodySmall,
                color = LpGreenSuccess,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun FeedbackSubmitButton(
    submitting: Boolean,
    enabled: Boolean,
    submitLabel: String,
    submitTestTag: String,
    onSubmit: () -> Unit,
) {
    Button(
        onClick = onSubmit,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = LpLightPrimary,
            contentColor = Color.White,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(submitTestTag),
    ) {
        if (submitting) {
            CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sending...")
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(submitLabel, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FeedbackHistoryItem(
    submission: FeedbackSubmission,
    onDelete: () -> Unit,
) {
    val lp = LocalLaunchPadColors.current
    val category = FeedbackCategory.fromKey(submission.category)
    val dateLabel = remember(submission.createdAt) {
        val date = submission.createdAt?.toDate()
        if (date != null) {
            SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(date)
        } else {
            "Just now"
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = lp.subtleFill,
        border = BorderStroke(1.dp, lp.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = category.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = lp.accentBlue,
                    )
                    Text(
                        text = "• ${submission.rating}★",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "• $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = lp.textMuted,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = submission.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = lp.textPrimary,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("feedback_delete_${submission.id}"),
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete feedback",
                    tint = lp.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
