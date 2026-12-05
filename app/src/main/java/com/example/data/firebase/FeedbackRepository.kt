package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.R
import com.example.data.network.IpAddressResolver
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

enum class FeedbackCategory(val key: String, val label: String) {
    BUG("bug", "Bug Report"),
    FEATURE("feature", "Feature Request"),
    LIVE_LESSON("live_lesson", "Live Lesson"),
    GENERAL("general", "General");

    companion object {
        fun fromKey(key: String): FeedbackCategory =
            entries.firstOrNull { it.key == key } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class FeedbackSubmission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val submissionMode: String = "google",
    val submitterLabel: String = "",
    val ipAddress: String = "",
    val category: String = FeedbackCategory.GENERAL.key,
    val rating: Long = 5L,
    val message: String = "",
    val appVersion: String = "",
    val screen: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

class FeedbackRepository(
    private val db: FirebaseFirestore,
) {
    companion object {
        private const val COLLECTION_FEEDBACK = "feedback"
        const val MIN_MESSAGE_LENGTH = 5
        const val MAX_MESSAGE_LENGTH = 1000
        const val MAX_SUBMITTER_LABEL_LENGTH = 80
        const val ADMIN_EMAIL = "hatsunemikufanhah@gmail.com"

        fun isVerifiedAdmin(user: FirebaseUser?): Boolean {
            return user != null &&
                user.isEmailVerified &&
                user.email?.equals(ADMIN_EMAIL, ignoreCase = true) == true
        }

        /**
         * Always resolves the provisioned named Firestore database via R.string.firestore_database_id.
         */
        fun resolveFirestore(context: Context): FirebaseFirestore {
            val databaseId = context.getString(R.string.firestore_database_id)
            return FirebaseFirestore.getInstance(databaseId)
        }

        suspend fun submitGuestFeedback(
            context: Context,
            category: FeedbackCategory,
            rating: Int,
            message: String,
            submitterName: String?,
            screen: String?,
        ): Result<Unit> {
            val trimmed = message.trim()
            if (rating !in 1..5) {
                return Result.failure(IllegalArgumentException("Please select a rating between 1 and 5 stars."))
            }
            if (trimmed.length < MIN_MESSAGE_LENGTH) {
                return Result.failure(IllegalArgumentException("Feedback message must be at least $MIN_MESSAGE_LENGTH characters."))
            }
            if (trimmed.length > MAX_MESSAGE_LENGTH) {
                return Result.failure(IllegalArgumentException("Feedback message must be $MAX_MESSAGE_LENGTH characters or fewer."))
            }

            val resolvedIp = IpAddressResolver.resolvePublicIp()
            val db = resolveFirestore(context.applicationContext)
            val docRef = db.collection(COLLECTION_FEEDBACK).document()
            val payload = mapOf(
                "userId" to "guest",
                "submissionMode" to "guest",
                "submitterLabel" to (submitterName?.trim()?.takeIf { it.isNotEmpty() } ?: "Guest").take(MAX_SUBMITTER_LABEL_LENGTH),
                "ipAddress" to resolvedIp,
                "category" to category.key,
                "rating" to rating,
                "message" to trimmed,
                "appVersion" to BuildConfig.VERSION_NAME.ifBlank { "1.0.0" }.take(32),
                "screen" to screen?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            return try {
                docRef.set(payload).await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logFirestoreError(e, OperationType.CREATE, "$COLLECTION_FEEDBACK/${docRef.id}")
                Result.failure(IllegalStateException("Could not save guest feedback. Please check your connection and try again.", e))
            }
        }
    }

    /**
     * Streams feedback submitted by [userId]. Uses a single-field equality filter matching
     * firestore.rules (`resource.data.userId == request.auth.uid`) and sorts client-side to
     * avoid requiring a composite index.
     */
    fun observeUserFeedback(userId: String): Flow<List<FeedbackSubmission>> {
        return db.collection(COLLECTION_FEEDBACK)
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        FeedbackSubmission::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                logFirestoreError(error, OperationType.LIST, COLLECTION_FEEDBACK)
                throw error
            }
    }

    /**
     * Admin-only real-time stream of ALL feedback submissions (both Google-authenticated and Guest),
     * including logged IP addresses. Caller MUST gate on [isVerifiedAdmin] before subscribing.
     */
    fun observeAllFeedback(): Flow<List<FeedbackSubmission>> {
        return db.collection(COLLECTION_FEEDBACK)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        FeedbackSubmission::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                logFirestoreError(error, OperationType.LIST, COLLECTION_FEEDBACK)
                throw error
            }
    }

    suspend fun submitFeedback(
        userId: String,
        submitterLabel: String?,
        category: FeedbackCategory,
        rating: Int,
        message: String,
        screen: String? = null,
    ): Result<Unit> {
        val trimmed = message.trim()
        if (userId.isBlank()) {
            return Result.failure(IllegalStateException("Please sign in with Google to submit feedback."))
        }
        if (rating !in 1..5) {
            return Result.failure(IllegalArgumentException("Please select a rating between 1 and 5 stars."))
        }
        if (trimmed.length < MIN_MESSAGE_LENGTH) {
            return Result.failure(IllegalArgumentException("Feedback message must be at least $MIN_MESSAGE_LENGTH characters."))
        }
        if (trimmed.length > MAX_MESSAGE_LENGTH) {
            return Result.failure(IllegalArgumentException("Feedback message must be $MAX_MESSAGE_LENGTH characters or fewer."))
        }

        val resolvedIp = IpAddressResolver.resolvePublicIp()
        val docRef = db.collection(COLLECTION_FEEDBACK).document()
        val payload = mapOf(
            "userId" to userId,
            "submissionMode" to "google",
            "submitterLabel" to submitterLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SUBMITTER_LABEL_LENGTH),
            "ipAddress" to resolvedIp,
            "category" to category.key,
            "rating" to rating,
            "message" to trimmed,
            "appVersion" to BuildConfig.VERSION_NAME.ifBlank { "1.0.0" }.take(32),
            "screen" to screen?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
            "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

        return try {
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.CREATE, "$COLLECTION_FEEDBACK/${docRef.id}")
            Result.failure(IllegalStateException("Could not save feedback. Please check your connection and try again.", e))
        }
    }

    suspend fun deleteFeedback(feedbackId: String): Result<Unit> {
        if (feedbackId.isBlank()) return Result.failure(IllegalArgumentException("Invalid feedback ID."))
        return try {
            db.collection(COLLECTION_FEEDBACK).document(feedbackId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFirestoreError(e, OperationType.DELETE, "$COLLECTION_FEEDBACK/$feedbackId")
            Result.failure(IllegalStateException("Could not delete feedback entry.", e))
        }
    }
}
