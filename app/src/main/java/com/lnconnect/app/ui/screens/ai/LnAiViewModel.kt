package com.lnconnect.app.ui.screens.ai

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.api.AiCardDto
import com.lnconnect.app.data.api.AiConversationDto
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
    val docText: String? = null,
    /** Kartu visual cuaca/berita dari data real-time (hanya untuk balasan baru, tidak disimpan di riwayat). */
    val cards: List<AiCardDto> = emptyList()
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
    val speakingIndex: Int = -1,
    /** Sedang memuat percakapan tersimpan dari server. */
    val isRestoring: Boolean = false,
    /** Daftar riwayat percakapan untuk panel Riwayat. */
    val conversations: List<AiConversationDto> = emptyList(),
    val historyLoading: Boolean = false,
    /** PDF yang sedang dipelajari (mode belajar): nama file dan jumlah halaman. */
    val studyDocName: String? = null,
    val studyDocPages: Int = 0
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
    private val prefs = context.getSharedPreferences("ln_ai", Context.MODE_PRIVATE)
    private var sendJob: Job? = null
    /** Teks lengkap PDF yang sedang dipelajari; hanya potongan relevan yang dikirim ke server. */
    private var studyText: String? = null

    init {
        // Buka kembali percakapan terakhir agar sesi tidak hilang saat keluar lalu masuk lagi.
        prefs.getString(KEY_LAST_CONVERSATION, null)?.let { openConversation(it) }
    }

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

    fun sendMessage(rawMessage: String, imageUri: Uri? = null) {
        val typed = rawMessage.trim()
        val message = if (typed.isEmpty() && imageUri != null) "Jelaskan gambar ini." else typed
        val current = _uiState.value
        if (message.isEmpty() || current.isSending) return
        // ID percakapan dibuat di sisi aplikasi supaya tetap konsisten walau permintaan dibatalkan.
        val conversationId = current.conversationId ?: UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LAST_CONVERSATION, conversationId).apply()
        val withoutImage = imageUri == null
        val studyName = current.studyDocName.takeIf { studyText != null }
        val shownMessage = if (studyName != null) "📄 $studyName\n$message" else message
        _uiState.value = current.copy(
            messages = if (withoutImage) current.messages + LnAiMessage("user", shownMessage) else current.messages,
            conversationId = conversationId,
            isSending = true,
            error = null,
            progress = if (withoutImage) null else "Menyiapkan gambar..."
        )
        sendJob = viewModelScope.launch {
            var imageBase64: String? = null
            if (imageUri != null) {
                val prepared = runCatching {
                    val media = mediaHelper.prepareCompressedImage(imageUri, 1280, 80)
                    val b64 = withContext(Dispatchers.IO) { Base64.encodeToString(media.file.readBytes(), Base64.NO_WRAP) }
                    media.file.absolutePath to b64
                }.getOrElse {
                    ensureActive()
                    _uiState.update { st -> st.copy(isSending = false, progress = null, error = it.message ?: "Gambar tidak dapat dibaca.") }
                    return@launch
                }
                imageBase64 = prepared.second
                _uiState.update { st ->
                    st.copy(messages = st.messages + LnAiMessage("user", message, imagePath = prepared.first), progress = null)
                }
            }
            val docContext = studyName?.let {
                studyText?.let { full -> withContext(Dispatchers.Default) { PdfTools.selectRelevant(full, message) } }
            }
            val result = repository.sendMessage(
                message, conversationId, imageBase64, imageBase64?.let { "image/jpeg" },
                docName = studyName?.takeIf { docContext != null }, docContext = docContext
            )
            ensureActive() // dibatalkan lewat tombol Stop -> jangan tampilkan apa pun
            result
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", response.answer, cards = response.cards),
                        conversationId = response.conversationId,
                        isSending = false,
                        error = null
                    )
                    if (_uiState.value.autoSpeak) speakText(LnAiRich.plainText(response.answer), _uiState.value.messages.lastIndex)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(isSending = false, error = error.message ?: "Tidak dapat menghubungi LN AI.")
                }
        }
    }

    /** Hentikan permintaan yang sedang berjalan (tombol Stop). Pesan yang sudah dikirim tetap tampil. */
    fun stopGenerating() {
        sendJob?.cancel()
        sendJob = null
        _uiState.update { it.copy(isSending = false, isGeneratingImage = false, progress = null, notice = "Dihentikan") }
    }

    // ---------- Riwayat & sesi ----------
    fun openConversation(id: String) {
        sendJob?.cancel(); sendJob = null
        voice.stop()
        studyText = null
        _uiState.update {
            it.copy(
                messages = emptyList(), conversationId = id, isRestoring = true, isSending = false,
                progress = null, error = null, speakingIndex = -1, studyDocName = null, studyDocPages = 0
            )
        }
        prefs.edit().putString(KEY_LAST_CONVERSATION, id).apply()
        viewModelScope.launch {
            repository.getMessages(id)
                .onSuccess { list ->
                    _uiState.update { st ->
                        if (st.conversationId != id) st
                        else st.copy(
                            isRestoring = false,
                            messages = list.map { LnAiMessage(it.role, it.content, time = it.createdAt) }
                        )
                    }
                }
                .onFailure { _uiState.update { st -> st.copy(isRestoring = false) } }
        }
    }

    fun loadConversations() {
        _uiState.update { it.copy(historyLoading = true) }
        viewModelScope.launch {
            repository.getConversations()
                .onSuccess { list -> _uiState.update { it.copy(conversations = list, historyLoading = false) } }
                .onFailure { err -> _uiState.update { it.copy(historyLoading = false, notice = err.message ?: "Gagal memuat riwayat.") } }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
                .onSuccess {
                    val wasCurrent = _uiState.value.conversationId == id
                    _uiState.update { st -> st.copy(conversations = st.conversations.filterNot { it.id == id }) }
                    if (wasCurrent) newConversation()
                }
                .onFailure { err -> _uiState.update { it.copy(notice = err.message ?: "Gagal menghapus percakapan.") } }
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
        sendJob = viewModelScope.launch {
            val imageResult = repository.generateImage(prompt)
                .mapCatching { response ->
                    withContext(Dispatchers.IO) {
                        val bytes = Base64.decode(response.imageBase64, Base64.DEFAULT)
                        val dir = File(context.cacheDir, "ai_images").apply { mkdirs() }
                        File(dir, "${UUID.randomUUID()}.jpg").also { it.writeBytes(bytes) }.absolutePath
                    }
                }
            ensureActive()
            imageResult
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

    /** Lampirkan PDF untuk dipelajari. Teks dibaca di HP; tiap pertanyaan hanya mengirim bagian yang relevan. */
    fun attachStudyPdf(uri: Uri) {
        val current = _uiState.value
        if (current.isSending) return
        val fileName = PdfTools.displayName(context, uri)
        _uiState.value = current.copy(isSending = true, error = null, progress = "Membaca PDF...")
        sendJob = viewModelScope.launch {
            val pdf = withContext(Dispatchers.IO) { runCatching { PdfTools.extractForStudy(context, uri) } }
                .getOrElse { err ->
                    ensureActive()
                    _uiState.update { st -> st.copy(isSending = false, progress = null, error = err.message ?: "PDF tidak dapat dibaca.") }
                    return@launch
                }
            ensureActive()
            studyText = pdf.text
            _uiState.update { st ->
                st.copy(
                    isSending = false, progress = null, studyDocName = fileName, studyDocPages = pdf.pageCount,
                    notice = "PDF siap (${pdf.pageCount} halaman). Tanyakan bagian yang ingin dipelajari."
                )
            }
        }
    }

    fun removeStudyPdf() {
        studyText = null
        _uiState.update { it.copy(studyDocName = null, studyDocPages = 0) }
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
        sendJob = viewModelScope.launch {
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
                ensureActive()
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
        speakText(LnAiRich.plainText(message.content), index)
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
            val made = voice.synthesizeToFile(LnAiRich.plainText(message.content), Locale.forLanguageTag(_uiState.value.voiceLang), tmp)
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
        sendJob?.cancel(); sendJob = null
        voice.stop()
        prefs.edit().remove(KEY_LAST_CONVERSATION).apply()
        studyText = null
        _uiState.update { LnAiUiState(voiceLang = it.voiceLang, autoSpeak = it.autoSpeak, conversations = it.conversations) }
    }
    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }
    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null) }

    private companion object {
        const val KEY_LAST_CONVERSATION = "last_conversation_id"
    }
}
