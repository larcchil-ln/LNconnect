package com.lnconnect.app.ui.screens.calls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.db.CallEntity
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.CallRepository
import com.lnconnect.app.data.repo.ChatRepository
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

enum class CallHistoryFilter {
    ALL,
    MISSED,
    VOICE,
    VIDEO
}

data class CallsUiState(
    val calls: List<CallEntity> = emptyList(),
    val filter: CallHistoryFilter = CallHistoryFilter.ALL,
    val isRefreshing: Boolean = false,
    val showNewCallSheet: Boolean = false,
    val contactQuery: String = "",
    val contactResults: List<PeerUserDto> = emptyList(),
    val isSearchingContacts: Boolean = false,
    val snackbarMessage: String? = null
)

private data class CallsLocalState(
    val filter: CallHistoryFilter = CallHistoryFilter.ALL,
    val isRefreshing: Boolean = false,
    val showNewCallSheet: Boolean = false,
    val contactQuery: String = "",
    val contactResults: List<PeerUserDto> = emptyList(),
    val isSearchingContacts: Boolean = false,
    val snackbarMessage: String? = null
)

@HiltViewModel
class CallsViewModel @Inject constructor(
    private val callRepository: CallRepository,
    private val chatRepository: ChatRepository,
    private val callManager: CallManager
) : ViewModel() {

    private val localState = MutableStateFlow(CallsLocalState())
    private var searchJob: Job? = null

    val uiState: StateFlow<CallsUiState> = combine(
        callRepository.observeCalls(),
        localState,
        callManager.callBannerError
    ) { rawCalls, local, bannerErr ->
        val allCalls = rawCalls.distinctBy { it.id }.sortedByDescending { it.startedAt }
        val filtered = when (local.filter) {
            CallHistoryFilter.ALL -> allCalls
            CallHistoryFilter.MISSED -> allCalls.filter {
                it.state == "missed" || it.state == "rejected" || it.endReason == "missed"
            }
            CallHistoryFilter.VOICE -> allCalls.filter { it.kind != "video" }
            CallHistoryFilter.VIDEO -> allCalls.filter { it.kind == "video" }
        }
        CallsUiState(
            calls = filtered,
            filter = local.filter,
            isRefreshing = local.isRefreshing,
            showNewCallSheet = local.showNewCallSheet,
            contactQuery = local.contactQuery,
            contactResults = local.contactResults,
            isSearchingContacts = local.isSearchingContacts,
            snackbarMessage = local.snackbarMessage ?: bannerErr
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CallsUiState()
    )

    init {
        // Muat diam-diam: riwayat tersimpan sudah tampil, tidak perlu spinner
        refresh(showSpinner = false)
    }

    fun refresh(showSpinner: Boolean = true) {
        viewModelScope.launch {
            localState.update { it.copy(isRefreshing = showSpinner) }
            when (val res = callRepository.refreshCalls()) {
                is ApiResult.Success -> localState.update { it.copy(isRefreshing = false) }
                is ApiResult.Error -> localState.update {
                    it.copy(isRefreshing = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun setFilter(filter: CallHistoryFilter) {
        localState.update { it.copy(filter = filter) }
    }

    fun openNewCallSheet(show: Boolean) {
        localState.update {
            it.copy(
                showNewCallSheet = show,
                contactQuery = if (show) it.contactQuery else "",
                contactResults = if (show) it.contactResults else emptyList()
            )
        }
    }

    fun onContactQueryChange(query: String) {
        localState.update { it.copy(contactQuery = query) }
        searchJob?.cancel()
        if (query.trim().isEmpty()) {
            localState.update { it.copy(contactResults = emptyList(), isSearchingContacts = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            localState.update { it.copy(isSearchingContacts = true) }
            when (val res = chatRepository.searchUsers(query)) {
                is ApiResult.Success -> localState.update {
                    it.copy(isSearchingContacts = false, contactResults = res.data)
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isSearchingContacts = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun startCallFromHistory(item: CallEntity, isVideo: Boolean) {
        callManager.startOutgoingCall(
            peerId = item.peerId,
            peerName = item.peerDisplayName,
            peerUsername = item.peerUsername,
            peerAvatarKey = item.peerAvatarKey,
            chatId = item.chatId,
            isVideo = isVideo
        )
    }

    fun startCallWithContact(user: PeerUserDto, isVideo: Boolean) {
        openNewCallSheet(false)
        callManager.startOutgoingCall(
            peerId = user.id,
            peerName = user.displayName,
            peerUsername = user.username,
            peerAvatarKey = user.avatarKey,
            chatId = null,
            isVideo = isVideo
        )
    }

    fun showMessage(msg: String) {
        localState.update { it.copy(snackbarMessage = msg) }
    }

    fun consumeSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
        callManager.consumeBannerError()
    }
}
