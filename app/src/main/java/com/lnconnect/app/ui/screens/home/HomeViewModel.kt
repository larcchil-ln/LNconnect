package com.lnconnect.app.ui.screens.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.db.UserEntity
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val user: UserEntity? = null,
    val serverBaseUrl: String = "",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPreset: AccentPreset = AccentPreset.FOREST_EMERALD,
    val dynamicColor: Boolean = false,
    val totalUnread: Int = 0,
    val socketState: SocketState = SocketState.Disconnected,
    val isUploadingAvatar: Boolean = false,
    val snackbarMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val stickerStore: com.lnconnect.app.data.media.StickerStore,
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val profileStatusFlow = MutableStateFlow(ProfileUploadState())

    private data class ProfileUploadState(
        val isUploadingAvatar: Boolean = false,
        val snackbarMessage: String? = null
    )

    val uiState: StateFlow<HomeUiState> = combine(
        authRepository.currentUserFlow,
        preferencesStore.preferencesFlow,
        chatRepository.totalUnreadFlow,
        chatRepository.socketState,
        profileStatusFlow
    ) { user, prefs, totalUnread, socketState, uploadState ->
        HomeUiState(
            user = user,
            serverBaseUrl = prefs.serverBaseUrl,
            themeMode = prefs.themeMode,
            accentPreset = prefs.accentPreset,
            dynamicColor = prefs.dynamicColor,
            totalUnread = totalUnread,
            socketState = socketState,
            isUploadingAvatar = uploadState.isUploadingAvatar,
            snackbarMessage = uploadState.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    val builtInStickers = stickerStore.builtInStickers
    val customStickers = stickerStore.customStickers

    init {
        viewModelScope.launch { runCatching { stickerStore.ensureInitialized() } }
    }

    fun uploadAvatar(uri: Uri) {
        viewModelScope.launch {
            profileStatusFlow.update { it.copy(isUploadingAvatar = true) }
            when (val res = chatRepository.uploadAvatar(uri)) {
                is ApiResult.Success -> profileStatusFlow.update {
                    it.copy(isUploadingAvatar = false, snackbarMessage = "Foto profil diperbarui")
                }
                is ApiResult.Error -> profileStatusFlow.update {
                    it.copy(isUploadingAvatar = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun consumeSnackbar() {
        profileStatusFlow.update { it.copy(snackbarMessage = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesStore.setThemeMode(mode) }
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { preferencesStore.setAccentPreset(preset) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesStore.setDynamicColor(enabled) }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            onLoggedOut()
        }
    }
}
