package com.lnconnect.app.ui.screens.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.repo.AiRepository
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class LnAiMessage(val role: String, val content: String, val imagePath: String? = null)
data class LnAiUiState(
    val messages: List<LnAiMessage> = emptyList(),
    val isSending: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val conversationId: String? = null
)

@HiltViewModel
class LnAiViewModel @Inject constructor(
    private val repository: AiRepository,
    private val chatRepository: ChatRepository,
    private val mediaHelper: MediaHelper,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(LnAiUiState())
    val uiState: StateFlow<LnAiUiState> = _uiState.asStateFlow()

    /** Daftar chat untuk pilihan tujuan tombol "Kirim ke chat". */
    val chats = chatRepository.activeChatsFlow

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

    fun generateImage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val current = _uiState.value
        if (prompt.length < 3 || current.isSending) return
        _uiState.value = current.copy(
            messages = current.messages + LnAiMessage("user", prompt),
            isSending = true,
            isGeneratingImage = true,
            error = null
        )
        viewModelScope.launch {
            repository.generateImage(prompt)
                .mapCatching { response ->
                    withContext(Dispatchers.IO) {
                        val bytes = Base64.decode(response.imageBase64, Base64.DEFAULT)
                        val dir = File(context.cacheDir, "ai_images").apply { mkdirs() }
                        File(dir, "${UUID.randomUUID()}.jpg").also { it.writeBytes(bytes) }.absolutePath
                    }
                }
                .onSuccess { path ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", "Ini gambarnya ✨", imagePath = path),
                        isSending = false,
                        isGeneratingImage = false,
                        error = null
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isSending = false,
                        isGeneratingImage = false,
                        error = error.message ?: "Tidak dapat membuat gambar."
                    )
                }
        }
    }

    fun sendImageToChats(imagePath: String, chatIds: Set<String>) {
        if (chatIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val prepared = mediaHelper.prepareCompressedImage(Uri.fromFile(File(imagePath)))
                chatIds.forEach { chatId -> chatRepository.sendMediaMessage(chatId, "image", prepared) }
            }.onSuccess {
                _uiState.value = _uiState.value.copy(notice = "Gambar dikirim")
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(notice = error.message ?: "Gagal mengirim gambar.")
            }
        }
    }

    fun newConversation() { _uiState.value = LnAiUiState() }
    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }
    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null) }
}
