package com.lnconnect.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.api.ActiveSessionDto
import com.lnconnect.app.data.api.BlockedUserDto
import com.lnconnect.app.data.api.PrivacySettingsDto
import com.lnconnect.app.data.db.UserEntity
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val user: UserEntity? = null,
    val serverBaseUrl: String = "",
    val showNotificationPreview: Boolean = true,
    val privacy: PrivacySettingsDto = PrivacySettingsDto(),
    val isLoadingPrivacy: Boolean = false,
    val blockedUsers: List<BlockedUserDto> = emptyList(),
    val isLoadingBlocks: Boolean = false,
    val sessions: List<ActiveSessionDto> = emptyList(),
    val isLoadingSessions: Boolean = false,
    val isBusy: Boolean = false,
    val snackbarMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private data class LocalSettingsState(
        val privacy: PrivacySettingsDto = PrivacySettingsDto(),
        val isLoadingPrivacy: Boolean = false,
        val blockedUsers: List<BlockedUserDto> = emptyList(),
        val isLoadingBlocks: Boolean = false,
        val sessions: List<ActiveSessionDto> = emptyList(),
        val isLoadingSessions: Boolean = false,
        val isBusy: Boolean = false,
        val snackbarMessage: String? = null
    )

    private val localState = MutableStateFlow(LocalSettingsState())

    val uiState: StateFlow<SettingsUiState> = combine(
        authRepository.currentUserFlow,
        preferencesStore.preferencesFlow,
        localState
    ) { user, prefs, local ->
        SettingsUiState(
            user = user,
            serverBaseUrl = prefs.serverBaseUrl,
            showNotificationPreview = prefs.showNotificationPreview,
            privacy = local.privacy,
            isLoadingPrivacy = local.isLoadingPrivacy,
            blockedUsers = local.blockedUsers,
            isLoadingBlocks = local.isLoadingBlocks,
            sessions = local.sessions,
            isLoadingSessions = local.isLoadingSessions,
            isBusy = local.isBusy,
            snackbarMessage = local.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun loadPrivacy() {
        viewModelScope.launch {
            localState.update { it.copy(isLoadingPrivacy = true) }
            when (val res = authRepository.getPrivacy()) {
                is ApiResult.Success -> localState.update {
                    it.copy(privacy = res.data, isLoadingPrivacy = false)
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isLoadingPrivacy = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun updatePrivacy(next: PrivacySettingsDto) {
        val previous = localState.value.privacy
        localState.update { it.copy(privacy = next) }
        viewModelScope.launch {
            when (val res = authRepository.updatePrivacy(next)) {
                is ApiResult.Success -> localState.update {
                    it.copy(privacy = res.data, snackbarMessage = "Pengaturan privasi diperbarui")
                }
                is ApiResult.Error -> localState.update {
                    it.copy(privacy = previous, snackbarMessage = res.message)
                }
            }
        }
    }

    fun updateProfile(displayName: String, bio: String, onSuccess: () -> Unit) {
        val trimmedName = displayName.trim()
        if (trimmedName.length < 2) {
            localState.update { it.copy(snackbarMessage = "Nama tampilan minimal 2 karakter.") }
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.updateProfile(displayName = trimmedName, bio = bio.trim())) {
                is ApiResult.Success -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = "Profil diperbarui") }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = res.message) }
                }
            }
        }
    }

    fun updateServerUrl(url: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.testServerConnection(url)) {
                is ApiResult.Success -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = "Server terhubung: ${res.data}") }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = res.message) }
                }
            }
        }
    }

    fun setShowNotificationPreview(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setShowNotificationPreview(enabled)
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        onSuccess: () -> Unit
    ) {
        if (newPassword.length < 8) {
            localState.update { it.copy(snackbarMessage = "Kata sandi baru minimal 8 karakter.") }
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.changePassword(currentPassword, newPassword)) {
                is ApiResult.Success -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = "Kata sandi berhasil diubah") }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    localState.update { it.copy(isBusy = false, snackbarMessage = res.message) }
                }
            }
        }
    }

    fun loadBlockedUsers() {
        viewModelScope.launch {
            localState.update { it.copy(isLoadingBlocks = true) }
            when (val res = authRepository.getBlockedUsers()) {
                is ApiResult.Success -> localState.update {
                    it.copy(blockedUsers = res.data, isLoadingBlocks = false)
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isLoadingBlocks = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun unblockUser(userId: String) {
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.unblockUser(userId)) {
                is ApiResult.Success -> localState.update { state ->
                    state.copy(
                        isBusy = false,
                        blockedUsers = state.blockedUsers.filterNot { it.id == userId },
                        snackbarMessage = "Blokir dibuka"
                    )
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isBusy = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun loadSessions() {
        viewModelScope.launch {
            localState.update { it.copy(isLoadingSessions = true) }
            when (val res = authRepository.getSessions()) {
                is ApiResult.Success -> localState.update {
                    it.copy(sessions = res.data, isLoadingSessions = false)
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isLoadingSessions = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun revokeSession(sessionId: String, onCurrentRevoked: () -> Unit) {
        val target = localState.value.sessions.find { it.id == sessionId }
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.revokeSession(sessionId)) {
                is ApiResult.Success -> {
                    if (target?.isCurrent == true) {
                        localState.update { it.copy(isBusy = false) }
                        onCurrentRevoked()
                    } else {
                        localState.update { state ->
                            state.copy(
                                isBusy = false,
                                sessions = state.sessions.filterNot { it.id == sessionId },
                                snackbarMessage = "Sesi perangkat dicabut"
                            )
                        }
                    }
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isBusy = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun deleteAccount(password: String, onDeleted: () -> Unit) {
        if (password.isBlank()) {
            localState.update { it.copy(snackbarMessage = "Masukkan kata sandi untuk konfirmasi.") }
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isBusy = true) }
            when (val res = authRepository.deleteAccount(password)) {
                is ApiResult.Success -> {
                    localState.update { it.copy(isBusy = false) }
                    onDeleted()
                }
                is ApiResult.Error -> localState.update {
                    it.copy(isBusy = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun consumeSnackbar() {
        localState.update { it.copy(snackbarMessage = null) }
    }
}
