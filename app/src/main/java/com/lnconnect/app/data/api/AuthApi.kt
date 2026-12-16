package com.lnconnect.app.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface AuthApi {
    @GET("api/health")
    suspend fun health(): Response<HealthResponse>

    @GET("api/auth/name-available")
    suspend fun checkUsernameAvailable(
        @Query("username") username: String
    ): Response<NameAvailableResponse>

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<RegisterResponse>

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): Response<AuthResponse>

    @POST("api/auth/logout")
    suspend fun logout(@Body request: LogoutRequest): Response<BasicOkResponse>

    @POST("api/auth/recover")
    suspend fun recover(@Body request: RecoverRequest): Response<AuthResponse>

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<BasicOkResponse>

    @GET("api/me")
    suspend fun getMe(): Response<UserDto>

    @PATCH("api/me")
    suspend fun updateMe(@Body request: PatchMeRequest): Response<UserDto>

    @HTTP(method = "DELETE", path = "api/me", hasBody = true)
    suspend fun deleteMe(@Body request: DeleteAccountRequest): Response<BasicOkResponse>

    @GET("api/privacy")
    suspend fun getPrivacy(): Response<PrivacySettingsDto>

    @PATCH("api/privacy")
    suspend fun updatePrivacy(@Body request: PrivacySettingsDto): Response<PrivacySettingsDto>

    @GET("api/blocks")
    suspend fun getBlockedUsers(): Response<BlockedUsersResponse>

    @POST("api/blocks")
    suspend fun blockUser(@Body request: BlockUserRequest): Response<BasicOkResponse>

    @DELETE("api/blocks/{userId}")
    suspend fun unblockUser(@Path("userId") userId: String): Response<BasicOkResponse>

    @GET("api/sessions")
    suspend fun getSessions(): Response<ActiveSessionsResponse>

    @DELETE("api/sessions/{id}")
    suspend fun revokeSession(@Path("id") sessionId: String): Response<BasicOkResponse>

    @POST("api/push/register")
    suspend fun registerPushToken(@Body request: PushRegisterRequest): Response<BasicOkResponse>

    @HTTP(method = "DELETE", path = "api/push/register", hasBody = true)
    suspend fun unregisterPushToken(@Body request: PushUnregisterRequest): Response<BasicOkResponse>
}
