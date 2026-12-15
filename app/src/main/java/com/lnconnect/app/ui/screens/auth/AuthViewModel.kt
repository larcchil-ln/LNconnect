package com.lnconnect.app.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.ApiResult
import com.lnconnect.app.data.repo.AuthRepository
import com.lnconnect.app.ui.components.ButtonMorphState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface UsernameAvailability {
    data object Idle : UsernameAvailability
    data object Checking : UsernameAvailability
    data object Available : UsernameAvailability
    data class Unavailable(val reason: String) : UsernameAvailability
    data class Invalid(val reason: String) : UsernameAvailability
}

data class AuthUiState(
    val isRegisterMode: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val usernameAvailability: UsernameAvailability = UsernameAvailability.Idle,
    val usernameError: String? = null,
    val displayNameError: String? = null,
    val passwordError: String? = null,
    val formError: String? = null,
    val rateLimitSeconds: Int? = null,
    val buttonState: ButtonMorphState = ButtonMorphState.Idle,
    val serverBaseUrl: String = "",
    val isServerConnected: Boolean = false,
    val showServerSheet: Boolean = false,
    val serverInput: String = "",
    val serverChecking: Boolean = false,
    val serverError: String? = null,
    val recoveryPhraseModal: List<String>? = null,
    val recoveryConfirmed: Boolean = false,
    val showRecoverSheet: Boolean = false,
    val recoverUsername: String = "",
    val recoverPhraseInput: String = "",
    val recoverNewPassword: String = "",
    val recoverLoading: Boolean = false,
    val recoverError: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val preferencesStore: PreferencesStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    private var availabilityJob: Job? = null
    private var rateLimitJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesStore.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        serverBaseUrl = prefs.serverBaseUrl,
                        isServerConnected = prefs.serverBaseUrl.isNotBlank(),
                        serverInput = it.serverInput.ifBlank { prefs.serverBaseUrl }
                    )
                }
            }
        }
    }

    fun switchMode(registerMode: Boolean) {
        _uiState.update {
            it.copy(
                isRegisterMode = registerMode,
                usernameError = null,
                displayNameError = null,
                passwordError = null,
                formError = null,
                buttonState = ButtonMorphState.Idle
            )
        }
        if (registerMode) {
            triggerUsernameCheck(_uiState.value.username)
        } else {
            availabilityJob?.cancel()
            _uiState.update { it.copy(usernameAvailability = UsernameAvailability.Idle) }
        }
    }

    fun onUsernameChange(value: String) {
        val cleaned = value.lowercase().filter { it.isLetterOrDigit() || it == '_' || it == '.' }
            .take(24)
        _uiState.update {
            it.copy(
                username = cleaned,
                usernameError = null,
                formError = null
            )
        }
        if (_uiState.value.isRegisterMode) {
            triggerUsernameCheck(cleaned)
        }
    }

    fun onDisplayNameChange(value: String) {
        _uiState.update {
            it.copy(
                displayName = value.take(40),
                displayNameError = null,
                formError = null
            )
        }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value.take(128),
                passwordError = null,
                formError = null
            )
        }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    private fun triggerUsernameCheck(username: String) {
        availabilityJob?.cancel()
        if (username.isBlank()) {
            _uiState.update { it.copy(usernameAvailability = UsernameAvailability.Idle) }
            return
        }
        if (!USERNAME_REGEX.matches(username)) {
            _uiState.update {
                it.copy(
                    usernameAvailability = UsernameAvailability.Invalid(
                        "Gunakan 3–24 huruf kecil, angka, titik, atau _"
                    )
                )
            }
            return
        }
        if (_uiState.value.serverBaseUrl.isBlank()) {
            _uiState.update { it.copy(usernameAvailability = UsernameAvailability.Idle) }
            return
        }

        _uiState.update { it.copy(usernameAvailability = UsernameAvailability.Checking) }
        availabilityJob = viewModelScope.launch {
            delay(400)
            when (val res = authRepository.checkUsernameAvailable(username)) {
                is ApiResult.Success -> {
                    val body = res.data
                    _uiState.update {
                        it.copy(
                            usernameAvailability = if (body.available) {
                                UsernameAvailability.Available
                            } else {
                                UsernameAvailability.Unavailable(
                                    body.reason ?: "Username sudah dipakai"
                                )
                            }
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(usernameAvailability = UsernameAvailability.Idle) }
                }
            }
        }
    }

    fun submit(onAuthenticated: () -> Unit) {
        val state = _uiState.value
        if (state.buttonState != ButtonMorphState.Idle) return

        if (state.serverBaseUrl.isBlank()) {
            _uiState.update {
                it.copy(
                    showServerSheet = true,
                    formError = "Hubungkan ke server Worker terlebih dahulu."
                )
            }
            return
        }

        val username = state.username.trim()
        val displayName = state.displayName.trim()
        val password = state.password

        var hasError = false
        var uErr: String? = null
        var dErr: String? = null
        var pErr: String? = null

        if (!USERNAME_REGEX.matches(username)) {
            uErr = "Username harus 3–24 karakter (huruf kecil, angka, . atau _)"
            hasError = true
        }
        if (state.isRegisterMode && displayName.length < 2) {
            dErr = "Nama tampilan minimal 2 karakter"
            hasError = true
        }
        if (password.length < 8) {
            pErr = "Kata sandi minimal 8 karakter"
            hasError = true
        }

        if (hasError) {
            _uiState.update {
                it.copy(
                    usernameError = uErr,
                    displayNameError = dErr,
                    passwordError = pErr
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(buttonState = ButtonMorphState.Loading, formError = null) }

            if (state.isRegisterMode) {
                when (val res = authRepository.register(username, displayName, password)) {
                    is ApiResult.Success -> {
                        _uiState.update {
                            it.copy(
                                buttonState = ButtonMorphState.Success,
                                recoveryPhraseModal = res.data.recoveryPhrase,
                                recoveryConfirmed = false
                            )
                        }
                    }
                    is ApiResult.Error -> handleAuthError(res)
                }
            } else {
                when (val res = authRepository.login(username, password)) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(buttonState = ButtonMorphState.Success) }
                        delay(450)
                        onAuthenticated()
                    }
                    is ApiResult.Error -> handleAuthError(res)
                }
            }
        }
    }

    private fun handleAuthError(error: ApiResult.Error) {
        if (error.retryAfterSec != null && error.retryAfterSec > 0) {
            startRateLimitCountdown(error.retryAfterSec)
        }
        _uiState.update {
            it.copy(
                buttonState = ButtonMorphState.Idle,
                formError = error.message,
                showServerSheet = if (error.isServerMissing) true else it.showServerSheet
            )
        }
    }

    private fun startRateLimitCountdown(seconds: Int) {
        rateLimitJob?.cancel()
        rateLimitJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                _uiState.update {
                    it.copy(
                        rateLimitSeconds = remaining,
                        formError = "Terlalu banyak percobaan, coba $remaining dtk lagi"
                    )
                }
                delay(1000)
                remaining--
            }
            _uiState.update { it.copy(rateLimitSeconds = null) }
        }
    }

    fun setRecoveryConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(recoveryConfirmed = confirmed) }
    }

    fun finishRecoveryModal(onAuthenticated: () -> Unit) {
        _uiState.update { it.copy(recoveryPhraseModal = null) }
        onAuthenticated()
    }

    fun openServerSheet(open: Boolean) {
        _uiState.update {
            it.copy(
                showServerSheet = open,
                serverError = null,
                serverInput = it.serverBaseUrl
            )
        }
    }

    fun onServerInputChange(value: String) {
        _uiState.update { it.copy(serverInput = value, serverError = null) }
    }

    fun saveAndTestServer() {
        val candidate = _uiState.value.serverInput.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(serverChecking = true, serverError = null) }
            when (val res = authRepository.testServerConnection(candidate)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            serverChecking = false,
                            serverBaseUrl = res.data,
                            isServerConnected = true,
                            showServerSheet = false,
                            formError = null
                        )
                    }
                    if (_uiState.value.isRegisterMode) {
                        triggerUsernameCheck(_uiState.value.username)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            serverChecking = false,
                            serverError = res.message
                        )
                    }
                }
            }
        }
    }

    fun openRecoverSheet(open: Boolean) {
        _uiState.update {
            it.copy(
                showRecoverSheet = open,
                recoverError = null,
                recoverUsername = it.username
            )
        }
    }

    fun updateRecoverFields(
        username: String = _uiState.value.recoverUsername,
        phrase: String = _uiState.value.recoverPhraseInput,
        newPassword: String = _uiState.value.recoverNewPassword
    ) {
        _uiState.update {
            it.copy(
                recoverUsername = username.lowercase(),
                recoverPhraseInput = phrase,
                recoverNewPassword = newPassword,
                recoverError = null
            )
        }
    }

    fun submitRecovery(onAuthenticated: () -> Unit) {
        val s = _uiState.value
        val words = s.recoverPhraseInput.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (s.recoverUsername.isBlank()) {
            _uiState.update { it.copy(recoverError = "Masukkan username akunmu.") }
            return
        }
        if (words.size != 12) {
            _uiState.update { it.copy(recoverError = "Masukkan tepat 12 kata kode pemulihan.") }
            return
        }
        if (s.recoverNewPassword.length < 8) {
            _uiState.update { it.copy(recoverError = "Kata sandi baru minimal 8 karakter.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(recoverLoading = true, recoverError = null) }
            when (
                val res = authRepository.recoverAccount(
                    username = s.recoverUsername,
                    recoveryPhrase = words.joinToString(" "),
                    newPassword = s.recoverNewPassword
                )
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(recoverLoading = false, showRecoverSheet = false) }
                    onAuthenticated()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(recoverLoading = false, recoverError = res.message) }
                }
            }
        }
    }

    private companion object {
        val USERNAME_REGEX = Regex("^[a-z0-9._]{3,24}$")
    }
}
