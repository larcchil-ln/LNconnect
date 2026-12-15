package com.lnconnect.app.data.api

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
