package com.lnconnect.app.ui.screens.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.repo.AiRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LnAiMessage(val role: String, val content: String)
data class LnAiUiState(
    val messages: List<LnAiMessage> = emptyList(),
    val isSending: Boolean = false,
    val error: String? = null,
    val conversationId: String? = null
)

@HiltViewModel
class LnAiViewModel @Inject constructor(private val repository: AiRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(LnAiUiState())
    val uiState: StateFlow<LnAiUiState> = _uiState.asStateFlow()

    fun sendMessage(rawMessage: String) {
        val message = rawMessage.trim()
        val current = _uiState.value
        if (message.isEmpty() || current.isSending) return
        _uiState.value = current.copy(messages = current.messages + LnAiMessage("user", message), isSending = true, error = null)
        viewModelScope.launch {
            repository.sendMessage(message, current.conversationId)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", response.answer),
                        conversationId = response.conversationId,
                        isSending = false,
                        error = null
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(isSending = false, error = error.message ?: "Tidak dapat menghubungi LN AI.")
                }
        }
    }

    fun newConversation() { _uiState.value = LnAiUiState() }
    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }
}
