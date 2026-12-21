package com.lnconnect.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class RegisterDeviceRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("public_key") val publicKey: String
)

@Serializable
data class E2eeDeviceDto(
    @SerialName("user_id") val userId: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("public_key") val publicKey: String
)

@Serializable
data class ChatDevicesResponse(
    val members: List<String> = emptyList(),
    val devices: List<E2eeDeviceDto> = emptyList()
)

@Serializable
data class KeyBackupDto(val blob: String? = null)

@Serializable
data class LatestAppDto(@SerialName("version_code") val versionCode: Int = 0)

interface E2eeApi {
    @GET("api/e2ee/backup")
    suspend fun getBackup(): Response<KeyBackupDto>

    @PUT("api/e2ee/backup")
    suspend fun putBackup(@Body request: KeyBackupDto): Response<BasicOkResponse>

    @GET("api/app/latest")
    suspend fun latestApp(): Response<LatestAppDto>

    @retrofit2.http.Streaming
    @GET("api/app/apk")
    suspend fun downloadApk(): Response<okhttp3.ResponseBody>

    @PUT("api/e2ee/device")
    suspend fun registerDevice(@Body request: RegisterDeviceRequest): Response<BasicOkResponse>

    @GET("api/chats/{id}/e2ee-devices")
    suspend fun getChatDevices(@Path("id") chatId: String): Response<ChatDevicesResponse>
}
