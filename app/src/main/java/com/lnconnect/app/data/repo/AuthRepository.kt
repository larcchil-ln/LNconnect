package com.lnconnect.app.data.repo

import android.os.Build
import com.lnconnect.app.data.api.ActiveSessionDto
import com.lnconnect.app.data.api.ApiErrorResponse
import com.lnconnect.app.data.api.AuthApi
import com.lnconnect.app.data.api.BlockUserRequest
import com.lnconnect.app.data.api.BlockedUserDto
import com.lnconnect.app.data.api.ChangePasswordRequest
import com.lnconnect.app.data.api.DeleteAccountRequest
import com.lnconnect.app.data.api.LoginRequest
import com.lnconnect.app.data.api.LogoutRequest
import com.lnconnect.app.data.api.NameAvailableResponse
import com.lnconnect.app.data.api.PatchMeRequest
import com.lnconnect.app.data.api.PrivacySettingsDto
import com.lnconnect.app.data.api.RecoverRequest
import com.lnconnect.app.data.api.RefreshRequest
import com.lnconnect.app.data.api.RegisterRequest
import com.lnconnect.app.data.api.RegisterResponse
import com.lnconnect.app.data.api.ServerNotConfiguredException
import com.lnconnect.app.data.api.TokensDto
import com.lnconnect.app.data.api.UserDto
import com.lnconnect.app.data.db.UserDao
import com.lnconnect.app.data.db.UserEntity
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.local.StoredSessionTokens
import com.lnconnect.app.push.PushTokenManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val retryAfterSec: Int? = null,
        val isServerMissing: Boolean = false
    ) : ApiResult<Nothing>
}

sealed interface SessionStatus {
    data object Checking : SessionStatus
    data class Authenticated(val user: UserEntity) : SessionStatus
    data object Unauthenticated : SessionStatus
}

@Singleton
class AuthRepository @Inject constructor(
    private val mediaCache: com.lnconnect.app.data.media.MediaCache,
    private val statusCache: StatusCache,
    private val authApi: AuthApi,
    private val tokenStore: CryptoTokenStore,
    private val preferencesStore: PreferencesStore,
    private val userDao: UserDao,
    private val pushTokenManager: PushTokenManager,
    private val json: Json
) {
    private val refreshMutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionStatus = MutableStateFlow<SessionStatus>(SessionStatus.Checking)
    val sessionStatus: StateFlow<SessionStatus> = _sessionStatus.asStateFlow()

    val currentUserFlow: Flow<UserEntity?> = userDao.observeCurrentUser()

    private fun deviceLabel(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    suspend fun testServerConnection(candidateUrl: String): ApiResult<String> {
        val normalized = PreferencesStore.normalizeBaseUrl(candidateUrl)
        if (normalized.isBlank() || (!normalized.startsWith("https://") && !normalized.startsWith("http://localhost") && !normalized.startsWith("http://10.0.2.2"))) {
            return ApiResult.Error("Masukkan URL HTTPS Worker yang valid (contoh: https://lnconnect-api.akun.workers.dev)")
        }
        val previous = preferencesStore.getServerBaseUrl()
        preferencesStore.setServerBaseUrl(normalized)
        return try {
            val response = authApi.health()
            if (response.isSuccessful && response.body()?.ok == true) {
                ApiResult.Success(normalized)
            } else {
                preferencesStore.setServerBaseUrl(previous)
                ApiResult.Error("Server merespons (${response.code()}), tetapi status tidak sehat.")
            }
        } catch (_: ServerNotConfiguredException) {
            preferencesStore.setServerBaseUrl(previous)
            ApiResult.Error("Format URL server tidak valid.")
        } catch (_: IOException) {
            preferencesStore.setServerBaseUrl(previous)
            ApiResult.Error("Tidak dapat menjangkau server. Periksa URL dan koneksi internetmu.")
        } catch (e: Exception) {
            preferencesStore.setServerBaseUrl(previous)
            ApiResult.Error(e.message ?: "Gagal memeriksa server.")
        }
    }

    suspend fun checkUsernameAvailable(username: String): ApiResult<NameAvailableResponse> {
        return safeCall { authApi.checkUsernameAvailable(username.trim().lowercase()) }
    }

    suspend fun register(
        username: String,
        displayName: String,
        password: String
    ): ApiResult<RegisterResponse> {
        val result = safeCall {
            authApi.register(
                RegisterRequest(
                    username = username.trim().lowercase(),
                    displayName = displayName.trim(),
                    password = password,
                    device = deviceLabel()
                )
            )
        }
        if (result is ApiResult.Success) {
            persistSession(result.data.user, result.data.tokens)
        }
        return result
    }

    suspend fun login(username: String, password: String): ApiResult<UserEntity> {
        val result = safeCall {
            authApi.login(
                LoginRequest(
                    username = username.trim().lowercase(),
                    password = password,
                    device = deviceLabel()
                )
            )
        }
        return when (result) {
            is ApiResult.Success -> {
                val entity = persistSession(result.data.user, result.data.tokens)
                ApiResult.Success(entity)
            }
            is ApiResult.Error -> result
        }
    }

    suspend fun recoverAccount(
        username: String,
        recoveryPhrase: String,
        newPassword: String
    ): ApiResult<UserEntity> {
        val result = safeCall {
            authApi.recover(
                RecoverRequest(
                    username = username.trim().lowercase(),
                    recoveryPhrase = recoveryPhrase.trim().lowercase(),
                    newPassword = newPassword,
                    device = deviceLabel()
                )
            )
        }
        return when (result) {
            is ApiResult.Success -> {
                val entity = persistSession(result.data.user, result.data.tokens)
                ApiResult.Success(entity)
            }
            is ApiResult.Error -> result
        }
    }

    /**
     * Offline-first: bila token dan data pengguna sudah ada di perangkat, langsung anggap sesi
     * valid (tanpa menunggu jaringan) supaya app bisa membuka halaman chat dari cache Room walau
     * tanpa internet atau internet lambat. Validasi ke server berjalan di latar belakang dan baru
     * mengeluarkan pengguna jika server benar-benar menolak sesi (token dicabut/kedaluwarsa).
     */
    suspend fun restoreSessionOnLaunch(): SessionStatus {
        preferencesStore.getServerBaseUrl()
        val stored = tokenStore.getTokens()
        val cachedUser = userDao.getCurrentUser()

        if (stored == null) {
            _sessionStatus.value = SessionStatus.Unauthenticated
            return SessionStatus.Unauthenticated
        }

        if (cachedUser != null) {
            _sessionStatus.value = SessionStatus.Authenticated(cachedUser)
            backgroundScope.launch { validateSessionInBackground(stored) }
            return _sessionStatus.value
        }

        // Tidak ada cache pengguna (instalasi/data baru): perlu jaringan, tapi dibatasi waktunya.
        val result = withTimeoutOrNull(NO_CACHE_RESTORE_TIMEOUT_MS) { fetchAndPersistCurrentUser(stored) }
        return when (result) {
            is UserEntity -> {
                _sessionStatus.value = SessionStatus.Authenticated(result)
                _sessionStatus.value
            }
            else -> {
                _sessionStatus.value = SessionStatus.Unauthenticated
                SessionStatus.Unauthenticated
            }
        }
    }

    private suspend fun validateSessionInBackground(stored: StoredSessionTokens) {
        try {
            val nowSec = System.currentTimeMillis() / 1000L
            if (stored.expiresAtSec - nowSec < 60L) {
                refreshAccessToken()
                if (tokenStore.getTokens() == null) {
                    // refresh ditolak server (401/403) -> sesi sudah dibersihkan
                    _sessionStatus.value = SessionStatus.Unauthenticated
                    return
                }
            }
            val me = safeCall { authApi.getMe() }
            if (me is ApiResult.Success) {
                userDao.upsertUser(me.data.toEntity(isCurrent = true))
            } else if (me is ApiResult.Error && me.statusCode == 401) {
                // Authenticator sudah mencoba refresh; 401 di sini berarti sesi memang tidak valid.
                if (!refreshAccessToken()) {
                    if (tokenStore.getTokens() == null) {
                        _sessionStatus.value = SessionStatus.Unauthenticated
                    }
                }
            }
            // Error jaringan/server lain: abaikan, tetap pakai sesi lokal.
        } catch (_: Exception) {
            // Offline atau server lambat: tetap pakai sesi lokal.
        }
    }

    private suspend fun fetchAndPersistCurrentUser(stored: StoredSessionTokens): UserEntity? {
        val nowSec = System.currentTimeMillis() / 1000L
        if (stored.expiresAtSec - nowSec < 60L) refreshAccessToken()
        var me = safeCall { authApi.getMe() }
        if (me is ApiResult.Error && me.statusCode == 401 && refreshAccessToken()) {
            me = safeCall { authApi.getMe() }
        }
        return if (me is ApiResult.Success) {
            val entity = me.data.toEntity(isCurrent = true)
            userDao.upsertUser(entity)
            entity
        } else {
            if (me is ApiResult.Error && me.statusCode == 401) clearLocalSession()
            null
        }
    }

    suspend fun refreshAccessToken(): Boolean = refreshMutex.withLock {
        val current = tokenStore.getTokens() ?: return@withLock false
        return@withLock try {
            val resp = authApi.refresh(RefreshRequest(current.refreshToken))
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                persistSession(body.user, body.tokens)
                true
            } else {
                if (resp.code() == 401 || resp.code() == 403) {
                    clearLocalSession()
                }
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateProfile(
        displayName: String? = null,
        bio: String? = null,
        avatarKey: String? = null
    ): ApiResult<UserEntity> {
        val result = safeCall {
            authApi.updateMe(PatchMeRequest(displayName = displayName, bio = bio, avatarKey = avatarKey))
        }
        return when (result) {
            is ApiResult.Success -> {
                val entity = result.data.toEntity(isCurrent = true)
                userDao.upsertUser(entity)
                _sessionStatus.value = SessionStatus.Authenticated(entity)
                ApiResult.Success(entity)
            }
            is ApiResult.Error -> result
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<Unit> {
        return when (val res = safeCall {
            authApi.changePassword(ChangePasswordRequest(currentPassword, newPassword))
        }) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun getPrivacy(): ApiResult<PrivacySettingsDto> {
        return safeCall { authApi.getPrivacy() }
    }

    suspend fun updatePrivacy(settings: PrivacySettingsDto): ApiResult<PrivacySettingsDto> {
        return safeCall { authApi.updatePrivacy(settings) }
    }

    suspend fun getBlockedUsers(): ApiResult<List<BlockedUserDto>> {
        return when (val res = safeCall { authApi.getBlockedUsers() }) {
            is ApiResult.Success -> ApiResult.Success(res.data.blockedUsers)
            is ApiResult.Error -> res
        }
    }

    suspend fun blockUser(userId: String): ApiResult<Unit> {
        return when (val res = safeCall { authApi.blockUser(BlockUserRequest(userId)) }) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun unblockUser(userId: String): ApiResult<Unit> {
        return when (val res = safeCall { authApi.unblockUser(userId) }) {
            is ApiResult.Success -> ApiResult.Success(Unit)
            is ApiResult.Error -> res
        }
    }

    suspend fun getSessions(): ApiResult<List<ActiveSessionDto>> {
        return when (val res = safeCall { authApi.getSessions() }) {
            is ApiResult.Success -> ApiResult.Success(res.data.sessions)
            is ApiResult.Error -> res
        }
    }

    suspend fun revokeSession(sessionId: String): ApiResult<Unit> {
        val currentSid = tokenStore.getTokens()?.sessionId
        val res = safeCall { authApi.revokeSession(sessionId) }
        return when (res) {
            is ApiResult.Success -> {
                if (currentSid == sessionId) {
                    clearLocalSession()
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun deleteAccount(password: String): ApiResult<Unit> {
        runCatching { pushTokenManager.unregisterToken() }
        return when (val res = safeCall { authApi.deleteMe(DeleteAccountRequest(password)) }) {
            is ApiResult.Success -> {
                clearLocalSession()
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> res
        }
    }

    suspend fun logout() {
        runCatching { pushTokenManager.unregisterToken() }
        val refreshToken = tokenStore.getTokens()?.refreshToken
        runCatching {
            authApi.logout(LogoutRequest(refreshToken))
        }
        clearLocalSession()
    }

    private suspend fun clearLocalSession() {
        tokenStore.clear()
        mediaCache.clear()
        statusCache.clear()
        userDao.clearCurrentUser()
        _sessionStatus.value = SessionStatus.Unauthenticated
    }

    private suspend fun persistSession(user: UserDto, tokens: TokensDto): UserEntity {
        val expiresAt = (System.currentTimeMillis() / 1000L) + tokens.expiresInSec
        tokenStore.saveTokens(
            StoredSessionTokens(
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                sessionId = tokens.sessionId,
                userId = user.id,
                expiresAtSec = expiresAt
            )
        )
        val entity = user.toEntity(isCurrent = true)
        userDao.upsertUser(entity)
        _sessionStatus.value = SessionStatus.Authenticated(entity)
        return entity
    }

    private fun UserDto.toEntity(isCurrent: Boolean) = UserEntity(
        id = id,
        username = username,
        displayName = displayName,
        bio = bio,
        avatarKey = avatarKey,
        createdAt = createdAt,
        lastSeen = lastSeen,
        isCurrentUser = isCurrent
    )

    private suspend fun <T> safeCall(block: suspend () -> Response<T>): ApiResult<T> {
        return try {
            val response = block()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                ApiResult.Success(body)
            } else {
                val rawErr = response.errorBody()?.string()
                val parsed = rawErr?.let {
                    runCatching { json.decodeFromString<ApiErrorResponse>(it) }.getOrNull()
                }
                val retryAfter = response.headers()["Retry-After"]?.toIntOrNull()
                    ?: parsed?.retryAfterSec
                val parsedMessage = parsed?.message?.takeIf { it.isNotBlank() }
                val parsedError = parsed?.error?.takeIf { it.isNotBlank() }
                val msg = when {
                    response.code() == 429 && retryAfter != null ->
                        "Terlalu banyak percobaan, coba $retryAfter dtk lagi"
                    response.code() == 429 ->
                        "Terlalu banyak percobaan, coba beberapa saat lagi"
                    parsedMessage != null -> parsedMessage
                    parsedError != null -> parsedError
                    else -> "Permintaan gagal (${response.code()})"
                }
                ApiResult.Error(
                    message = msg,
                    statusCode = response.code(),
                    retryAfterSec = retryAfter
                )
            }
        } catch (_: ServerNotConfiguredException) {
            ApiResult.Error(
                message = "Layanan sedang tidak tersedia. Periksa koneksi internetmu dan coba lagi.",
                isServerMissing = true
            )
        } catch (_: IOException) {
            ApiResult.Error("Koneksi terputus. Periksa jaringan internetmu dan coba lagi.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Terjadi kesalahan tak terduga.")
        }
    }

    private companion object {
        const val NO_CACHE_RESTORE_TIMEOUT_MS = 4_000L
    }
}
