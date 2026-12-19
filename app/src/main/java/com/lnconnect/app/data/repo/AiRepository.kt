package com.lnconnect.app.data.repo

import com.lnconnect.app.data.api.AiApi
import com.lnconnect.app.data.api.AiAskRequest
import com.lnconnect.app.data.api.AiAskResponse
import com.lnconnect.app.data.api.AiChatRequest
import com.lnconnect.app.data.api.AiChatResponse
import com.lnconnect.app.data.api.AiConversationDto
import com.lnconnect.app.data.api.AiImageRequest
import com.lnconnect.app.data.api.AiImageResponse
import com.lnconnect.app.data.api.AiMessageDto
import com.lnconnect.app.data.api.AiProofreadRequest
import com.lnconnect.app.data.api.AiProofreadResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRepository @Inject constructor(private val aiApi: AiApi) {
    suspend fun sendMessage(
        message: String,
        conversationId: String?,
        imageBase64: String? = null,
        imageMime: String? = null,
        docName: String? = null,
        docContext: String? = null
    ): Result<AiChatResponse> =
        try {
            val response = aiApi.sendMessage(AiChatRequest(message, conversationId, imageBase64, imageMime, docName, docContext))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val detail = Regex("\"detail\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException("LN AI gagal merespons (${response.code()})." + (detail?.let { " $it" } ?: "")))
            }
        } catch (error: Exception) { Result.failure(error) }

    /** Tanya LN AI tentang satu pesan di chat (tanpa menyimpan riwayat). */
    suspend fun ask(question: String, mode: String, instruction: String?, context: List<String>): Result<AiAskResponse> =
        try {
            val response = aiApi.ask(AiAskRequest(question, mode, instruction?.takeIf { it.isNotBlank() }, context.takeIf { it.isNotEmpty() }))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val message = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException(message ?: "LN AI gagal merespons (${response.code()})."))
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

    suspend fun proofread(text: String): Result<AiProofreadResponse> =
        try {
            val response = aiApi.proofread(AiProofreadRequest(text))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val message = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(ProofreadHttpException(response.code(), message ?: "Koreksi gagal (${response.code()})."))
            }
        } catch (error: Exception) { Result.failure(error) }

    suspend fun getConversations(): Result<List<AiConversationDto>> =
        try {
            val response = aiApi.getConversations()
            if (response.isSuccessful) Result.success(response.body()?.conversations.orEmpty())
            else Result.failure(IOException("Gagal memuat riwayat (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }

    suspend fun deleteConversation(conversationId: String): Result<Unit> =
        try {
            val response = aiApi.deleteConversation(conversationId)
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(IOException("Gagal menghapus percakapan (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }

    suspend fun getMessages(conversationId: String): Result<List<AiMessageDto>> =
        try {
            val response = aiApi.getMessages(conversationId)
            if (response.isSuccessful) Result.success(response.body()?.messages.orEmpty())
            else Result.failure(IOException("Gagal memuat percakapan (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }
}

/** Error HTTP koreksi dokumen; [code] 429 berarti batas pemakaian tercapai (jangan dicoba ulang). */
class ProofreadHttpException(val code: Int, message: String) : IOException(message)
