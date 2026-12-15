package com.lnconnect.app.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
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

    @GET("api/me")
    suspend fun getMe(): Response<UserDto>
}
