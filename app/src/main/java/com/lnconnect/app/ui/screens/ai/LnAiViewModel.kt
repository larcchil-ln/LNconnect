package com.lnconnect.app.ui.screens.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.PdfTools
import com.lnconnect.app.data.repo.ProofreadHttpException
import com.lnconnect.app.data.repo.AiRepository
import com.lnconnect.app.data.repo.AuthRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.Locale
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class LnAiMessage(
    val role: String,
    val content: String,
    val imagePath: String? = null,
    val time: Long = System.currentTimeMillis(),
    /** Nama file asal & teks hasil koreksi (jika pesan ini hasil koreksi dokumen). */
    val docName: String? = null,
    val docText: String? = null
)
data class LnAiUiState(
    val messages: List<LnAiMessage> = emptyList(),
    val isSending: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    val conversationId: String? = null,
    val progress: String? = null,
    /** Bahasa suara (pengenalan ucapan & pembacaan), tag BCP-47. */
    val voiceLang: String = "id-ID",
    /** Jika aktif, balasan AI otomatis dibacakan. */
    val autoSpeak: Boolean = false,
    /** Indeks pesan yang sedang dibacakan, -1 jika tidak ada. */
    val speakingIndex: Int = -1
)

@HiltViewModel
class LnAiViewModel @Inject constructor(
    private val repository: AiRepository,
    private val chatRepository: ChatRepository,
    authRepository: AuthRepository,
    private val mediaHelper: MediaHelper,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _uiState = MutableStateFlow(LnAiUiState())
    val uiState: StateFlow<LnAiUiState> = _uiState.asStateFlow()

    private val voice = LnAiVoice(context) { _uiState.update { it.copy(speakingIndex = -1) } }

    override fun onCleared() {
        voice.shutdown()
        super.onCleared()
    }

    /** Nama panggilan user untuk sapaan "Halo, oel!". */
    val firstName: kotlinx.coroutines.flow.Flow<String> = authRepository.currentUserFlow.map { user ->
        user?.displayName?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: user?.username?.takeIf { it.isNotBlank() }
            ?: "Teman"
    }

    /** Daftar chat untuk pilihan tujuan tombol "Kirim ke chat". */
    val chats = chatRepository.activeChatsFlow

    fun sendMessage(rawMessage: String) {
        val message = rawMessage.trim()
        val current = _uiState.value
        if (message.isEmpty() || current.isSending) return
        _uiState.value = current.copy(messages = current.messages + LnAiMessage("user", message), isSending = true, error = null)
        viewModelScope.launch {
            repository.sendMessage(message, current.conversationId)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", response.answer),
                        conversationId = response.conversationId,
                        isSending = false,
                        error = null
                    )
                    if (_uiState.value.autoSpeak) speakText(response.answer, _uiState.value.messages.lastIndex)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(isSending = false, error = error.message ?: "Tidak dapat menghubungi LN AI.")
                }
        }
    }

    fun generateImage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val current = _uiState.value
        if (prompt.length < 3 || current.isSending) return
        _uiState.value = current.copy(
            messages = current.messages + LnAiMessage("user", prompt),
            isSending = true,
            isGeneratingImage = true,
            error = null
        )
        viewModelScope.launch {
            repository.generateImage(prompt)
                .mapCatching { response ->
                    withContext(Dispatchers.IO) {
                        val bytes = Base64.decode(response.imageBase64, Base64.DEFAULT)
                        val dir = File(context.cacheDir, "ai_images").apply { mkdirs() }
                        File(dir, "${UUID.randomUUID()}.jpg").also { it.writeBytes(bytes) }.absolutePath
                    }
                }
                .onSuccess { path ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", "Ini gambarnya ✨", imagePath = path),
                        isSending = false,
                        isGeneratingImage = false,
                        error = null
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isSending = false,
                        isGeneratingImage = false,
                        error = error.message ?: "Tidak dapat membuat gambar."
                    )
                }
        }
    }

    fun sendImageToChats(imagePath: String, chatIds: Set<String>) {
        if (chatIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val prepared = mediaHelper.prepareCompressedImage(Uri.fromFile(File(imagePath)))
                chatIds.forEach { chatId -> chatRepository.sendMediaMessage(chatId, "image", prepared) }
            }.onSuccess {
                _uiState.value = _uiState.value.copy(notice = "Gambar dikirim")
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(notice = error.message ?: "Gagal mengirim gambar.")
            }
        }
    }

    private fun failProofread(message: String) {
        _uiState.value = _uiState.value.copy(isSending = false, progress = null, error = message)
    }

    /** Baca PDF, koreksi per bagian lewat LN AI, lalu tampilkan hasil yang siap diekspor. */
    fun proofreadPdf(uri: Uri) {
        val current = _uiState.value
        if (current.isSending) return
        val fileName = PdfTools.displayName(context, uri)
        _uiState.value = current.copy(
            messages = current.messages + LnAiMessage("user", "📄 $fileName\nTolong koreksi dokumen ini."),
            isSending = true, error = null, progress = "Membaca PDF..."
        )
        viewModelScope.launch {
            val pdf = withContext(Dispatchers.IO) { runCatching { PdfTools.extractText(context, uri) } }
                .getOrElse { failProofread(it.message ?: "PDF tidak dapat dibaca."); return@launch }

            var text = pdf.text
            var trimmed = false
            if (text.length > PdfTools.MAX_CHARS) {
                val cut = text.lastIndexOf("\n\n", PdfTools.MAX_CHARS).takeIf { it > 0 } ?: PdfTools.MAX_CHARS
                text = text.substring(0, cut); trimmed = true
            }
            val chunks = PdfTools.chunk(text)
            val out = StringBuilder()
            var changed = 0; var skipped = 0; var failed = 0; var limitHit = false

            for ((i, chunk) in chunks.withIndex()) {
                if (out.isNotEmpty()) out.append("\n\n")
                if (limitHit) { out.append(chunk); continue }
                _uiState.value = _uiState.value.copy(progress = "Mengoreksi bagian ${i + 1} dari ${chunks.size}...")
                var result = repository.proofread(chunk)
                val firstError = result.exceptionOrNull()
                if (firstError != null && !(firstError is ProofreadHttpException && firstError.code == 429)) {
                    result = repository.proofread(chunk) // coba ulang sekali
                }
                val response = result.getOrNull()
                val error = result.exceptionOrNull()
                when {
                    response != null -> {
                        out.append(response.corrected)
                        if (response.skipped) skipped++ else if (response.corrected.trim() != chunk.trim()) changed++
                    }
                    error is ProofreadHttpException && error.code == 429 -> {
                        limitHit = true; out.append(chunk)
                        if (i == 0) { failProofread(error.message ?: "Batas pemakaian tercapai."); return@launch }
                    }
                    else -> { failed++; out.append(chunk) }
                }
            }
            if (failed == chunks.size) { failProofread("Koreksi gagal. Periksa koneksi lalu coba lagi."); return@launch }

            val summary = buildString {
                append("Koreksi selesai ✨\n")
                append("• ${pdf.pageCount} halaman, ${chunks.size} bagian\n")
                append("• $changed bagian diperbaiki")
                if (skipped > 0) append("\n• $skipped bagian dilewati karena hasil AI tidak meyakinkan (dibiarkan seperti asli)")
                if (failed > 0) append("\n• $failed bagian gagal diproses (dibiarkan seperti asli)")
                if (limitHit) append("\n• Batas pemakaian tercapai, sisa dokumen belum dikoreksi")
                if (trimmed) append("\n• Dokumen terlalu panjang, hanya sebagian awal yang diproses")
            }
            _uiState.value = _uiState.value.copy(
                messages = _uiState.value.messages + LnAiMessage(
                    "assistant", summary, docName = fileName, docText = out.toString().trim()
                ),
                isSending = false, progress = null, error = null
            )
        }
    }

    /** Simpan teks hasil koreksi sebagai PDF baru ke [uri] pilihan user. */
    fun savePdf(uri: Uri, title: String, text: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri) ?: error("Tidak bisa menulis file.")
                    out.use { PdfTools.writePdf(it, title, text) }
                }
            }.onSuccess {
                _uiState.value = _uiState.value.copy(notice = "PDF hasil koreksi tersimpan")
            }.onFailure { error ->
                _uiState.value = _uiState.value.copy(notice = error.message ?: "Gagal menyimpan PDF.")
            }
        }
    }

    // ---------- Suara ----------
    fun setVoiceLanguage(tag: String) {
        stopSpeaking()
        _uiState.update { it.copy(voiceLang = tag) }
    }

    fun toggleAutoSpeak() {
        val enabled = !_uiState.value.autoSpeak
        if (!enabled) stopSpeaking()
        _uiState.update { it.copy(autoSpeak = enabled) }
    }

    /** Bacakan / hentikan pesan di [index]. */
    fun toggleSpeak(index: Int) {
        val state = _uiState.value
        val message = state.messages.getOrNull(index) ?: return
        if (state.speakingIndex == index) { stopSpeaking(); return }
        speakText(message.content, index)
    }

    private fun speakText(text: String, index: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(speakingIndex = index) }
            val ok = voice.speak(text, Locale.forLanguageTag(_uiState.value.voiceLang))
            if (!ok) {
                _uiState.update {
                    it.copy(
                        speakingIndex = -1,
                        notice = "Suara untuk bahasa ini belum terpasang. Pasang di Pengaturan HP > Teks-ke-ucapan."
                    )
                }
            }
        }
    }

    fun stopSpeaking() {
        voice.stop()
        _uiState.update { it.copy(speakingIndex = -1) }
    }

    /** Buat file suara (WAV) dari balasan AI lalu simpan ke folder Download/LNConnect. */
    fun saveVoice(index: Int) {
        val message = _uiState.value.messages.getOrNull(index) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(notice = "Membuat file suara...") }
            val tmp = File(context.cacheDir, "ai_voice_${UUID.randomUUID()}.wav")
            val made = voice.synthesizeToFile(message.content, Locale.forLanguageTag(_uiState.value.voiceLang), tmp)
            if (!made || !tmp.exists() || tmp.length() == 0L) {
                tmp.delete()
                _uiState.update { it.copy(notice = "Gagal membuat suara. Pastikan suara bahasa ini terpasang di HP.") }
                return@launch
            }
            val saved = mediaHelper.saveFileToDownloads(tmp, "LNAI_suara_${System.currentTimeMillis()}.wav", "audio/wav")
            _uiState.update { it.copy(notice = if (saved) "Suara tersimpan di Download/LNConnect" else "Gagal menyimpan suara.") }
        }
    }

    // ---------- Gambar ----------
    fun saveImage(path: String) {
        viewModelScope.launch {
            val ok = mediaHelper.saveImageToGallery(path)
            _uiState.update { it.copy(notice = if (ok) "Gambar tersimpan di Galeri" else "Gagal menyimpan gambar.") }
        }
    }


    fun newConversation() {
        voice.stop()
        _uiState.update { LnAiUiState(voiceLang = it.voiceLang, autoSpeak = it.autoSpeak) }
    }
    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }
    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null) }
}
