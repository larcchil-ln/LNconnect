package com.lnconnect.app.data.repo

import com.lnconnect.app.data.api.AiApi
import com.lnconnect.app.data.api.AiIntentRequest
import com.lnconnect.app.data.api.AiAskRequest
import com.lnconnect.app.data.api.AiAskResponse
import com.lnconnect.app.data.api.AiAppendRequest
import com.lnconnect.app.data.api.AiChatRequest
import com.lnconnect.app.data.api.AiModelDto
import com.lnconnect.app.data.api.AiChatResponse
import com.lnconnect.app.data.api.AiConversationDto
import com.lnconnect.app.data.api.AiImageRequest
import com.lnconnect.app.data.api.AiPromptDto
import com.lnconnect.app.data.api.AiVoiceDto
import com.lnconnect.app.data.api.AiImageResponse
import com.lnconnect.app.data.api.AiMessageDto
import com.lnconnect.app.data.api.AiProofreadRequest
import com.lnconnect.app.data.api.AiProofreadResponse
import com.lnconnect.app.data.api.AiCardDto
import com.lnconnect.app.data.api.AiReplyDto
import com.lnconnect.app.data.api.AiTruncateRequest
import com.lnconnect.app.data.api.AiTtsRequest
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Kejadian dari aliran jawaban LN AI (SSE). */
sealed interface AiStreamEvent {
    /** Satu langkah kerja (mis. "Mencari cuaca di Batu"); [done] = sudah selesai. */
    data class Step(val id: String, val label: String, val detail: String?, val done: Boolean) : AiStreamEvent
    data class Cards(val cards: List<AiCardDto>) : AiStreamEvent
    data class Delta(val text: String) : AiStreamEvent
    data class Done(val conversationId: String, val answer: String, val createdAt: Long) : AiStreamEvent
}

/** Kegagalan dari server selama streaming; [fallbackOk] true bila aman mencoba jalur non-streaming. */
class AiStreamException(message: String, val fallbackOk: Boolean) : IOException(message)

private val streamJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Singleton
class AiRepository @Inject constructor(private val aiApi: AiApi) {
    suspend fun sendMessage(
        message: String,
        conversationId: String?,
        imageBase64: String? = null,
        imageMime: String? = null,
        docName: String? = null,
        docContext: String? = null,
        replyTo: AiReplyDto? = null,
        voice: Boolean = false,
        model: String? = null
    ): Result<AiChatResponse> =
        try {
            val response = aiApi.sendMessage(AiChatRequest(message, conversationId, imageBase64, imageMime, docName, docContext, replyTo, voice.takeIf { it }, model))
            val body = response.body()
            if (response.isSuccessful && body != null) Result.success(body)
            else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val detail = Regex("\"detail\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException("LN AI gagal merespons (${response.code()})." + (detail?.let { " $it" } ?: "")))
            }
        } catch (error: Exception) { Result.failure(error) }

    /**
     * Kirim pesan dan terima jawaban sebagai aliran kejadian. Koneksi tetap hidup selama server bekerja
     * (ada detak "ping"), sehingga jawaban panjang tidak lagi kena timeout seperti permintaan biasa.
     * Bila server belum mendukung streaming (404/405) aliran gagal dengan [AiStreamException.fallbackOk] = true.
     */
    fun streamMessage(
        message: String,
        conversationId: String?,
        imageBase64: String? = null,
        imageMime: String? = null,
        docName: String? = null,
        docContext: String? = null,
        replyTo: AiReplyDto? = null,
        voice: Boolean = false,
        model: String? = null
    ): Flow<AiStreamEvent> = flow {
        val response = aiApi.sendMessageStream(AiChatRequest(message, conversationId, imageBase64, imageMime, docName, docContext, replyTo, voice.takeIf { it }, model))
        if (!response.isSuccessful) {
            val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
            val detail = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
            val code = response.code()
            throw AiStreamException(detail ?: "LN AI gagal merespons ($code).", fallbackOk = code == 404 || code == 405 || code >= 500)
        }
        val body = response.body() ?: throw AiStreamException("Respons LN AI kosong.", fallbackOk = true)
        // Tutup koneksi seketika bila coroutine dibatalkan (tombol Stop) agar bacaan yang sedang menunggu langsung putus.
        val closer = currentCoroutineContext()[Job]?.invokeOnCompletion { runCatching { body.close() } }
        var finished = false
        try {
            val source = body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue // ": ping" dan baris kosong
                val payload = line.removePrefix("data:").trim()
                if (payload.isEmpty()) continue
                val obj = runCatching { streamJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                when (obj.str("type")) {
                    "step" -> emit(AiStreamEvent.Step(obj.str("id") ?: "step", obj.str("label").orEmpty(), obj.str("detail"), obj.str("state") == "done"))
                    "cards" -> {
                        val cards = runCatching {
                            streamJson.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(AiCardDto.serializer()), obj["cards"]!!.jsonArray)
                        }.getOrDefault(emptyList())
                        if (cards.isNotEmpty()) emit(AiStreamEvent.Cards(cards))
                    }
                    "delta" -> obj.str("text")?.let { emit(AiStreamEvent.Delta(it)) }
                    "done" -> {
                        finished = true
                        emit(AiStreamEvent.Done(
                            obj.str("conversation_id").orEmpty(), obj.str("answer").orEmpty(),
                            obj["created_at"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                        ))
                        break
                    }
                    "error" -> throw AiStreamException(obj.str("message") ?: "LN AI gagal merespons.", fallbackOk = false)
                }
            }
        } finally {
            closer?.dispose()
            runCatching { body.close() }
        }
        if (!finished) throw AiStreamException("Koneksi terputus sebelum jawaban selesai.", fallbackOk = true)
    }.flowOn(Dispatchers.IO)

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

    /**
     * Minta suara ElevenLabs (lewat worker) untuk [text] dan simpan sebagai MP3 di [target].
     * Gagal (mis. 503 = API key belum dipasang, 429 = batas pemakaian) -> Result.failure; pemanggil boleh memakai suara bawaan HP.
     */
    suspend fun synthesizeSpeech(text: String, lang: String?, target: File, voice: String? = null): Result<File> =
        try {
            val response = aiApi.speak(AiTtsRequest(text, lang, voice?.takeIf { it != "default" }))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                withContext(Dispatchers.IO) {
                    body.use { b -> target.outputStream().use { out -> b.byteStream().copyTo(out) } }
                }
                if (target.length() > 0L) Result.success(target)
                else { target.delete(); Result.failure(IOException("Audio kosong.")) }
            } else {
                val raw = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
                val message = Regex("\"message\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.get(1)
                Result.failure(IOException(message ?: "Suara gagal dibuat (${response.code()})."))
            }
        } catch (error: CancellationException) {
            target.delete(); throw error
        } catch (error: Exception) { target.delete(); Result.failure(error) }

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

    /** Daftar model yang disediakan server; kosong bila server lama/offline (aplikasi memakai daftar bawaan). */
    suspend fun getModels(): List<AiModelDto> =
        try { aiApi.getModels().body()?.models.orEmpty() } catch (_: Exception) { emptyList() }

    /** Minta AI menentukan apakah pesan yang menyertai foto = "edit" atau "ask"; null bila gagal/tidak jelas. */
    suspend fun classifyImageIntent(message: String): String? =
        try {
            val intent = aiApi.classifyIntent(AiIntentRequest(message)).body()?.intent
            intent?.takeIf { it == "edit" || it == "ask" }
        } catch (error: kotlinx.coroutines.CancellationException) { throw error }
        catch (_: Exception) { null }

    suspend fun generateImage(
        prompt: String,
        conversationId: String? = null,
        sourceBase64: String? = null,
        sourceMime: String? = null
    ): Result<AiImageResponse> =
        try {
            val response = aiApi.generateImage(AiImageRequest(prompt, conversationId, sourceBase64, sourceMime))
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

    /** Daftar suara Leo dari server; kosong bila server lama/offline (aplikasi memakai daftar bawaan). */
    suspend fun getVoices(): List<AiVoiceDto> =
        try { aiApi.getVoices().body()?.voices.orEmpty() } catch (_: Exception) { emptyList() }

    suspend fun getPrompts(): Result<List<AiPromptDto>> =
        try {
            val response = aiApi.getPrompts()
            if (response.isSuccessful) Result.success(response.body()?.prompts.orEmpty())
            else Result.failure(IOException("Gagal memuat riwayat prompt (${response.code()})."))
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

    /** Hapus pesan di server mulai [fromCreatedAt] supaya riwayat model ikut terpotong saat pesan diedit. */
    suspend fun truncateConversation(conversationId: String, fromCreatedAt: Long): Result<Unit> =
        try {
            val response = aiApi.truncateConversation(conversationId, AiTruncateRequest(fromCreatedAt))
            if (response.isSuccessful) Result.success(Unit)
            else Result.failure(IOException("Gagal mengedit pesan (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }

    /** Unduh gambar riwayat ke [target] (dilewati bila file sudah ada). */
    suspend fun downloadImage(name: String, target: File): Result<File> =
        try {
            if (target.exists() && target.length() > 0L) Result.success(target)
            else {
                val response = aiApi.getImage(name)
                val body = response.body()
                if (!response.isSuccessful || body == null) Result.failure(IOException("Gambar riwayat tidak tersedia (${response.code()})."))
                else withContext(Dispatchers.IO) {
                    target.parentFile?.mkdirs()
                    val part = File(target.parentFile, target.name + ".part")
                    body.use { b -> part.outputStream().use { out -> b.byteStream().copyTo(out) } }
                    if (part.renameTo(target)) Result.success(target) else { part.delete(); Result.failure(IOException("Gagal menyimpan gambar.")) }
                }
            }
        } catch (error: Exception) { Result.failure(error) }

    /** Simpan satu giliran buatan aplikasi ke riwayat server. Gagal = diam-diam (hanya riwayat yang terlewat). */
    suspend fun appendTurn(conversationId: String, userText: String, assistantText: String): Boolean =
        try { aiApi.appendTurn(conversationId, AiAppendRequest(userText.take(8000), assistantText.take(60000))).isSuccessful }
        catch (_: Exception) { false }

    suspend fun getMessages(conversationId: String): Result<List<AiMessageDto>> =
        try {
            val response = aiApi.getMessages(conversationId)
            if (response.isSuccessful) Result.success(response.body()?.messages.orEmpty())
            else Result.failure(IOException("Gagal memuat percakapan (${response.code()})."))
        } catch (error: Exception) { Result.failure(error) }
}

/** Error HTTP koreksi dokumen; [code] 429 berarti batas pemakaian tercapai (jangan dicoba ulang). */
class ProofreadHttpException(val code: Int, message: String) : IOException(message)
