package com.lnconnect.app.ui.screens.chatroom

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.ws.SocketState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatRoomUiState(
    val chatId: String = "",
    val chat: ChatEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val currentUserId: String = "",
    val inputText: String = "",
    val replyTo: MessageEntity? = null,
    val highlightedMessageId: String? = null,
    val isLoadingOlder: Boolean = false,
    val hasMoreOlder: Boolean = true,
    val socketState: SocketState = SocketState.Disconnected,
    val isNetworkAvailable: Boolean = true,
    val errorBanner: String? = null
)

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val chatRepository: ChatRepository,
    private val tokenStore: CryptoTokenStore
) : ViewModel() {

    val chatId: String = savedStateHandle["chatId"] ?: ""

    private val inputTextFlow = MutableStateFlow("")
    private val replyToFlow = MutableStateFlow<MessageEntity?>(null)
    private val localFlagsFlow = MutableStateFlow(RoomLocalFlags())

    private var oldestCursor: Long? = null
    private var typingIdleJob: Job? = null
    private var draftSaveJob: Job? = null

    private data class RoomLocalFlags(
        val currentUserId: String = "",
        val highlightedMessageId: String? = null,
        val isLoadingOlder: Boolean = false,
        val hasMoreOlder: Boolean = true,
        val errorBanner: String? = null
    )

    init {
        viewModelScope.launch {
            val uid = tokenStore.getTokens()?.userId.orEmpty()
            localFlagsFlow.update { it.copy(currentUserId = uid) }

            val existingDraft = chatRepository.observeChat(chatId).first()?.draftText.orEmpty()
            if (existingDraft.isNotEmpty()) {
                inputTextFlow.value = existingDraft
            }

            chatRepository.setOpenChat(chatId)
            syncInitial()
        }
    }

    val uiState: StateFlow<ChatRoomUiState> = combine(
        chatRepository.observeChat(chatId),
        chatRepository.observeMessages(chatId),
        inputTextFlow,
        replyToFlow,
        localFlagsFlow,
        chatRepository.socketState,
        chatRepository.isNetworkAvailable
    ) { values ->
        val chat = values[0] as? ChatEntity
        @Suppress("UNCHECKED_CAST")
        val messages = values[1] as List<MessageEntity>
        val input = values[2] as String
        val reply = values[3] as? MessageEntity
        val flags = values[4] as RoomLocalFlags
        val socket = values[5] as SocketState
        val net = values[6] as Boolean

        ChatRoomUiState(
            chatId = chatId,
            chat = chat,
            messages = messages,
            currentUserId = flags.currentUserId,
            inputText = input,
            replyTo = reply,
            highlightedMessageId = flags.highlightedMessageId,
            isLoadingOlder = flags.isLoadingOlder,
            hasMoreOlder = flags.hasMoreOlder,
            socketState = socket,
            isNetworkAvailable = net,
            errorBanner = flags.errorBanner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatRoomUiState(chatId = chatId)
    )

    private fun syncInitial() {
        viewModelScope.launch {
            when (val res = chatRepository.syncLatestMessages(chatId)) {
                is ApiResult.Success -> {
                    oldestCursor = res.data
                    localFlagsFlow.update { it.copy(hasMoreOlder = res.data != null, errorBanner = null) }
                    chatRepository.markChatRead(chatId)
                }
                is ApiResult.Error -> {
                    localFlagsFlow.update { it.copy(errorBanner = res.message) }
                }
            }
        }
    }

    fun loadOlderMessages() {
        val cursor = oldestCursor ?: return
        if (localFlagsFlow.value.isLoadingOlder || !localFlagsFlow.value.hasMoreOlder) return

        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isLoadingOlder = true) }
            when (val res = chatRepository.syncLatestMessages(chatId, cursor)) {
                is ApiResult.Success -> {
                    oldestCursor = res.data
                    localFlagsFlow.update {
                        it.copy(
                            isLoadingOlder = false,
                            hasMoreOlder = res.data != null
                        )
                    }
                }
                is ApiResult.Error -> {
                    localFlagsFlow.update { it.copy(isLoadingOlder = false) }
                }
            }
        }
    }

    fun onInputChange(newText: String) {
        inputTextFlow.value = newText

        if (newText.isNotBlank()) {
            chatRepository.sendTyping(chatId, "typing")
            typingIdleJob?.cancel()
            typingIdleJob = viewModelScope.launch {
                delay(2_500)
                chatRepository.sendTyping(chatId, "idle")
            }
        } else {
            typingIdleJob?.cancel()
            chatRepository.sendTyping(chatId, "idle")
        }

        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(300)
            chatRepository.saveDraft(chatId, newText)
        }
    }

    fun appendEmoji(emoji: String) {
        onInputChange(inputTextFlow.value + emoji)
    }

    fun setReplyTo(message: MessageEntity?) {
        replyToFlow.value = message
    }

    fun sendMessage() {
        val text = inputTextFlow.value.trim()
        if (text.isEmpty()) return

        val reply = replyToFlow.value
        inputTextFlow.value = ""
        replyToFlow.value = null
        typingIdleJob?.cancel()
        draftSaveJob?.cancel()

        viewModelScope.launch {
            chatRepository.sendTextMessage(chatId = chatId, text = text, replyTo = reply)
        }
    }

    fun retryMessage(messageId: String) {
        viewModelScope.launch {
            chatRepository.retryMessage(messageId)
        }
    }

    fun highlightMessageTemporarily(messageId: String) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(highlightedMessageId = messageId) }
            delay(1_400)
            localFlagsFlow.update { it.copy(highlightedMessageId = null) }
        }
    }

    fun onResumeRoom() {
        viewModelScope.launch {
            chatRepository.setOpenChat(chatId)
            syncInitial()
        }
    }

    fun onPauseRoom() {
        chatRepository.closeChatRoom(chatId, inputTextFlow.value)
    }

    override fun onCleared() {
        super.onCleared()
        typingIdleJob?.cancel()
        draftSaveJob?.cancel()
    }
}
