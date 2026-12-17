package com.lnconnect.app.data.api

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val ok: Boolean = false,
    val service: String = "",
    val version: String = ""
)

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("created_at") val createdAt: Long = 0L,
    @SerialName("last_seen") val lastSeen: Long = 0L
)

@Serializable
data class TokensDto(
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("expires_in") val expiresInSec: Long = 900L
)

@Serializable
data class RegisterRequest(
    val username: String,
    @SerialName("display_name") val displayName: String,
    val password: String,
    val device: String
)

@Serializable
data class RegisterResponse(
    val user: UserDto,
    val tokens: TokensDto,
    @SerialName("recovery_phrase") val recoveryPhrase: List<String>
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val device: String
)

@Serializable
data class AuthResponse(
    val user: UserDto,
    val tokens: TokensDto
)

@Serializable
data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String
)

@Serializable
data class LogoutRequest(
    @SerialName("refresh_token") val refreshToken: String? = null
)

@Serializable
data class RecoverRequest(
    val username: String,
    @SerialName("recovery_phrase") val recoveryPhrase: String,
    @SerialName("new_password") val newPassword: String,
    val device: String
)

@Serializable
data class NameAvailableResponse(
    val username: String,
    val available: Boolean,
    val reason: String? = null
)

@Serializable
data class ApiErrorResponse(
    val error: String? = null,
    val message: String? = null,
    @SerialName("retry_after") val retryAfterSec: Int? = null
)

@Serializable
data class BasicOkResponse(
    val ok: Boolean = true,
    val message: String? = null
)

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class PatchMeRequest(
    @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("display_name") val displayName: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val bio: String? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("avatar_key") val avatarKey: String? = null
)

@Serializable
data class PrivacySettingsDto(
    @SerialName("last_seen") val lastSeen: String = "everyone",
    @SerialName("read_receipts") val readReceipts: Boolean = true,
    val calls: String = "everyone"
)

@Serializable
data class ChangePasswordRequest(
    @SerialName("current_password") val currentPassword: String,
    @SerialName("new_password") val newPassword: String
)

@Serializable
data class DeleteAccountRequest(
    val password: String
)

@Serializable
data class ActiveSessionDto(
    val id: String,
    val device: String,
    @SerialName("created_at") val createdAt: Long,
    @SerialName("expires_at") val expiresAt: Long,
    @SerialName("is_current") val isCurrent: Boolean = false
)

@Serializable
data class ActiveSessionsResponse(
    val sessions: List<ActiveSessionDto> = emptyList()
)

@Serializable
data class BlockedUserDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("last_seen") val lastSeen: Long = 0L
)

@Serializable
data class BlockedUsersResponse(
    @SerialName("blocked_users") val blockedUsers: List<BlockedUserDto> = emptyList()
)

@Serializable
data class BlockUserRequest(
    @SerialName("user_id") val userId: String
)

@Serializable
data class PushRegisterRequest(
    val token: String,
    val platform: String = "android"
)

@Serializable
data class PushUnregisterRequest(
    val token: String? = null
)
