package com.lnconnect.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

@Serializable
data class AiChatRequest(
    val message: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    @SerialName("image_base64") val imageBase64: String? = null,
    @SerialName("image_mime") val imageMime: String? = null
)
@Serializable
data class AiChatResponse(@SerialName("conversation_id") val conversationId: String, val answer: String, @SerialName("created_at") val createdAt: Long = 0L)
@Serializable
data class AiConversationDto(val id: String, val title: String, @SerialName("created_at") val createdAt: Long, @SerialName("updated_at") val updatedAt: Long)
@Serializable
data class AiConversationsResponse(val conversations: List<AiConversationDto> = emptyList())
@Serializable
data class AiMessageDto(val id: String, val role: String, val content: String, @SerialName("created_at") val createdAt: Long)
@Serializable
data class AiMessagesResponse(val messages: List<AiMessageDto> = emptyList())

@Serializable
data class AiImageRequest(val prompt: String)
@Serializable
data class AiImageResponse(@SerialName("image_base64") val imageBase64: String, val mime: String = "image/jpeg")

@Serializable
data class AiProofreadRequest(val text: String)
@Serializable
data class AiProofreadResponse(val corrected: String, val skipped: Boolean = false)

@Serializable
data class AiAskRequest(
    val question: String,
    val mode: String = "answer",
    val instruction: String? = null,
    val context: List<String>? = null
)
@Serializable
data class AiAskResponse(val answer: String, val mode: String = "answer")

interface AiApi {
    @POST("api/ai/ask")
    suspend fun ask(@Body request: AiAskRequest): Response<AiAskResponse>
    @POST("api/ai/proofread")
    suspend fun proofread(@Body request: AiProofreadRequest): Response<AiProofreadResponse>
    @POST("api/ai/image")
    suspend fun generateImage(@Body request: AiImageRequest): Response<AiImageResponse>
    @POST("api/ai/chat")
    suspend fun sendMessage(@Body request: AiChatRequest): Response<AiChatResponse>
    @GET("api/ai/conversations")
    suspend fun getConversations(): Response<AiConversationsResponse>
    @DELETE("api/ai/conversations/{id}")
    suspend fun deleteConversation(@Path("id") conversationId: String): Response<Unit>
    @GET("api/ai/conversations/{id}/messages")
    suspend fun getMessages(@Path("id") conversationId: String): Response<AiMessagesResponse>
}
