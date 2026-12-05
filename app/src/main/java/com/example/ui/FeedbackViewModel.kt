package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FeedbackCategory
import com.example.data.firebase.FeedbackRepository
import com.example.data.firebase.FeedbackSubmission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedbackUiState(
    val category: FeedbackCategory = FeedbackCategory.GENERAL,
    val rating: Int = 5,
    val message: String = "",
    val submitting: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val submissions: List<FeedbackSubmission> = emptyList(),
    val loadingSubmissions: Boolean = true,
)

class FeedbackViewModel(
    private val uid: String,
    private val repository: FeedbackRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedbackUiState())
    val uiState: StateFlow<FeedbackUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeUserFeedback(uid)
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            loadingSubmissions = false,
                            errorMessage = e.message ?: "Unable to load your previous feedback.",
                        )
                    }
                }
                .collect { items ->
                    _uiState.update {
                        it.copy(
                            submissions = items,
                            loadingSubmissions = false,
                        )
                    }
                }
        }
    }

    fun selectCategory(category: FeedbackCategory) {
        _uiState.update { it.copy(category = category, errorMessage = null, successMessage = null) }
    }

    fun selectRating(rating: Int) {
        _uiState.update { it.copy(rating = rating.coerceIn(1, 5), errorMessage = null, successMessage = null) }
    }

    fun updateMessage(message: String) {
        if (message.length <= FeedbackRepository.MAX_MESSAGE_LENGTH) {
            _uiState.update { it.copy(message = message, errorMessage = null, successMessage = null) }
        }
    }

    fun submit(submitterLabel: String?, activeScreen: String?) {
        val current = _uiState.value
        if (current.submitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(submitting = true, errorMessage = null, successMessage = null) }
            val result = repository.submitFeedback(
                userId = uid,
                submitterLabel = submitterLabel,
                category = current.category,
                rating = current.rating,
                message = current.message,
                screen = activeScreen,
            )
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        submitting = false,
                        message = "",
                        rating = 5,
                        successMessage = "Thank you! Your feedback has been saved.",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        submitting = false,
                        errorMessage = err.message ?: "Unable to submit feedback.",
                    )
                }
            }
        }
    }

    fun deleteSubmission(feedbackId: String) {
        viewModelScope.launch {
            repository.deleteFeedback(feedbackId).onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Unable to delete feedback.")
                }
            }
        }
    }
}
