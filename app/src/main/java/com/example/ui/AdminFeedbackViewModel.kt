package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FeedbackRepository
import com.example.data.firebase.FeedbackSubmission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminFeedbackUiState(
    val submissions: List<FeedbackSubmission> = emptyList(),
    val loading: Boolean = true,
    val errorMessage: String? = null,
)

class AdminFeedbackViewModel(
    private val repository: FeedbackRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminFeedbackUiState())
    val uiState: StateFlow<AdminFeedbackUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeAllFeedback()
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            errorMessage = e.message ?: "Unable to load feedback submissions.",
                        )
                    }
                }
                .collect { items ->
                    _uiState.update {
                        it.copy(
                            submissions = items,
                            loading = false,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    fun deleteSubmission(feedbackId: String) {
        viewModelScope.launch {
            repository.deleteFeedback(feedbackId).onFailure { err ->
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Unable to delete feedback submission.")
                }
            }
        }
    }
}
