package com.lnconnect.app.ui.screens.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.data.repo.SessionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SplashDestination {
    Loading,
    Home,
    Onboarding,
    Auth
}

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _destination = MutableStateFlow(SplashDestination.Loading)
    val destination: StateFlow<SplashDestination> = _destination.asStateFlow()

    init {
        resolveStartupRoute()
    }

    private fun resolveStartupRoute() {
        viewModelScope.launch {
            val session = authRepository.restoreSessionOnLaunch()
            if (session is SessionStatus.Authenticated) {
                _destination.value = SplashDestination.Home
                return@launch
            }
            val onboardingDone = preferencesStore.isOnboardingCompleted()
            _destination.value = if (onboardingDone) {
                SplashDestination.Auth
            } else {
                SplashDestination.Onboarding
            }
        }
    }
}
