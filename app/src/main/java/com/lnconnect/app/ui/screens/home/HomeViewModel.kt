package com.lnconnect.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.db.UserEntity
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val user: UserEntity? = null,
    val serverBaseUrl: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.ELECTRIC_VIOLET,
    val dynamicColor: Boolean = false,
    val totalUnread: Int = 0
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val chatRepository: ChatRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        authRepository.currentUserFlow,
        preferencesStore.preferencesFlow,
        chatRepository.totalUnreadFlow
    ) { user, prefs, totalUnread ->
        HomeUiState(
            user = user,
            serverBaseUrl = prefs.serverBaseUrl,
            themeMode = prefs.themeMode,
            accentPreset = prefs.accentPreset,
            dynamicColor = prefs.dynamicColor,
            totalUnread = totalUnread
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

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
