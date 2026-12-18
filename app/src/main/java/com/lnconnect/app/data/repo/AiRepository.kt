package com.lnconnect.app.data.repo

import com.lnconnect.app.data.api.AiApi
import com.lnconnect.app.data.api.AiChatRequest
import com.lnconnect.app.data.api.AiChatResponse
import com.lnconnect.app.data.api.AiConversationDto
import com.lnconnect.app.data.api.AiImageRequest
import com.lnconnect.app.data.api.AiImageResponse
import com.lnconnect.app.data.api.AiMessageDto
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRepository @Inject constructor(private val aiApi: AiApi) {
    suspend fun sendMessage(message: String, conversationId: String?): Result<AiChatResponse> =
        try {
            val response = aiApi.sendMessage(AiChatRequest(message, conversationId))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val detail = Regex("\"detail\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException("LN AI gagal merespons (${response.code()})." + (detail?.let { " $it" } ?: "")))
            }
        } catch (error: Exception) { Result.failure(error) }

    suspend fun generateImage(prompt: String): Result<AiImageResponse> =
        try {
            val response = aiApi.generateImage(AiImageRequest(prompt))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val message = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException(message ?: "Gagal membuat gambar (${response.code()})."))
            }
        } catch (error: Exception) { Result.failure(error) }

    suspend fun getConversations(): Result<List<AiConversationDto>> =
        try {
            val response = aiApi.getConversations()
            if (response.isSuccessful) Result.success(response.body()?.conversations.orEmpty())
            else Result.failure(IOException("Gagal memuat riwayat (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }

    suspend fun getMessages(conversationId: String): Result<List<AiMessageDto>> =
        try {
            val response = aiApi.getMessages(conversationId)
            if (response.isSuccessful) Result.success(response.body()?.messages.orEmpty())
            else Result.failure(IOException("Gagal memuat percakapan (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }
}
