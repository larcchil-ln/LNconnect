package com.lnconnect.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming
import okhttp3.ResponseBody

@Serializable
data class AiChatRequest(
    val message: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    @SerialName("image_base64") val imageBase64: String? = null,
    @SerialName("image_mime") val imageMime: String? = null,
    /** Mode belajar: nama PDF dan potongan teks relevan yang dipilih di aplikasi. */
    @SerialName("doc_name") val docName: String? = null,
    @SerialName("doc_context") val docContext: String? = null,
    /** Pesan yang sedang dibalas (swipe/reply); dikirim sebagai konteks ke LN AI. */
    @SerialName("reply_to") val replyTo: AiReplyDto? = null,
    /** Mode suara (Leo): server menjawab singkat tanpa markdown karena jawaban akan dibacakan. */
    val voice: Boolean? = null,
    /** Id model pilihan pengguna (mis. "gemini-pro"). Null/"auto" = server memilih sendiri. */
    val model: String? = null
)
@Serializable
data class AiReplyDto(val role: String, val text: String)
@Serializable
data class AiChatResponse(
    @SerialName("conversation_id") val conversationId: String,
    val answer: String,
    @SerialName("created_at") val createdAt: Long = 0L,
    /** Kartu visual opsional (cuaca / berita) dari data real-time. Server lama tidak mengirimnya. */
    val cards: List<AiCardDto> = emptyList()
)
@Serializable
data class AiWeatherNowDto(
    val temp: Int = 0, val feels: Int = 0, val humidity: Int = 0, val wind: Int = 0,
    val rain: Double = 0.0, val emoji: String = "", val text: String = "", val time: String = ""
)
@Serializable
data class AiWeatherDayDto(
    val label: String = "", val emoji: String = "", val text: String = "",
    val min: Int = 0, val max: Int = 0, val rain: Int? = null
)
@Serializable
data class AiNewsItemDto(
    val title: String = "", val url: String = "", val source: String = "",
    val date: String? = null, val snippet: String = "",
    // Khusus kartu film (type "movies")
    val poster: String? = null, val genres: String? = null, val runtime: Int? = null,
    val rating: Double? = null, val release: String? = null, val overview: String? = null
)
/** Satu kartu visual: type "weather" memakai location/current/days; type "news" memakai title/items. */
@Serializable
data class AiCardDto(
    val type: String,
    val title: String? = null,
    val location: String? = null,
    val current: AiWeatherNowDto? = null,
    val days: List<AiWeatherDayDto> = emptyList(),
    val items: List<AiNewsItemDto> = emptyList()
)
@Serializable
data class AiConversationDto(val id: String, val title: String, @SerialName("created_at") val createdAt: Long, @SerialName("updated_at") val updatedAt: Long)
@Serializable
data class AiConversationsResponse(val conversations: List<AiConversationDto> = emptyList())
@Serializable
data class AiMessageDto(val id: String, val role: String, val content: String, @SerialName("created_at") val createdAt: Long)
@Serializable
data class AiMessagesResponse(val messages: List<AiMessageDto> = emptyList())

/** Edit pesan: hapus pesan mulai [fromCreatedAt] (waktu simpan di server) ke bawah. */
@Serializable
data class AiTruncateRequest(@SerialName("from_created_at") val fromCreatedAt: Long)

/** Permintaan suara ElevenLabs lewat worker: satu kalimat per permintaan, balasan berupa audio MP3. */
@Serializable
data class AiTtsRequest(val text: String, val lang: String? = null, val voice: String? = null)

/** Pilihan suara Leo dari server. */
@Serializable
data class AiVoiceDto(val id: String, val label: String, val note: String = "")
@Serializable
data class AiVoicesResponse(val voices: List<AiVoiceDto> = emptyList())

@Serializable
data class AiModelDto(val id: String, val label: String, val note: String = "", val vision: Boolean = false)
@Serializable
data class AiModelsResponse(val models: List<AiModelDto> = emptyList())

@Serializable
data class AiIntentRequest(val message: String)
/** [intent]: "edit" (foto mau diubah), "ask" (foto ditanyakan), atau "unknown". */
@Serializable
data class AiIntentResponse(val intent: String = "unknown")

@Serializable
data class AiImageRequest(
    val prompt: String,
    @SerialName("conversation_id") val conversationId: String? = null,
    /** Foto sumber (base64) untuk mode edit; null = buat gambar baru dari deskripsi. */
    @SerialName("image_base64") val imageBase64: String? = null,
    @SerialName("image_mime") val imageMime: String? = null
)
/** Satu prompt pengguna dari riwayat (lintas percakapan). */
@Serializable
data class AiPromptDto(val id: String, @SerialName("conversation_id") val conversationId: String, val text: String, @SerialName("created_at") val createdAt: Long)
@Serializable
data class AiPromptsResponse(val prompts: List<AiPromptDto> = emptyList())
@Serializable
data class AiImageResponse(
    @SerialName("image_base64") val imageBase64: String,
    val mime: String = "image/jpeg",
    /** Nama file gambar di riwayat server (null bila server lama / gagal menyimpan). */
    @SerialName("image_key") val imageKey: String? = null
)

/** Catat satu giliran yang dibuat di aplikasi (mis. hasil koreksi dokumen) ke riwayat percakapan. */
@Serializable
data class AiAppendRequest(@SerialName("user_text") val userText: String, @SerialName("assistant_text") val assistantText: String)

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
    @Streaming
    @POST("api/ai/tts")
    suspend fun speak(@Body request: AiTtsRequest): Response<ResponseBody>
    @POST("api/ai/image")
    suspend fun generateImage(@Body request: AiImageRequest): Response<AiImageResponse>
    @POST("api/ai/intent")
    suspend fun classifyIntent(@Body request: AiIntentRequest): Response<AiIntentResponse>
    @GET("api/ai/models")
    suspend fun getModels(): Response<AiModelsResponse>
    @POST("api/ai/chat")
    suspend fun sendMessage(@Body request: AiChatRequest): Response<AiChatResponse>
    /** Versi streaming (SSE): langkah status, kartu data, lalu jawaban yang mengalir. */
    @Streaming
    @POST("api/ai/chat/stream")
    suspend fun sendMessageStream(@Body request: AiChatRequest): Response<ResponseBody>
    @GET("api/ai/conversations")
    suspend fun getConversations(): Response<AiConversationsResponse>
    @GET("api/ai/voices")
    suspend fun getVoices(): Response<AiVoicesResponse>
    @GET("api/ai/prompts")
    suspend fun getPrompts(): Response<AiPromptsResponse>
    @DELETE("api/ai/conversations/{id}")
    suspend fun deleteConversation(@Path("id") conversationId: String): Response<Unit>
    @POST("api/ai/conversations/{id}/truncate")
    suspend fun truncateConversation(@Path("id") conversationId: String, @Body request: AiTruncateRequest): Response<Unit>
    @POST("api/ai/conversations/{id}/append")
    suspend fun appendTurn(@Path("id") conversationId: String, @Body request: AiAppendRequest): Response<Unit>
    @Streaming
    @GET("api/ai/images/{name}")
    suspend fun getImage(@Path("name") name: String): Response<ResponseBody>
    @GET("api/ai/conversations/{id}/messages")
    suspend fun getMessages(@Path("id") conversationId: String): Response<AiMessagesResponse>
}
