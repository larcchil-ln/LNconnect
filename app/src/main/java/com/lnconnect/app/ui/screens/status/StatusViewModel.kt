package com.lnconnect.app.ui.screens.status

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.api.StatusGroupDto
import com.lnconnect.app.data.api.StatusItemDto
import com.lnconnect.app.data.api.StatusViewerDto
import com.lnconnect.app.data.db.UserEntity
import com.lnconnect.app.data.media.StickerItem
import com.lnconnect.app.data.media.StickerStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.repo.GroupStatusRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PendingStatusMedia(
    val uri: Uri,
    val isVideo: Boolean
)

data class StatusUiState(
    val currentUser: UserEntity? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isPosting: Boolean = false,
    val myGroup: StatusGroupDto? = null,
    val recentGroups: List<StatusGroupDto> = emptyList(),
    val viewedGroups: List<StatusGroupDto> = emptyList(),
    val allGroups: List<StatusGroupDto> = emptyList(),
    val showTextComposer: Boolean = false,
    val pendingMedia: PendingStatusMedia? = null,
    val viewersForStatusId: String? = null,
    val viewers: List<StatusViewerDto> = emptyList(),
    val isLoadingViewers: Boolean = false,
    val snackbarMessage: String? = null
)

private data class StatusInternalState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isPosting: Boolean = false,
    val groups: List<StatusGroupDto> = emptyList(),
    val showTextComposer: Boolean = false,
    val pendingMedia: PendingStatusMedia? = null,
    val viewersForStatusId: String? = null,
    val viewers: List<StatusViewerDto> = emptyList(),
    val isLoadingViewers: Boolean = false,
    val snackbarMessage: String? = null
)

@HiltViewModel
class StatusViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val groupStatusRepository: GroupStatusRepository,
    private val chatRepository: ChatRepository,
    private val stickerStore: StickerStore,
    authRepository: AuthRepository
) : ViewModel() {

    private val internalState = MutableStateFlow(StatusInternalState())

    val uiState: StateFlow<StatusUiState> = combine(
        authRepository.currentUserFlow,
        internalState
    ) { user, state ->
        val mine = state.groups.firstOrNull { it.isMine }
        val others = state.groups.filterNot { it.isMine }
        val recent = others.filter { it.hasUnviewed }
        val viewed = others.filterNot { it.hasUnviewed }
        StatusUiState(
            currentUser = user,
            isLoading = state.isLoading,
            isRefreshing = state.isRefreshing,
            isPosting = state.isPosting,
            myGroup = mine,
            recentGroups = recent,
            viewedGroups = viewed,
            allGroups = state.groups,
            showTextComposer = state.showTextComposer,
            pendingMedia = state.pendingMedia,
            viewersForStatusId = state.viewersForStatusId,
            viewers = state.viewers,
            isLoadingViewers = state.isLoadingViewers,
            snackbarMessage = state.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatusUiState()
    )

    val stickers: StateFlow<List<StickerItem>> = combine(
        stickerStore.customStickers,
        stickerStore.builtInStickers
    ) { custom, builtIn -> custom + builtIn }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { runCatching { stickerStore.ensureInitialized() } }
        viewModelScope.launch {
            val cached = groupStatusRepository.cachedStatuses()
            if (cached.isNotEmpty()) {
                internalState.update { it.copy(isLoading = false, groups = cached) }
            }
            loadStatuses(isRefresh = false)
        }
    }

    fun loadStatuses(isRefresh: Boolean = true) {
        viewModelScope.launch {
            internalState.update {
                it.copy(
                    isLoading = !isRefresh && it.groups.isEmpty(),
                    isRefreshing = isRefresh
                )
            }
            when (val res = groupStatusRepository.getStatuses()) {
                is ApiResult.Success -> {
                    internalState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            groups = res.data
                        )
                    }
                }
                is ApiResult.Error -> {
                    internalState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            snackbarMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun openTextComposer(show: Boolean) {
        internalState.update { it.copy(showTextComposer = show) }
    }

    fun onVisualMediaPicked(uri: Uri, videoHint: Boolean? = null) {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val isVideo = videoHint ?: mime.startsWith("video/")
        internalState.update {
            it.copy(pendingMedia = PendingStatusMedia(uri = uri, isVideo = isVideo))
        }
    }

    fun dismissPendingMedia() {
        internalState.update { it.copy(pendingMedia = null) }
    }

    fun postTextStatus(text: String, bg: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            internalState.update { it.copy(isPosting = true) }
            when (val res = groupStatusRepository.postTextStatus(trimmed, bg)) {
                is ApiResult.Success -> {
                    internalState.update {
                        it.copy(
                            isPosting = false,
                            showTextComposer = false,
                            snackbarMessage = "Status teks diterbitkan"
                        )
                    }
                    loadStatuses(isRefresh = false)
                }
                is ApiResult.Error -> {
                    internalState.update {
                        it.copy(isPosting = false, snackbarMessage = res.message)
                    }
                }
            }
        }
    }

    fun postPendingMediaStatus(caption: String, editedUri: Uri? = null) {
        val pending = internalState.value.pendingMedia ?: return
        viewModelScope.launch {
            internalState.update { it.copy(isPosting = true) }
            when (val res = groupStatusRepository.postMediaStatus(editedUri ?: pending.uri, pending.isVideo, caption)) {
                is ApiResult.Success -> {
                    internalState.update {
                        it.copy(
                            isPosting = false,
                            pendingMedia = null,
                            snackbarMessage = "Status media diterbitkan"
                        )
                    }
                    loadStatuses(isRefresh = false)
                }
                is ApiResult.Error -> {
                    internalState.update {
                        it.copy(isPosting = false, snackbarMessage = res.message)
                    }
                }
            }
        }
    }

    fun markViewed(statusId: String) {
        viewModelScope.launch {
            groupStatusRepository.markStatusViewed(statusId)
            internalState.update { state ->
                val updated = state.groups.map { group ->
                    val updatedItems = group.items.map { item ->
                        if (item.id == statusId) item.copy(viewedByMe = true) else item
                    }
                    group.copy(
                        items = updatedItems,
                        hasUnviewed = updatedItems.any { !it.viewedByMe }
                    )
                }
                state.copy(groups = updated)
            }
        }
    }

    fun openViewers(statusId: String) {
        viewModelScope.launch {
            internalState.update {
                it.copy(viewersForStatusId = statusId, isLoadingViewers = true, viewers = emptyList())
            }
            when (val res = groupStatusRepository.getStatusViewers(statusId)) {
                is ApiResult.Success -> {
                    internalState.update {
                        it.copy(isLoadingViewers = false, viewers = res.data)
                    }
                }
                is ApiResult.Error -> {
                    internalState.update {
                        it.copy(isLoadingViewers = false, snackbarMessage = res.message)
                    }
                }
            }
        }
    }

    fun closeViewers() {
        internalState.update {
            it.copy(viewersForStatusId = null, viewers = emptyList(), isLoadingViewers = false)
        }
    }

    fun deleteStatus(statusId: String, onDeletedAll: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = groupStatusRepository.deleteStatus(statusId)) {
                is ApiResult.Success -> {
                    var remainingMine = 0
                    internalState.update { state ->
                        val updatedGroups = state.groups.mapNotNull { group ->
                            val filtered = group.items.filterNot { it.id == statusId }
                            if (group.isMine) remainingMine = filtered.size
                            if (filtered.isEmpty()) null else group.copy(items = filtered)
                        }
                        state.copy(
                            groups = updatedGroups,
                            snackbarMessage = "Status dihapus"
                        )
                    }
                    if (remainingMine == 0) {
                        onDeletedAll()
                    }
                }
                is ApiResult.Error -> {
                    internalState.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun replyToStatus(targetUserId: String, status: StatusItemDto, replyText: String) {
        val trimmed = replyText.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            when (val res = chatRepository.startDmChat(targetUserId)) {
                is ApiResult.Success -> {
                    val snippet = when (status.type) {
                        "image" -> status.text?.takeIf { it.isNotBlank() }?.let { "📷 $it" } ?: "📷 Status Foto"
                        "video" -> status.text?.takeIf { it.isNotBlank() }?.let { "🎥 $it" } ?: "🎥 Status Video"
                        else -> status.text.orEmpty().take(50)
                    }
                    val messageBody = "Membalas status \"$snippet\":\n$trimmed"
                    chatRepository.sendTextMessage(res.data.id, messageBody)
                    internalState.update {
                        it.copy(snackbarMessage = "Balasan status dikirim ke chat")
                    }
                }
                is ApiResult.Error -> {
                    internalState.update { it.copy(snackbarMessage = res.message) }
                }
            }
        }
    }

    fun consumeSnackbar() {
        internalState.update { it.copy(snackbarMessage = null) }
    }
}
