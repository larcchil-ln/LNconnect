package com.lnconnect.app.ui.screens.chatroom

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.data.api.GroupDetailDto
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.api.ReactionSummaryDto
import com.lnconnect.app.data.api.ScheduledMessageDto
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.PreparedMedia
import com.lnconnect.app.data.media.StickerItem
import com.lnconnect.app.data.media.StickerShape
import com.lnconnect.app.data.media.StickerStore
import com.lnconnect.app.data.media.VoiceAudioPlayer
import com.lnconnect.app.data.media.VoicePlaybackState
import com.lnconnect.app.data.media.VoiceRecordState
import com.lnconnect.app.data.media.VoiceRecorder
import com.lnconnect.app.data.repo.AiRepository
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.repo.GroupStatusRepository
import com.lnconnect.app.data.ws.SocketState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class PendingMediaDraft(
    val type: String,
    val prepared: PreparedMedia,
    val caption: String = "",
    val viewOnce: Boolean = false
)

data class ChatRoomUiState(
    val chatId: String = "",
    val chat: ChatEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val allChats: List<ChatEntity> = emptyList(),
    val currentUserId: String = "",
    val inputText: String = "",
    val replyTo: MessageEntity? = null,
    val editingMessage: MessageEntity? = null,
    val selectedActionMessage: MessageEntity? = null,
    val forwardingMessage: MessageEntity? = null,
    val highlightedMessageId: String? = null,
    val isLoadingOlder: Boolean = false,
    val hasMoreOlder: Boolean = true,
    val socketState: SocketState = SocketState.Disconnected,
    val isNetworkAvailable: Boolean = true,
    val errorBanner: String? = null,
    val voiceRecordState: VoiceRecordState = VoiceRecordState(),
    val voicePlaybackState: VoicePlaybackState = VoicePlaybackState(),
    val pendingAttachment: PendingMediaDraft? = null,
    val isPreparingMedia: Boolean = false,
    val showInChatSearch: Boolean = false,
    val inChatSearchQuery: String = "",
    val inChatSearchHitIds: List<String> = emptyList(),
    val activeSearchHitIndex: Int = 0,
    val showDisappearingSheet: Boolean = false,
    val showScheduleSheet: Boolean = false,
    val scheduledMessages: List<ScheduledMessageDto> = emptyList(),
    val showGroupInfoSheet: Boolean = false,
    val groupDetail: GroupDetailDto? = null,
    val groupMemberSearchQuery: String = "",
    val groupMemberSearchResults: List<PeerUserDto> = emptyList(),
    val isGroupBusy: Boolean = false,
    val snackbarMessage: String? = null
)

/** Status panel "Tanya LN AI" untuk satu pesan di chat. */
data class AskAiState(
    val message: MessageEntity,
    val mode: String = "answer",
    val isLoading: Boolean = true,
    val answer: String? = null,
    val error: String? = null,
    val customQuestion: String? = null,
    val sent: Boolean = false
)

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val groupStatusRepository: GroupStatusRepository,
    private val tokenStore: CryptoTokenStore,
    private val mediaHelper: MediaHelper,
    private val stickerStore: StickerStore,
    private val voiceRecorder: VoiceRecorder,
    private val voiceAudioPlayer: VoiceAudioPlayer,
    private val callManager: CallManager,
    private val aiRepository: AiRepository
) : ViewModel() {

    private val _askAi = MutableStateFlow<AskAiState?>(null)
    val askAi: StateFlow<AskAiState?> = _askAi.asStateFlow()
    private var askAiJob: Job? = null

    /** Buka panel LN AI untuk [message] dan langsung minta jawaban. */
    fun openAskAi(message: MessageEntity) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
        _askAi.value = AskAiState(message = message)
        runAskAi(message, "answer", null)
    }

    fun askAiWithMode(mode: String) {
        val state = _askAi.value ?: return
        runAskAi(state.message, mode, null)
    }

    fun askAiCustom(question: String) {
        val state = _askAi.value ?: return
        val q = question.trim()
        if (q.isEmpty()) return
        runAskAi(state.message, "answer", q)
    }

    fun retryAskAi() {
        val state = _askAi.value ?: return
        runAskAi(state.message, state.mode, state.customQuestion)
    }

    fun dismissAskAi() {
        askAiJob?.cancel()
        _askAi.value = null
    }

    private fun runAskAi(message: MessageEntity, mode: String, custom: String?) {
        askAiJob?.cancel()
        _askAi.value = AskAiState(message = message, mode = mode, customQuestion = custom)
        // Beberapa pesan terakhir sebelum pesan ini sebagai konteks agar jawaban nyambung.
        val context = uiState.value.messages
            .filter { it.createdAt < message.createdAt && it.type == "text" && it.deletedAt == null && it.body.isNotBlank() }
            .sortedBy { it.createdAt }
            .takeLast(5)
            .map { "${it.senderName}: ${it.body.take(400)}" }
        askAiJob = viewModelScope.launch {
            aiRepository.ask(message.body.take(3000), mode, custom, context)
                .onSuccess { res ->
                    _askAi.update { cur -> cur?.copy(isLoading = false, answer = res.answer, error = null) }
                }
                .onFailure { err ->
                    _askAi.update { cur -> cur?.copy(isLoading = false, answer = null, error = err.message ?: "Tidak dapat menghubungi LN AI.") }
                }
        }
    }

    /** Kirim jawaban AI sebagai pesan biasa ke chat ini, membalas pesan yang ditanyakan. */
    fun sendAskAiAnswer(text: String) {
        val state = _askAi.value ?: return
        val body = text.trim()
        if (body.isEmpty()) return
        viewModelScope.launch {
            chatRepository.sendTextMessage(chatId = chatId, text = body, replyTo = state.message)
            _askAi.update { it?.copy(sent = true) }
        }
    }

    val chatId: String = savedStateHandle["chatId"] ?: ""

    val builtInStickers: StateFlow<List<StickerItem>> = stickerStore.builtInStickers
    val customStickers: StateFlow<List<StickerItem>> = stickerStore.customStickers

    private val inputTextFlow = MutableStateFlow("")
    private val replyToFlow = MutableStateFlow<MessageEntity?>(null)
    private val localFlagsFlow = MutableStateFlow(RoomLocalFlags())
    private val pendingAttachmentFlow = MutableStateFlow<PendingMediaDraft?>(null)
    private val groupSheetFlow = MutableStateFlow(GroupSheetState())

    private var oldestCursor: Long? = null
    private var typingIdleJob: Job? = null
    private var draftSaveJob: Job? = null
    private var groupSearchJob: Job? = null

    private data class RoomLocalFlags(
        val currentUserId: String = "",
        val highlightedMessageId: String? = null,
        val editingMessage: MessageEntity? = null,
        val selectedActionMessage: MessageEntity? = null,
        val forwardingMessage: MessageEntity? = null,
        val isLoadingOlder: Boolean = false,
        val hasMoreOlder: Boolean = true,
        val errorBanner: String? = null,
        val isPreparingMedia: Boolean = false,
        val showInChatSearch: Boolean = false,
        val inChatSearchQuery: String = "",
        val activeSearchHitIndex: Int = 0,
        val showDisappearingSheet: Boolean = false,
        val showScheduleSheet: Boolean = false,
        val scheduledMessages: List<ScheduledMessageDto> = emptyList(),
        val snackbarMessage: String? = null
    )

    private data class GroupSheetState(
        val showGroupInfoSheet: Boolean = false,
        val groupDetail: GroupDetailDto? = null,
        val memberSearchQuery: String = "",
        val memberSearchResults: List<PeerUserDto> = emptyList(),
        val isBusy: Boolean = false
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
            stickerStore.ensureInitialized()
            syncInitial()
            loadScheduledMessages()
        }
        viewModelScope.launch {
            callManager.callBannerError.collect { err ->
                if (!err.isNullOrBlank()) {
                    localFlagsFlow.update { it.copy(snackbarMessage = err) }
                    callManager.consumeBannerError()
                }
            }
        }
    }

    val uiState: StateFlow<ChatRoomUiState> = combine(
        chatRepository.observeChat(chatId),
        chatRepository.observeMessages(chatId),
        chatRepository.activeChatsFlow,
        inputTextFlow,
        replyToFlow,
        localFlagsFlow,
        chatRepository.socketState,
        chatRepository.isNetworkAvailable,
        voiceRecorder.state,
        voiceAudioPlayer.state,
        pendingAttachmentFlow,
        groupSheetFlow
    ) { values ->
        val chat = values[0] as? ChatEntity
        @Suppress("UNCHECKED_CAST")
        val rawMessages = values[1] as List<MessageEntity>
        @Suppress("UNCHECKED_CAST")
        val allChats = values[2] as List<ChatEntity>
        val input = values[3] as String
        val reply = values[4] as? MessageEntity
        val flags = values[5] as RoomLocalFlags
        val socket = values[6] as SocketState
        val net = values[7] as Boolean
        val recState = values[8] as VoiceRecordState
        val playState = values[9] as VoicePlaybackState
        val draft = values[10] as? PendingMediaDraft
        val groupState = values[11] as GroupSheetState

        val nowMs = System.currentTimeMillis()
        val messages = rawMessages.filter { it.expiresAt == null || it.expiresAt > nowMs }

        val searchQuery = flags.inChatSearchQuery.trim()
        val searchHits = if (flags.showInChatSearch && searchQuery.length >= 2) {
            messages.filter { it.body.contains(searchQuery, ignoreCase = true) }.map { it.id }
        } else emptyList()

        ChatRoomUiState(
            chatId = chatId,
            chat = chat,
            messages = messages,
            allChats = allChats,
            currentUserId = flags.currentUserId,
            inputText = input,
            replyTo = reply,
            editingMessage = flags.editingMessage,
            selectedActionMessage = flags.selectedActionMessage,
            forwardingMessage = flags.forwardingMessage,
            highlightedMessageId = flags.highlightedMessageId,
            isLoadingOlder = flags.isLoadingOlder,
            hasMoreOlder = flags.hasMoreOlder,
            socketState = socket,
            isNetworkAvailable = net,
            errorBanner = flags.errorBanner,
            voiceRecordState = recState,
            voicePlaybackState = playState,
            pendingAttachment = draft,
            isPreparingMedia = flags.isPreparingMedia,
            showInChatSearch = flags.showInChatSearch,
            inChatSearchQuery = flags.inChatSearchQuery,
            inChatSearchHitIds = searchHits,
            activeSearchHitIndex = flags.activeSearchHitIndex.coerceIn(0, (searchHits.size - 1).coerceAtLeast(0)),
            showDisappearingSheet = flags.showDisappearingSheet,
            showScheduleSheet = flags.showScheduleSheet,
            scheduledMessages = flags.scheduledMessages,
            showGroupInfoSheet = groupState.showGroupInfoSheet,
            groupDetail = groupState.groupDetail,
            groupMemberSearchQuery = groupState.memberSearchQuery,
            groupMemberSearchResults = groupState.memberSearchResults,
            isGroupBusy = groupState.isBusy,
            snackbarMessage = flags.snackbarMessage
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

        if (newText.isNotBlank() && localFlagsFlow.value.editingMessage == null) {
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

        if (localFlagsFlow.value.editingMessage == null) {
            draftSaveJob?.cancel()
            draftSaveJob = viewModelScope.launch {
                delay(300)
                chatRepository.saveDraft(chatId, newText)
            }
        }
    }

    /** Hapus satu karakter utuh, termasuk emoji gabungan. */
    fun deleteLastCharacter() {
        val text = inputTextFlow.value
        if (text.isEmpty()) return
        val boundary = android.icu.text.BreakIterator.getCharacterInstance()
        boundary.setText(text)
        boundary.last()
        onInputChange(text.substring(0, boundary.previous().coerceAtLeast(0)))
    }

    fun appendEmoji(emoji: String) {
        onInputChange(inputTextFlow.value + emoji)
    }

    fun setReplyTo(message: MessageEntity?) {
        localFlagsFlow.update { it.copy(editingMessage = null) }
        replyToFlow.value = message
    }

    fun openMessageActions(message: MessageEntity) {
        localFlagsFlow.update { it.copy(selectedActionMessage = message) }
    }

    fun dismissMessageActions() {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
    }

    fun startEditMessage(message: MessageEntity) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null, editingMessage = message) }
        replyToFlow.value = null
        inputTextFlow.value = message.body
    }

    fun cancelEditMessage() {
        localFlagsFlow.update { it.copy(editingMessage = null) }
        inputTextFlow.value = ""
    }

    fun sendMessage() {
        val text = inputTextFlow.value.trim()
        if (text.isEmpty()) return

        val editing = localFlagsFlow.value.editingMessage
        if (editing != null) {
            inputTextFlow.value = ""
            localFlagsFlow.update { it.copy(editingMessage = null) }
            viewModelScope.launch {
                when (val res = chatRepository.editMessage(editing.id, text)) {
                    is ApiResult.Success -> localFlagsFlow.update { it.copy(snackbarMessage = "Pesan diperbarui") }
                    is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
            return
        }

        val reply = replyToFlow.value
        inputTextFlow.value = ""
        replyToFlow.value = null
        typingIdleJob?.cancel()
        draftSaveJob?.cancel()

        viewModelScope.launch {
            chatRepository.sendTextMessage(chatId = chatId, text = text, replyTo = reply)
        }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
        viewModelScope.launch {
            when (val res = chatRepository.reactToMessage(messageId, emoji)) {
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                is ApiResult.Success -> Unit
            }
        }
    }

    fun togglePinMessage(message: MessageEntity) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
        viewModelScope.launch {
            when (val res = chatRepository.togglePinMessage(chatId, message)) {
                is ApiResult.Success -> localFlagsFlow.update {
                    it.copy(snackbarMessage = if (!message.isPinned) "Pesan disematkan" else "Sematkan dilepas")
                }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    fun toggleStarMessage(message: MessageEntity) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
        viewModelScope.launch {
            when (val res = chatRepository.toggleStarMessage(message)) {
                is ApiResult.Success -> localFlagsFlow.update {
                    it.copy(snackbarMessage = if (res.data) "Ditambahkan ke Pesan Berbintang" else "Dihapus dari Pesan Berbintang")
                }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    fun deleteMessage(message: MessageEntity, forEveryone: Boolean) {
        localFlagsFlow.update { it.copy(selectedActionMessage = null) }
        viewModelScope.launch {
            when (val res = chatRepository.deleteMessage(message.id, forEveryone)) {
                is ApiResult.Success -> localFlagsFlow.update { it.copy(snackbarMessage = "Pesan dihapus") }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    private var forwardIds = emptyList<String>()

    fun openForwardSelection(messages: List<MessageEntity>) {
        val first = messages.firstOrNull() ?: return
        openForwardPicker(first)
        forwardIds = messages.map { it.id }
    }

    fun clearChat() {
        viewModelScope.launch {
            val message = when (val res = chatRepository.clearChat(chatId)) {
                is ApiResult.Success -> "Chat dibersihkan"
                is ApiResult.Error -> res.message
            }
            localFlagsFlow.update { it.copy(snackbarMessage = message) }
        }
    }

    fun openForwardPicker(message: MessageEntity) {
        forwardIds = emptyList()
        localFlagsFlow.update { it.copy(selectedActionMessage = null, forwardingMessage = message) }
    }

    fun dismissForwardPicker() {
        localFlagsFlow.update { it.copy(forwardingMessage = null) }
    }

    fun forwardMessageTo(targetChatIds: List<String>) {
        val msg = localFlagsFlow.value.forwardingMessage ?: return
        val ids = forwardIds.ifEmpty { listOf(msg.id) }
        localFlagsFlow.update { it.copy(forwardingMessage = null) }
        viewModelScope.launch {
            var error: String? = null
            for (id in ids) {
                val res = chatRepository.forwardMessage(id, targetChatIds)
                if (res is ApiResult.Error) error = res.message
            }
            localFlagsFlow.update {
                it.copy(snackbarMessage = error ?: "Pesan diteruskan ke ${targetChatIds.size} chat")
            }
        }
    }

    // In-chat search
    fun toggleInChatSearch(open: Boolean) {
        localFlagsFlow.update {
            it.copy(
                showInChatSearch = open,
                inChatSearchQuery = if (open) it.inChatSearchQuery else "",
                activeSearchHitIndex = 0
            )
        }
    }

    fun onInChatSearchQueryChange(query: String) {
        localFlagsFlow.update { it.copy(inChatSearchQuery = query, activeSearchHitIndex = 0) }
    }

    fun stepSearchHit(delta: Int): String? {
        val hits = uiState.value.inChatSearchHitIds
        if (hits.isEmpty()) return null
        val next = (localFlagsFlow.value.activeSearchHitIndex + delta + hits.size) % hits.size
        localFlagsFlow.update { it.copy(activeSearchHitIndex = next) }
        return hits[next]
    }

    // Disappearing messages
    fun setShowDisappearingSheet(open: Boolean) {
        localFlagsFlow.update { it.copy(showDisappearingSheet = open) }
    }

    fun updateDisappearingSec(sec: Int) {
        localFlagsFlow.update { it.copy(showDisappearingSheet = false) }
        viewModelScope.launch {
            when (val res = chatRepository.setDisappearingSec(chatId, sec)) {
                is ApiResult.Success -> localFlagsFlow.update {
                    it.copy(
                        snackbarMessage = if (sec == 0) "Pesan sementara dimatikan"
                        else "Pesan sementara diatur"
                    )
                }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    // Scheduled messages
    fun setShowScheduleSheet(open: Boolean) {
        localFlagsFlow.update { it.copy(showScheduleSheet = open) }
        if (open) loadScheduledMessages()
    }

    fun loadScheduledMessages() {
        viewModelScope.launch {
            when (val res = chatRepository.getScheduledMessages(chatId)) {
                is ApiResult.Success -> localFlagsFlow.update { it.copy(scheduledMessages = res.data) }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun scheduleCurrentOrCustomMessage(bodyText: String, sendAtMs: Long) {
        val trimmed = bodyText.trim()
        if (trimmed.isEmpty()) {
            localFlagsFlow.update { it.copy(snackbarMessage = "Tulis isi pesan yang akan dijadwalkan.") }
            return
        }
        viewModelScope.launch {
            when (val res = chatRepository.scheduleMessage(chatId, trimmed, sendAtMs)) {
                is ApiResult.Success -> {
                    inputTextFlow.value = ""
                    localFlagsFlow.update {
                        it.copy(
                            showScheduleSheet = false,
                            scheduledMessages = it.scheduledMessages + res.data,
                            snackbarMessage = "Pesan dijadwalkan"
                        )
                    }
                }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    fun cancelScheduledMessage(id: String) {
        viewModelScope.launch {
            when (val res = chatRepository.cancelScheduledMessage(id)) {
                is ApiResult.Success -> {
                    localFlagsFlow.update {
                        it.copy(
                            scheduledMessages = it.scheduledMessages.filterNot { item -> item.id == id },
                            snackbarMessage = "Jadwal pesan dibatalkan"
                        )
                    }
                }
                is ApiResult.Error -> localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
            }
        }
    }

    // Group info management
    fun openGroupInfo() {
        groupSheetFlow.update { it.copy(showGroupInfoSheet = true, isBusy = true) }
        refreshGroupDetail()
    }

    fun closeGroupInfo() {
        groupSheetFlow.update {
            it.copy(showGroupInfoSheet = false, memberSearchQuery = "", memberSearchResults = emptyList())
        }
    }

    private fun refreshGroupDetail() {
        viewModelScope.launch {
            when (val res = groupStatusRepository.getGroupDetail(chatId)) {
                is ApiResult.Success -> groupSheetFlow.update { it.copy(groupDetail = res.data, isBusy = false) }
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun updateGroupTitle(newTitle: String) {
        if (newTitle.trim().length < 2) return
        viewModelScope.launch {
            groupSheetFlow.update { it.copy(isBusy = true) }
            when (val res = groupStatusRepository.updateGroupTitle(chatId, newTitle)) {
                is ApiResult.Success -> {
                    refreshGroupDetail()
                    localFlagsFlow.update { it.copy(snackbarMessage = "Nama grup diperbarui") }
                }
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun setWallpaper(uri: Uri) {
        viewModelScope.launch {
            showInfoMessage("Mengunggah wallpaper...")
            val res = chatRepository.setChatWallpaperFromUri(chatId, uri)
            showInfoMessage(if (res is ApiResult.Error) res.message else "Wallpaper diperbarui")
        }
    }

    fun removeWallpaper() {
        viewModelScope.launch {
            val res = chatRepository.setChatWallpaperPreset(chatId, null)
            showInfoMessage(if (res is ApiResult.Error) res.message else "Wallpaper dihapus")
        }
    }

    fun updateGroupAvatar(uri: Uri) {
        viewModelScope.launch {
            groupSheetFlow.update { it.copy(isBusy = true) }
            when (val res = groupStatusRepository.updateGroupAvatar(chatId, uri)) {
                is ApiResult.Success -> {
                    refreshGroupDetail()
                    localFlagsFlow.update { it.copy(snackbarMessage = "Foto grup diperbarui") }
                }
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun onGroupMemberSearchQueryChange(query: String) {
        groupSheetFlow.update { it.copy(memberSearchQuery = query) }
        groupSearchJob?.cancel()
        if (query.trim().isEmpty()) {
            groupSheetFlow.update { it.copy(memberSearchResults = emptyList()) }
            return
        }
        groupSearchJob = viewModelScope.launch {
            delay(280)
            when (val res = chatRepository.searchUsers(query)) {
                is ApiResult.Success -> {
                    val existingIds = groupSheetFlow.value.groupDetail?.members?.map { it.id }?.toSet().orEmpty()
                    groupSheetFlow.update {
                        it.copy(memberSearchResults = res.data.filterNot { u -> existingIds.contains(u.id) })
                    }
                }
                is ApiResult.Error -> Unit
            }
        }
    }

    fun addGroupMember(userId: String) {
        viewModelScope.launch {
            groupSheetFlow.update { it.copy(isBusy = true) }
            when (val res = groupStatusRepository.addGroupMembers(chatId, listOf(userId))) {
                is ApiResult.Success -> {
                    groupSheetFlow.update { it.copy(memberSearchQuery = "", memberSearchResults = emptyList()) }
                    refreshGroupDetail()
                    localFlagsFlow.update { it.copy(snackbarMessage = "Anggota ditambahkan") }
                }
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun toggleMemberRole(memberId: String, currentRole: String) {
        val nextRole = if (currentRole == "admin") "member" else "admin"
        viewModelScope.launch {
            groupSheetFlow.update { it.copy(isBusy = true) }
            when (val res = groupStatusRepository.updateMemberRole(chatId, memberId, nextRole)) {
                is ApiResult.Success -> refreshGroupDetail()
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun removeOrLeaveGroup(memberId: String, isSelf: Boolean, onLeftGroup: () -> Unit) {
        viewModelScope.launch {
            groupSheetFlow.update { it.copy(isBusy = true) }
            when (val res = groupStatusRepository.removeOrLeaveGroup(chatId, memberId, isSelf)) {
                is ApiResult.Success -> {
                    if (isSelf) {
                        closeGroupInfo()
                        onLeftGroup()
                    } else {
                        refreshGroupDetail()
                        localFlagsFlow.update { it.copy(snackbarMessage = "Anggota dikeluarkan") }
                    }
                }
                is ApiResult.Error -> {
                    groupSheetFlow.update { it.copy(isBusy = false) }
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    // Media & voice
    fun onVisualMediaPicked(uri: Uri) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching {
                val mime = context.contentResolver.getType(uri).orEmpty()
                if (mime.startsWith("video/")) {
                    val prepared = mediaHelper.prepareVideo(uri)
                    PendingMediaDraft(type = "video", prepared = prepared)
                } else {
                    val prepared = mediaHelper.prepareCompressedImage(uri)
                    PendingMediaDraft(type = "image", prepared = prepared)
                }
            }.onSuccess { draft ->
                pendingAttachmentFlow.value = draft
                localFlagsFlow.update { it.copy(isPreparingMedia = false) }
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(
                        isPreparingMedia = false,
                        snackbarMessage = err.message ?: "Gagal menyiapkan media."
                    )
                }
            }
        }
    }

    fun onDocumentPicked(uri: Uri) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching {
                val prepared = mediaHelper.prepareDocument(uri)
                PendingMediaDraft(type = "file", prepared = prepared)
            }.onSuccess { draft ->
                pendingAttachmentFlow.value = draft
                localFlagsFlow.update { it.copy(isPreparingMedia = false) }
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(
                        isPreparingMedia = false,
                        snackbarMessage = err.message ?: "Gagal menyiapkan dokumen."
                    )
                }
            }
        }
    }

    /** Dikirim sebagai audio supaya bisa langsung diputar di chat. */
    fun onAudioPicked(uri: Uri) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching {
                val prepared = mediaHelper.prepareDocument(uri)
                val durationMs = withContext(Dispatchers.IO) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(prepared.file.absolutePath)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } catch (_: Exception) {
                        0L
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
                PendingMediaDraft(
                    type = "audio",
                    prepared = prepared.copy(meta = prepared.meta.copy(durationMs = durationMs))
                )
            }.onSuccess { draft ->
                pendingAttachmentFlow.value = draft
                localFlagsFlow.update { it.copy(isPreparingMedia = false) }
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(isPreparingMedia = false, snackbarMessage = err.message ?: "Gagal menyiapkan audio.")
                }
            }
        }
    }

    fun onCameraCaptured(path: String, isVideo: Boolean, isVideoNote: Boolean = false) {
        val file = File(path)
        if (!file.exists()) return
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching {
                if (isVideo) {
                    var width = 0
                    var height = 0
                    var durationMs = 0L
                    val retriever = MediaMetadataRetriever()
                    runCatching {
                        retriever.setDataSource(file.absolutePath)
                        width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                            ?.toIntOrNull() ?: 0
                        height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                            ?.toIntOrNull() ?: 0
                        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                            ?.toLongOrNull() ?: 0L
                    }
                    runCatching { retriever.release() }
                    PendingMediaDraft(
                        type = "video",
                        prepared = PreparedMedia(
                            file = file,
                            mime = "video/mp4",
                            meta = MediaMeta(
                                width = width,
                                height = height,
                                durationMs = durationMs,
                                size = file.length(),
                                mime = "video/mp4",
                                fileName = file.name,
                                isVideoNote = isVideoNote
                            )
                        )
                    )
                } else {
                    val prepared = mediaHelper.prepareCompressedImage(Uri.fromFile(file))
                    file.delete()
                    PendingMediaDraft(type = "image", prepared = prepared)
                }
            }.onSuccess { draft ->
                pendingAttachmentFlow.value = draft
                localFlagsFlow.update { it.copy(isPreparingMedia = false) }
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(
                        isPreparingMedia = false,
                        snackbarMessage = err.message ?: "Gagal memproses hasil kamera."
                    )
                }
            }
        }
    }

    fun saveReceivedSticker(source: Any, favorite: Boolean, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { stickerStore.saveFromMessage(source, favorite) }
            onDone(if (result.isFailure) "Gagal menyimpan stiker" else if (favorite) "Ditambahkan ke favorit" else "Ditambahkan ke koleksi")
        }
    }

    fun sendSticker(sticker: StickerItem) {
        val reply = replyToFlow.value
        replyToFlow.value = null
        viewModelScope.launch {
            runCatching {
                val prepared = stickerStore.prepareStickerForSend(sticker)
                chatRepository.sendMediaMessage(
                    chatId = chatId,
                    type = "image",
                    prepared = prepared,
                    caption = "",
                    viewOnce = false,
                    replyTo = reply
                )
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(snackbarMessage = err.message ?: "Gagal mengirim stiker.")
                }
            }
        }
    }

    fun importStickerImage(uri: Uri) {
        viewModelScope.launch {
            runCatching { stickerStore.importStickerImage(uri) }
                .onSuccess {
                    localFlagsFlow.update { it.copy(snackbarMessage = "Stiker ditambahkan ke Koleksi Saya") }
                }
                .onFailure { err ->
                    localFlagsFlow.update { it.copy(snackbarMessage = err.message ?: "Gagal mengimpor stiker.") }
                }
        }
    }

    fun importStickerFiles(uris: List<Uri>) = runStickerImport { stickerStore.importStickers(uris) }

    fun importStickerFolder(tree: Uri) = runStickerImport { stickerStore.importStickersFromFolder(tree) }

    private fun runStickerImport(block: suspend () -> Int) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            val message = runCatching { block() }.fold(
                { if (it > 0) "$it stiker diimpor" else "Tidak ada stiker yang bisa diimpor" },
                { it.message ?: "Gagal mengimpor stiker." }
            )
            localFlagsFlow.update { it.copy(isPreparingMedia = false, snackbarMessage = message) }
        }
    }

    fun importStickerZip(uri: Uri) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching { stickerStore.importStickersFromZip(uri) }
                .onSuccess { count ->
                    localFlagsFlow.update {
                        it.copy(
                            isPreparingMedia = false,
                            snackbarMessage = if (count > 0) "$count stiker diimpor dari ZIP"
                            else "Tidak ada file gambar stiker di dalam ZIP"
                        )
                    }
                }
                .onFailure { err ->
                    localFlagsFlow.update {
                        it.copy(
                            isPreparingMedia = false,
                            snackbarMessage = err.message ?: "Gagal mengimpor paket ZIP."
                        )
                    }
                }
        }
    }

    fun createCustomSticker(
        sourceUri: Uri,
        caption: String,
        shape: StickerShape,
        accentColorArgb: Int,
        sendImmediately: Boolean
    ) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(isPreparingMedia = true) }
            runCatching {
                stickerStore.createCustomSticker(sourceUri, caption, shape, accentColorArgb)
            }.onSuccess { sticker ->
                localFlagsFlow.update {
                    it.copy(
                        isPreparingMedia = false,
                        snackbarMessage = "Stiker baru tersimpan di Koleksi Saya"
                    )
                }
                if (sendImmediately) {
                    sendSticker(sticker)
                }
            }.onFailure { err ->
                localFlagsFlow.update {
                    it.copy(
                        isPreparingMedia = false,
                        snackbarMessage = err.message ?: "Gagal membuat stiker."
                    )
                }
            }
        }
    }

    fun deleteCustomSticker(sticker: StickerItem) {
        viewModelScope.launch {
            stickerStore.deleteCustomSticker(sticker)
            localFlagsFlow.update { it.copy(snackbarMessage = "Stiker dihapus dari koleksi") }
        }
    }

    fun updateAttachmentCaption(caption: String) {
        pendingAttachmentFlow.update { it?.copy(caption = caption.take(1000)) }
    }

    fun toggleAttachmentViewOnce() {
        pendingAttachmentFlow.update {
            if (it != null && (it.type == "image" || it.type == "video")) {
                it.copy(viewOnce = !it.viewOnce)
            } else it
        }
    }

    fun cancelAttachment() {
        pendingAttachmentFlow.value?.prepared?.file?.delete()
        pendingAttachmentFlow.value = null
    }

    fun sendPendingAttachment() {
        val draft = pendingAttachmentFlow.value ?: return
        val reply = replyToFlow.value
        pendingAttachmentFlow.value = null
        replyToFlow.value = null

        viewModelScope.launch {
            chatRepository.sendMediaMessage(
                chatId = chatId,
                type = draft.type,
                prepared = draft.prepared,
                caption = draft.caption,
                viewOnce = draft.viewOnce,
                replyTo = reply
            )
        }
    }

    fun startVoiceRecording(locked: Boolean = false) {
        if (voiceRecorder.start(locked)) {
            chatRepository.sendTyping(chatId, "recording")
        } else {
            localFlagsFlow.update { it.copy(snackbarMessage = "Tidak dapat memulai perekam suara.") }
        }
    }

    fun togglePauseVoiceRecording() {
        voiceRecorder.togglePause()
    }

    fun cancelVoiceRecording() {
        voiceRecorder.cancel()
        chatRepository.sendTyping(chatId, "idle")
    }

    fun sendVoiceRecording() {
        val note = voiceRecorder.stopAndFinalize()
        chatRepository.sendTyping(chatId, "idle")
        if (note == null) {
            localFlagsFlow.update { it.copy(snackbarMessage = "Rekaman suara terlalu singkat.") }
            return
        }
        val reply = replyToFlow.value
        replyToFlow.value = null

        viewModelScope.launch {
            val prepared = PreparedMedia(
                file = note.file,
                mime = "audio/mp4",
                meta = MediaMeta(
                    durationMs = note.durationMs,
                    size = note.file.length(),
                    mime = "audio/mp4",
                    fileName = note.file.name,
                    waveform = note.waveform
                )
            )
            chatRepository.sendMediaMessage(
                chatId = chatId,
                type = "audio",
                prepared = prepared,
                caption = "",
                viewOnce = false,
                replyTo = reply
            )
        }
    }

    fun togglePlayVoiceNote(message: MessageEntity) {
        val meta = parseMediaMeta(message.mediaMetaJson)
        voiceAudioPlayer.togglePlay(
            messageId = message.id,
            localPath = message.localMediaPath,
            mediaKey = message.mediaKey,
            fallbackDurationMs = meta?.durationMs ?: 0L
        )
    }

    fun seekVoiceNote(messageId: String, fraction: Float) {
        voiceAudioPlayer.seekToFraction(messageId, fraction)
    }

    fun cycleVoiceSpeed() {
        voiceAudioPlayer.cycleSpeed()
    }

    fun shareMessages(messages: List<MessageEntity>) {
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(snackbarMessage = "Menyiapkan berkas...") }
            val ready = messages.mapNotNull { m ->
                val meta = parseMediaMeta(m.mediaMetaJson)
                val local = m.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
                val fallbackExt = when (m.type) {
                    "image" -> "jpg"; "video" -> "mp4"; "audio" -> "m4a"; else -> "bin"
                }
                val name = meta?.fileName?.takeIf { it.isNotBlank() }
                    ?: local?.name
                    ?: "LNConnect_${m.createdAt}.$fallbackExt"
                val file = local ?: m.mediaKey?.let { mediaHelper.downloadMediaToCache(it, name) }
                file?.let { it to MediaHelper.resolveMimeType(name, meta?.mime) }
            }
            val ok = ready.size == messages.size &&
                mediaHelper.shareFiles(ready.map { it.first }, ready.map { it.second })
            if (!ok) localFlagsFlow.update { it.copy(snackbarMessage = "Gagal membagikan berkas.") }
        }
    }

    fun openDocumentMessage(message: MessageEntity) {
        val meta = parseMediaMeta(message.mediaMetaJson)
        val fileName = meta?.fileName?.ifBlank { "berkas" } ?: "berkas"
        val mime = MediaHelper.resolveMimeType(fileName, meta?.mime)
        val local = message.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
        if (local != null) {
            val opened = mediaHelper.openLocalFile(local, mime, fileName)
            if (!opened) {
                localFlagsFlow.update { it.copy(snackbarMessage = "Tidak ada aplikasi untuk membuka $fileName") }
            }
            return
        }
        val key = message.mediaKey ?: return
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(snackbarMessage = "Menyiapkan $fileName...") }
            val downloaded = mediaHelper.downloadMediaToCache(key, fileName)
            if (downloaded != null) {
                val opened = mediaHelper.openLocalFile(downloaded, mime, fileName)
                if (!opened) {
                    localFlagsFlow.update { it.copy(snackbarMessage = "Tidak ada aplikasi untuk membuka $fileName") }
                }
            } else {
                localFlagsFlow.update { it.copy(snackbarMessage = "Gagal mengunduh berkas.") }
            }
        }
    }

    fun downloadDocumentMessage(message: MessageEntity) {
        val meta = parseMediaMeta(message.mediaMetaJson)
        val fileName = meta?.fileName?.ifBlank { "berkas_${System.currentTimeMillis()}" }
            ?: "berkas_${System.currentTimeMillis()}"
        val mime = MediaHelper.resolveMimeType(fileName, meta?.mime)
        viewModelScope.launch {
            localFlagsFlow.update { it.copy(snackbarMessage = "Mengunduh $fileName...") }
            val source = message.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
                ?: message.mediaKey?.let { mediaHelper.downloadMediaToCache(it, fileName) }
            if (source == null) {
                localFlagsFlow.update { it.copy(snackbarMessage = "Berkas tidak tersedia.") }
                return@launch
            }
            val saved = mediaHelper.saveFileToDownloads(source, fileName, mime)
            localFlagsFlow.update {
                it.copy(
                    snackbarMessage = if (saved) "$fileName tersimpan di Unduhan" else "Gagal menyimpan berkas."
                )
            }
        }
    }

    fun parseMediaMeta(raw: String?): MediaMeta? = chatRepository.parseMediaMeta(raw)

    fun parseReactions(raw: String?): List<ReactionSummaryDto> = chatRepository.parseReactions(raw)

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

    suspend fun searchPeers(query: String): List<PeerUserDto> =
        when (val res = chatRepository.searchUsers(query)) {
            is ApiResult.Success -> res.data
            is ApiResult.Error -> emptyList()
        }

    fun createGroupWith(title: String, memberIds: List<String>, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            when (val res = groupStatusRepository.createGroup(title, memberIds)) {
                is ApiResult.Success -> onCreated(res.data.id)
                is ApiResult.Error -> showInfoMessage(res.message)
            }
        }
    }

    fun startPeerCall(isVideo: Boolean) {
        val chat = uiState.value.chat ?: return
        val peerId = chat.peerUserId ?: return
        callManager.startOutgoingCall(
            peerId = peerId,
            peerName = chat.peerDisplayName ?: chat.title,
            peerUsername = chat.peerUsername.orEmpty(),
            peerAvatarKey = chat.peerAvatarKey,
            chatId = chat.id,
            isVideo = isVideo
        )
    }

    fun blockPeerUser(onBlocked: () -> Unit) {
        val peerId = uiState.value.chat?.peerUserId ?: return
        viewModelScope.launch {
            when (val res = authRepository.blockUser(peerId)) {
                is ApiResult.Success -> {
                    localFlagsFlow.update { it.copy(snackbarMessage = "Pengguna diblokir") }
                    onBlocked()
                }
                is ApiResult.Error -> {
                    localFlagsFlow.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun showInfoMessage(message: String) {
        localFlagsFlow.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        localFlagsFlow.update { it.copy(snackbarMessage = null) }
    }

    fun onResumeRoom() {
        viewModelScope.launch {
            chatRepository.purgeExpiredLocalMessages()
            chatRepository.setOpenChat(chatId)
            syncInitial()
            loadScheduledMessages()
        }
    }

    fun onPauseRoom() {
        voiceRecorder.cancel()
        chatRepository.closeChatRoom(chatId, inputTextFlow.value)
    }

    override fun onCleared() {
        super.onCleared()
        typingIdleJob?.cancel()
        draftSaveJob?.cancel()
        groupSearchJob?.cancel()
        voiceAudioPlayer.stopAll()
    }
}
