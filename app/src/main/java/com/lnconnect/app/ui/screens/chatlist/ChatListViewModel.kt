package com.lnconnect.app.ui.screens.chatlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.api.SearchMessageHitDto
import com.lnconnect.app.data.api.StarredMessageDto
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.LocalSearchHit
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.repo.GroupStatusRepository
import com.lnconnect.app.data.ws.SocketState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ChatFilter { ALL, UNREAD, ARCHIVED }

data class GlobalMessageHit(
    val id: String,
    val chatId: String,
    val title: String,
    val body: String,
    val createdAt: Long
)

data class ChatListUiState(
    val chats: List<ChatEntity> = emptyList(),
    val archivedCount: Int = 0,
    val filter: ChatFilter = ChatFilter.ALL,
    val searchQuery: String = "",
    val messageHits: List<GlobalMessageHit> = emptyList(),
    val selectedIds: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    val socketState: SocketState = SocketState.Disconnected,
    val outboxCount: Int = 0,
    val currentUserId: String = "",
    val snackbarMessage: String? = null,
    val showNewChatSheet: Boolean = false,
    val showCreateGroupSheet: Boolean = false,
    val newChatQuery: String = "",
    val newChatResults: List<PeerUserDto> = emptyList(),
    val newChatSearching: Boolean = false,
    val newChatError: String? = null,
    val showStarredSheet: Boolean = false,
    val starredMessages: List<StarredMessageDto> = emptyList(),
    val isLoadingStars: Boolean = false
)

@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val groupStatusRepository: GroupStatusRepository,
    private val tokenStore: CryptoTokenStore,
    private val callManager: CallManager
) : ViewModel() {

    fun startCall(chat: ChatEntity, isVideo: Boolean) {
        callManager.startOutgoingCall(
            peerId = chat.peerUserId ?: return,
            peerName = chat.peerDisplayName ?: chat.title,
            peerUsername = chat.peerUsername.orEmpty(),
            peerAvatarKey = chat.peerAvatarKey,
            chatId = chat.id,
            isVideo = isVideo
        )
    }

    private val filterFlow = MutableStateFlow(ChatFilter.ALL)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    private val messageHitsFlow = MutableStateFlow<List<GlobalMessageHit>>(emptyList())
    private val refreshFlow = MutableStateFlow(false)
    private val extraStateFlow = MutableStateFlow(NewChatSheetState())

    private var globalSearchJob: Job? = null
    private var userSearchJob: Job? = null

    private data class NewChatSheetState(
        val currentUserId: String = "",
        val snackbarMessage: String? = null,
        val showNewChatSheet: Boolean = false,
        val showCreateGroupSheet: Boolean = false,
        val newChatQuery: String = "",
        val newChatResults: List<PeerUserDto> = emptyList(),
        val newChatSearching: Boolean = false,
        val newChatError: String? = null,
        val showStarredSheet: Boolean = false,
        val starredMessages: List<StarredMessageDto> = emptyList(),
        val isLoadingStars: Boolean = false
    )

    init {
        viewModelScope.launch {
            val uid = tokenStore.getTokens()?.userId.orEmpty()
            extraStateFlow.update { it.copy(currentUserId = uid) }
        }
        viewModelScope.launch {
            callManager.callBannerError.collect { err ->
                if (!err.isNullOrBlank()) {
                    extraStateFlow.update { it.copy(snackbarMessage = err) }
                    callManager.consumeBannerError()
                }
            }
        }
    }

    val uiState: StateFlow<ChatListUiState> = combine(
        chatRepository.activeChatsFlow,
        chatRepository.archivedChatsFlow,
        chatRepository.archivedCountFlow,
        filterFlow,
        searchQueryFlow,
        selectedIdsFlow,
        messageHitsFlow,
        refreshFlow,
        chatRepository.socketState,
        chatRepository.outboxCountFlow,
        extraStateFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val active = values[0] as List<ChatEntity>
        @Suppress("UNCHECKED_CAST")
        val archived = values[1] as List<ChatEntity>
        val archivedCount = values[2] as Int
        val filter = values[3] as ChatFilter
        val query = values[4] as String
        @Suppress("UNCHECKED_CAST")
        val selected = values[5] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val hits = values[6] as List<GlobalMessageHit>
        val refreshing = values[7] as Boolean
        val sock = values[8] as SocketState
        val outboxCount = values[9] as Int
        val extra = values[10] as NewChatSheetState

        val baseList = when (filter) {
            ChatFilter.ALL -> active
            ChatFilter.UNREAD -> active.filter { it.unreadCount > 0 }
            ChatFilter.ARCHIVED -> archived
        }

        val filtered = if (query.isBlank()) {
            baseList
        } else {
            val q = query.trim().lowercase()
            (active + archived).filter {
                it.title.lowercase().contains(q) ||
                    (it.peerUsername?.lowercase()?.contains(q) == true) ||
                    (!ChatLockStore.isLocked(it.id) && it.lastMessageText?.lowercase()?.contains(q) == true)
            }
        }

        ChatListUiState(
            chats = filtered,
            archivedCount = archivedCount,
            filter = filter,
            searchQuery = query,
            messageHits = hits.filterNot { ChatLockStore.isLocked(it.chatId) },
            selectedIds = selected,
            isRefreshing = refreshing,
            socketState = sock,
            outboxCount = outboxCount,
            currentUserId = extra.currentUserId,
            snackbarMessage = extra.snackbarMessage,
            showNewChatSheet = extra.showNewChatSheet,
            showCreateGroupSheet = extra.showCreateGroupSheet,
            newChatQuery = extra.newChatQuery,
            newChatResults = extra.newChatResults,
            newChatSearching = extra.newChatSearching,
            newChatError = extra.newChatError,
            showStarredSheet = extra.showStarredSheet,
            starredMessages = extra.starredMessages.filterNot { ChatLockStore.isLocked(it.chatId) },
            isLoadingStars = extra.isLoadingStars
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatListUiState()
    )

    fun setFilter(filter: ChatFilter) {
        filterFlow.value = filter
    }

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
        globalSearchJob?.cancel()
        if (query.trim().length < 2) {
            messageHitsFlow.value = emptyList()
            return
        }
        globalSearchJob = viewModelScope.launch {
            delay(280)
            val local = chatRepository.searchLocal(query)
            val merged = LinkedHashMap<String, GlobalMessageHit>()
            local.forEach { hit: LocalSearchHit ->
                merged[hit.id] = GlobalMessageHit(
                    id = hit.id,
                    chatId = hit.chatId,
                    title = "${hit.chatTitle} • ${hit.senderName}",
                    body = hit.body,
                    createdAt = hit.createdAt
                )
            }
            messageHitsFlow.value = merged.values.toList()

            val remote = chatRepository.searchRemote(query)
            remote.forEach { hit: SearchMessageHitDto ->
                if (!merged.containsKey(hit.id)) {
                    merged[hit.id] = GlobalMessageHit(
                        id = hit.id,
                        chatId = hit.chatId,
                        title = hit.senderName,
                        body = hit.body,
                        createdAt = hit.createdAt
                    )
                }
            }
            messageHitsFlow.value = merged.values.sortedByDescending { it.createdAt }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            refreshFlow.value = true
            val res = chatRepository.refreshChats()
            if (res is ApiResult.Error) {
                showMessage(res.message)
            }
            refreshFlow.value = false
        }
    }

    fun toggleSelect(chatId: String) {
        selectedIdsFlow.update { current ->
            if (current.contains(chatId)) current - chatId else current + chatId
        }
    }

    fun clearSelection() {
        selectedIdsFlow.value = emptySet()
    }

    fun toggleArchive(chat: ChatEntity) {
        viewModelScope.launch {
            chatRepository.toggleArchive(chat.id, !chat.archived)
            showMessage(if (!chat.archived) "Chat diarsipkan" else "Chat dikeluarkan dari arsip")
        }
    }

    fun toggleMute(chat: ChatEntity) {
        viewModelScope.launch {
            chatRepository.toggleMute(chat.id, !chat.muted)
            showMessage(if (!chat.muted) "Notifikasi dibisukan" else "Notifikasi diaktifkan")
        }
    }

    fun batchPinSelected() {
        val ids = selectedIdsFlow.value
        val chats = uiState.value.chats.filter { ids.contains(it.id) }
        viewModelScope.launch {
            for (c in chats) {
                val res = chatRepository.togglePin(c.id, !c.pinned)
                if (res is ApiResult.Error) {
                    showMessage(res.message)
                    break
                }
            }
            clearSelection()
        }
    }

    fun batchArchiveSelected() {
        val ids = selectedIdsFlow.value
        val chats = uiState.value.chats.filter { ids.contains(it.id) }
        viewModelScope.launch {
            chats.forEach { chatRepository.toggleArchive(it.id, !it.archived) }
            clearSelection()
        }
    }

    fun batchMuteSelected() {
        val ids = selectedIdsFlow.value
        val chats = uiState.value.chats.filter { ids.contains(it.id) }
        viewModelScope.launch {
            chats.forEach { chatRepository.toggleMute(it.id, !it.muted) }
            clearSelection()
        }
    }

    fun batchDeleteSelected() {
        val ids = selectedIdsFlow.value.toList()
        viewModelScope.launch {
            ids.forEach { chatRepository.deleteChat(it) }
            clearSelection()
        }
    }

    fun openNewChatSheet(open: Boolean) {
        extraStateFlow.update {
            it.copy(
                showNewChatSheet = open,
                newChatQuery = if (open) it.newChatQuery else "",
                newChatResults = if (open) it.newChatResults else emptyList(),
                newChatError = null
            )
        }
    }

    fun openCreateGroupSheet(open: Boolean) {
        extraStateFlow.update {
            it.copy(
                showNewChatSheet = false,
                showCreateGroupSheet = open,
                newChatQuery = if (open) it.newChatQuery else "",
                newChatResults = if (open) it.newChatResults else emptyList(),
                newChatError = null
            )
        }
    }

    fun openStarredSheet(open: Boolean) {
        extraStateFlow.update { it.copy(showStarredSheet = open, isLoadingStars = open) }
        if (open) {
            viewModelScope.launch {
                when (val res = chatRepository.getStarredMessages()) {
                    is ApiResult.Success -> extraStateFlow.update {
                        it.copy(starredMessages = res.data, isLoadingStars = false)
                    }
                    is ApiResult.Error -> extraStateFlow.update {
                        it.copy(isLoadingStars = false, snackbarMessage = res.message)
                    }
                }
            }
        }
    }

    fun onNewChatQueryChange(q: String) {
        extraStateFlow.update { it.copy(newChatQuery = q, newChatError = null) }
        userSearchJob?.cancel()
        if (q.trim().isEmpty()) {
            extraStateFlow.update { it.copy(newChatResults = emptyList(), newChatSearching = false) }
            return
        }
        userSearchJob = viewModelScope.launch {
            extraStateFlow.update { it.copy(newChatSearching = true) }
            delay(320)
            when (val res = chatRepository.searchUsers(q)) {
                is ApiResult.Success -> extraStateFlow.update {
                    it.copy(newChatResults = res.data, newChatSearching = false, newChatError = null)
                }
                is ApiResult.Error -> extraStateFlow.update {
                    it.copy(newChatSearching = false, newChatError = res.message)
                }
            }
        }
    }

    fun startDm(peer: PeerUserDto, onOpenChat: (String) -> Unit) {
        viewModelScope.launch {
            when (val res = chatRepository.startDmChat(peer.id)) {
                is ApiResult.Success -> {
                    openNewChatSheet(false)
                    onOpenChat(res.data.id)
                }
                is ApiResult.Error -> {
                    extraStateFlow.update { it.copy(newChatError = res.message) }
                }
            }
        }
    }

    fun createGroup(title: String, memberIds: List<String>, onOpenChat: (String) -> Unit) {
        viewModelScope.launch {
            when (val res = groupStatusRepository.createGroup(title, memberIds)) {
                is ApiResult.Success -> {
                    openCreateGroupSheet(false)
                    onOpenChat(res.data.id)
                }
                is ApiResult.Error -> {
                    extraStateFlow.update { it.copy(newChatError = res.message) }
                }
            }
        }
    }

    fun consumeSnackbar() {
        extraStateFlow.update { it.copy(snackbarMessage = null) }
    }

    private fun showMessage(msg: String) {
        extraStateFlow.update { it.copy(snackbarMessage = msg) }
    }
}
