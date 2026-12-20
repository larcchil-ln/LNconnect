package com.lnconnect.app.ui.screens.ai

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.data.api.AiCardDto
import com.lnconnect.app.push.AppForeground
import com.lnconnect.app.push.LnAiForegroundService
import com.lnconnect.app.push.LnAiNotifier
import com.lnconnect.app.data.api.AiModelDto
import com.lnconnect.app.data.api.AiPromptDto
import com.lnconnect.app.data.api.AiVoiceDto
import com.lnconnect.app.data.api.AiConversationDto
import com.lnconnect.app.data.api.AiMessageDto
import com.lnconnect.app.data.api.AiReplyDto
import com.lnconnect.app.data.repo.AiStreamEvent
import com.lnconnect.app.data.repo.AiStreamException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.DocTools
import com.lnconnect.app.data.media.AiFileBuilder
import com.lnconnect.app.data.media.AiFileKinds
import com.lnconnect.app.data.media.PdfTools
import com.lnconnect.app.data.repo.ProofreadHttpException
import com.lnconnect.app.data.repo.AiRepository
import com.lnconnect.app.data.repo.AuthRepository
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.util.Locale
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** Satu langkah kerja LN AI yang tampil seperti di Claude (mis. "Mencari cuaca di Batu"). */
data class LnAiStep(val id: String, val label: String, val detail: String? = null, val done: Boolean = false)

/** Pesan yang dibalas: [role] "user" atau "assistant", [text] potongan isi pesan. */
data class LnAiQuote(val role: String, val text: String)

private val streamWidgetFence = Regex("```ln-(widget|card)[\\s\\S]*?(```|\\z)", RegexOption.IGNORE_CASE)

/** Teks yang aman ditampilkan saat jawaban masih mengalir: kode animasi/kartu diganti penanda agar tidak muncul mentah. */
private val streamFileFence = Regex("""(`{3,})ln-file[^\r\n]*[\s\S]*?(\r?\n\1(?!`)|\z)""", RegexOption.IGNORE_CASE)

fun lnAiStreamingDisplay(text: String): String =
    text.replace(streamFileFence, "\n\n📄 _Menyiapkan file..._\n\n").replace(streamWidgetFence) { m ->
        if (m.groupValues[1].equals("card", ignoreCase = true)) "\n\n🃏 _Menyiapkan kartu..._\n\n"
        else "\n\n🎬 _Menyiapkan animasi interaktif..._\n\n"
    }.trim()

private val imageMarker = Regex("""\n?\[\[ln-img:([A-Za-z0-9._-]{8,80})\]\]\s*$""")

private fun AiMessageDto.toUiMessage(): LnAiMessage {
    // Penanda gambar di akhir isi pesan: dilepas dari teks, kuncinya dipakai untuk mengunduh gambarnya.
    val key = imageMarker.find(content)?.groupValues?.get(1)
    if (key != null) {
        val text = content.replace(imageMarker, "").let { if (role == "user") it.replace("🖼️ ", "").replace("🎨 ", "") else it }
        return copy(content = text).toUiMessage().copy(imageKey = key)
    }
    if (role == "user" && content.startsWith("↪ ")) {
        val nl = content.indexOf('\n')
        if (nl > 0) {
            val head = content.substring(2, nl)
            val who = head.substringBefore(": ", "")
            val text = head.substringAfter(": ", head)
            return LnAiMessage(role, content.substring(nl + 1), time = createdAt,
                quote = LnAiQuote(if (who == "LN AI") "assistant" else "user", text), serverTime = createdAt)
        }
    }
    return LnAiMessage(role, content, time = createdAt, serverTime = createdAt)
}

data class LnAiMessage(
    val role: String,
    val content: String,
    val imagePath: String? = null,
    val time: Long = System.currentTimeMillis(),
    /** Pesan yang dibalas (tampil sebagai kutipan di atas gelembung). */
    val quote: LnAiQuote? = null,
    /** Langkah kerja (mis. pencarian data) yang dilakukan sebelum menjawab; hanya untuk balasan baru. */
    val steps: List<LnAiStep> = emptyList(),
    /** Nama file asal & teks hasil koreksi (jika pesan ini hasil koreksi dokumen). */
    val docName: String? = null,
    val docText: String? = null,
    /** Kartu visual cuaca/berita dari data real-time (hanya untuk balasan baru, tidak disimpan di riwayat). */
    val cards: List<AiCardDto> = emptyList(),
    /** Waktu simpan di server (created_at); dipakai sebagai titik potong saat pesan diedit. Null = belum/tidak tersimpan. */
    val serverTime: Long? = null,
    /** Nama gambar di riwayat server; dipakai untuk mengunduh gambar saat percakapan dibuka kembali. */
    val imageKey: String? = null
)
/** Id suara khusus: pakai suara bawaan HP (tanpa ElevenLabs). */
const val DEVICE_VOICE_ID = "device"
val DeviceVoiceOption = AiVoiceDto(DEVICE_VOICE_ID, "Suara HP", "Suara bawaan perangkat, tanpa internet")
/** Daftar cadangan bila server lama belum punya /api/ai/voices. */
val DefaultAiVoices = listOf(AiVoiceDto("default", "Leo (bawaan)", "Suara utama LN AI"), DeviceVoiceOption)

/** Daftar cadangan bila server lama belum punya /api/ai/models. */
val DefaultAiModels = listOf(
    AiModelDto("auto", "Otomatis", "Server memilih yang tersedia", true),
    AiModelDto("gemini-flash", "Gemini Flash", "Cepat, paham gambar", true),
    AiModelDto("gemini-pro", "Gemini Pro", "Paling pintar, lebih lambat", true),
    AiModelDto("gpt-oss-120b", "GPT-OSS 120B", "Groq, sangat cepat", false),
    AiModelDto("glm-flash", "GLM 4.7 Flash", "Workers AI", false)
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
    /** Jika aktif, mengucapkan "Leo" membuka mode suara selama layar LN AI terbuka. */
    val wakeEnabled: Boolean = false,
    /** Jika aktif, pengguna bisa menyela AI yang sedang bicara cukup dengan berbicara (tanpa mengetuk orb). */
    val bargeInEnabled: Boolean = true,
    /** Indeks pesan yang sedang dibacakan, -1 jika tidak ada. */
    val speakingIndex: Int = -1,
    /** Sedang memuat percakapan tersimpan dari server. */
    val isRestoring: Boolean = false,
    /** Daftar riwayat percakapan untuk panel Riwayat. */
    val conversations: List<AiConversationDto> = emptyList(),
    val historyLoading: Boolean = false,
    /** Semua prompt yang pernah dikirim (lintas percakapan), terbaru dulu; dipakai tab "Semua prompt" di Riwayat. */
    val prompts: List<AiPromptDto> = emptyList(),
    /** PDF yang sedang dipelajari (mode belajar): nama file dan jumlah halaman. */
    val studyDocName: String? = null,
    val studyDocPages: Int = 0,
    /** Ringkasan file terlampir untuk label, mis. "12 halaman", "8 slide", "3 lembar" (kosong bila tidak ada). */
    val studyDocInfo: String = "",
    /** Langkah kerja yang sedang berjalan (pencarian data, dsb.) selama menunggu jawaban. */
    val steps: List<LnAiStep> = emptyList(),
    /** Jawaban yang sedang mengalir (belum final). */
    val streamingText: String = "",
    /** Kartu cuaca/berita yang sudah tiba sebelum jawaban selesai. */
    val streamingCards: List<AiCardDto> = emptyList(),
    /** Pesan yang akan dibalas pada pengiriman berikutnya. */
    val replyTarget: LnAiQuote? = null,
    /** Id model AI yang dipilih pengguna ("auto" = server memilih). Tersimpan lintas sesi. */
    val selectedModel: String = "auto",
    /** Model yang bisa dipilih (dari server; daftar bawaan bila server belum mendukung). */
    val models: List<AiModelDto> = DefaultAiModels,
    /** Pilihan suara Leo dan yang sedang dipakai ("default" = suara utama server, "device" = suara HP). */
    val voices: List<AiVoiceDto> = DefaultAiVoices,
    val selectedVoice: String = "default"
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

    init {
        // Selama LN AI bekerja, jaga proses tetap hidup agar jawaban selesai walau app di latar belakang.
        viewModelScope.launch {
            _uiState.map { it.isSending }.distinctUntilChanged().collect { sending ->
                if (sending) LnAiForegroundService.start(context) else LnAiForegroundService.stop(context)
            }
        }
    }

    /** Beri tahu lewat notifikasi bila jawaban selesai saat pengguna tidak sedang melihat app. */
    private fun notifyDoneIfBackground(preview: String) {
        if (AppForeground.isForeground) return
        LnAiNotifier.showDone(context, preview)
    }

    /** Mode suara Leo (mendengar -> LN AI -> dibacakan ElevenLabs -> mendengar lagi). */
    val voiceMode = LnAiVoiceMode(
        context = context,
        fallbackVoice = voice,
        repository = repository,
        languageTag = { _uiState.value.voiceLang },
        voiceId = { _uiState.value.selectedVoice },
        onSubmit = { text -> sendMessage(text, spoken = true) },
        onInterrupt = { if (_uiState.value.isSending) stopGenerating(silent = true) },
        bargeInEnabled = { _uiState.value.bargeInEnabled }
    )

    /** True saat mode suara terbuka tetapi dijeda (mis. lama tidak ada yang bicara): "Leo" bisa membangunkannya. */
    val voicePaused: StateFlow<Boolean> = voiceMode.state
        .map { it.active && it.phase == VoicePhase.Paused }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Pendengar kata panggil "Leo" (aktif hanya saat layar LN AI terbuka dan diizinkan pengguna). */
    private val wakeWord = LnAiWakeWord(
        context = context,
        languageTag = { _uiState.value.voiceLang },
        onWake = { rest ->
            stopSpeaking()
            voiceMode.onWake(rest)
        },
        onProblem = { message ->
            prefs.edit().putBoolean(KEY_WAKE_WORD, false).apply()
            _uiState.update { it.copy(wakeEnabled = false, notice = message) }
        }
    )
    /** Teks lengkap PDF yang sedang dipelajari; hanya potongan relevan yang dikirim ke server. */
    private var studyText: String? = null
    // Daftar isi zip (bila file terlampir berupa zip); dikirim bersama potongan yang relevan di tiap pertanyaan.
    private var studyIndex: String? = null

    init {
        // Buka kembali percakapan terakhir agar sesi tidak hilang saat keluar lalu masuk lagi.
        _uiState.update {
            it.copy(
                wakeEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
                bargeInEnabled = prefs.getBoolean(KEY_BARGE_IN, true),
                selectedModel = prefs.getString(KEY_MODEL, "auto") ?: "auto",
                selectedVoice = prefs.getString(KEY_VOICE, "default") ?: "default"
            )
        }
        loadModels()
        loadVoices()
        prefs.getString(KEY_LAST_CONVERSATION, null)?.let { openConversation(it) }
    }

    override fun onCleared() {
        LnAiForegroundService.stop(context)
        wakeWord.stop()
        voiceMode.release()
        voice.shutdown()
        super.onCleared()
    }

    /** Nama panggilan user untuk sapaan "Halo, oel!". */
    val firstName: kotlinx.coroutines.flow.Flow<String> = authRepository.currentUserFlow.map { user ->
        user?.displayName?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotBlank() }
            ?: user?.username?.takeIf { it.isNotBlank() }
            ?: "Teman"
    }

    /** Ambil daftar model dari server; bila model tersimpan sudah tidak tersedia, kembali ke Otomatis. */
    private fun loadModels() {
        viewModelScope.launch {
            val remote = repository.getModels()
            if (remote.isEmpty()) return@launch
            _uiState.update { st ->
                val still = remote.any { it.id == st.selectedModel }
                if (!still) prefs.edit().putString(KEY_MODEL, "auto").apply()
                st.copy(models = remote, selectedModel = if (still) st.selectedModel else "auto")
            }
        }
    }

    /** Ambil pilihan suara dari server (ditambah suara HP); bila suara tersimpan sudah tidak ada, kembali ke bawaan. */
    private fun loadVoices() {
        viewModelScope.launch {
            val remote = repository.getVoices()
            if (remote.isEmpty()) return@launch
            val all = remote + DeviceVoiceOption
            _uiState.update { st ->
                val still = all.any { it.id == st.selectedVoice }
                if (!still) prefs.edit().putString(KEY_VOICE, "default").apply()
                st.copy(voices = all, selectedVoice = if (still) st.selectedVoice else "default")
            }
        }
    }

    fun selectVoice(id: String) {
        prefs.edit().putString(KEY_VOICE, id).apply()
        _uiState.update { it.copy(selectedVoice = id) }
    }

    fun selectModel(id: String) {
        prefs.edit().putString(KEY_MODEL, id).apply()
        _uiState.update { it.copy(selectedModel = id) }
    }

    /** Daftar chat untuk pilihan tujuan tombol "Kirim ke chat". */
    val chats = chatRepository.activeChatsFlow

    fun sendMessage(rawMessage: String, imageUri: Uri? = null, spoken: Boolean = false) {
        val typed = rawMessage.trim()
        if (imageUri != null && typed.isNotEmpty()) {
            // 1) Kata kunci yang jelas -> langsung edit (tanpa menunggu jaringan).
            if (wantsImageEdit(typed)) { generateImage(typed, imageUri); return }
            // 2) Jelas pertanyaan ("ini siapa?", "jelaskan") -> langsung tanya jawab.
            // 3) Sisanya (bahasa sehari yang tak terduga) -> biarkan AI menilai maksudnya.
            if (!looksLikeQuestion(typed) && !_uiState.value.isSending) {
                _uiState.update { it.copy(isSending = true, error = null, progress = "Memahami permintaan...") }
                sendJob = viewModelScope.launch {
                    // Batas 4 detik: bila lambat/gagal, anggap tanya jawab (perilaku lama).
                    val intent = withTimeoutOrNull(4_000) { repository.classifyImageIntent(typed) }
                    ensureActive()
                    _uiState.update { it.copy(isSending = false, progress = null) }
                    if (intent == "edit") generateImage(typed, imageUri) else dispatchMessage(typed, imageUri, spoken)
                }
                return
            }
        }
        dispatchMessage(typed, imageUri, spoken)
    }

    private fun dispatchMessage(typed: String, imageUri: Uri?, spoken: Boolean) {
        val message = if (typed.isEmpty() && imageUri != null) "Jelaskan gambar ini." else typed
        val current = _uiState.value
        if (message.isEmpty() || current.isSending) return
        // File sudah terlampir dan pengguna minta dikoreksi -> jalankan koreksi dokumen, bukan tanya jawab.
        if (imageUri == null && studyText != null && studyIndex == null && wantsProofread(message)) {
            _uiState.update { it.copy(replyTarget = null) }
            proofreadAttached(message)
            return
        }
        // ID percakapan dibuat di sisi aplikasi supaya tetap konsisten walau permintaan dibatalkan.
        val conversationId = current.conversationId ?: UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LAST_CONVERSATION, conversationId).apply()
        val withoutImage = imageUri == null
        val studyName = current.studyDocName.takeIf { studyText != null }
        val shownMessage = if (studyName != null) "📄 $studyName\n$message" else message
        val quote = current.replyTarget
        deltaBuffer.setLength(0)
        _uiState.value = current.copy(
            messages = if (withoutImage) current.messages + LnAiMessage("user", shownMessage, quote = quote) else current.messages,
            conversationId = conversationId,
            isSending = true,
            error = null,
            progress = if (withoutImage) null else "Menyiapkan gambar...",
            steps = emptyList(), streamingText = "", streamingCards = emptyList(), replyTarget = null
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
                    st.copy(messages = st.messages + LnAiMessage("user", message, imagePath = prepared.first, quote = quote), progress = null)
                }
            }
            val docContext = studyName?.let {
                studyText?.let { full ->
                    withContext(Dispatchers.Default) {
                        val picked = PdfTools.selectRelevant(full, message)
                        // Beri tahu model bila yang dikirim hanya sebagian file, agar tidak mengklaim total/rata-rata seluruh file.
                        val body = if (picked.length < full.length) "(Catatan: ini hanya bagian file yang paling relevan dengan pertanyaan; file aslinya lebih panjang.)\n\n$picked" else picked
                        studyIndex?.let { idx -> "$idx\n\n$body" } ?: body
                    }
                }
            }
            val docNameSent = studyName?.takeIf { docContext != null }
            val imageMime = imageBase64?.let { "image/jpeg" }
            val replyDto = quote?.let { AiReplyDto(it.role, it.text) }

            // Jalur utama: streaming (langkah status + jawaban mengalir, tanpa timeout karena koneksi terus hidup).
            var received = false
            var streamError: Exception? = null
            try {
                repository.streamMessage(message, conversationId, imageBase64, imageMime, docNameSent, docContext, replyDto, voice = spoken, model = _uiState.value.selectedModel.takeIf { it != "auto" })
                    .collect { event -> received = true; handleStreamEvent(event) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                streamError = e
            }
            ensureActive() // dibatalkan lewat tombol Stop -> jangan tampilkan apa pun
            val failure = streamError ?: return@launch
            val canFallback = !received && (failure !is AiStreamException || failure.fallbackOk)
            if (canFallback) {
                // Cadangan: server lama / koneksi streaming gagal sebelum ada data -> coba cara biasa sekali.
                _uiState.update { it.copy(steps = listOf(LnAiStep("retry", "Koneksi lambat, mencoba lagi...", null, false))) }
                repository.sendMessage(message, conversationId, imageBase64, imageMime, docNameSent, docContext, replyDto, voice = spoken, model = _uiState.value.selectedModel.takeIf { it != "auto" })
                    .also { ensureActive() }
                    .onSuccess { response -> finishAnswer(response.answer, response.conversationId, response.cards, response.createdAt) }
                    .onFailure { error -> failSending(error.message) }
            } else {
                failSending(failure.message)
            }
        }
    }

    private fun handleStreamEvent(event: AiStreamEvent) {
        when (event) {
            is AiStreamEvent.Step -> { flushDelta(); _uiState.update { st ->
                val list = st.steps.toMutableList()
                val step = LnAiStep(event.id, event.label, event.detail, event.done)
                val i = list.indexOfFirst { it.id == event.id }
                if (i >= 0) list[i] = step else list.add(step)
                st.copy(steps = list)
            } }
            is AiStreamEvent.Cards -> { flushDelta(); _uiState.update { it.copy(streamingCards = it.streamingCards + event.cards) } }
            is AiStreamEvent.Delta -> {
                if (voiceMode.isOpen) voiceMode.onDelta(event.text)
                // Gabungkan potongan kecil agar tampilan tidak dihitung ulang puluhan kali per detik.
                deltaBuffer.append(event.text)
                if (SystemClock.uptimeMillis() - lastDeltaFlush >= 60L) flushDelta()
            }
            is AiStreamEvent.Done -> finishAnswer(event.answer, event.conversationId.ifBlank { null }, null, event.createdAt)
        }
    }

    private val deltaBuffer = StringBuilder()
    private var lastDeltaFlush = 0L

    private fun flushDelta() {
        if (deltaBuffer.isEmpty()) return
        val chunk = deltaBuffer.toString()
        deltaBuffer.setLength(0)
        lastDeltaFlush = SystemClock.uptimeMillis()
        _uiState.update { it.copy(streamingText = it.streamingText + chunk) }
    }

    /** Pasang jawaban final menggantikan teks yang sedang mengalir. [cards] null = pakai kartu yang sudah tiba lewat stream. */
    private fun finishAnswer(answer: String, conversationId: String?, cards: List<AiCardDto>?, serverTime: Long? = null) {
        deltaBuffer.setLength(0)
        _uiState.update { st ->
            val doneSteps = st.steps.filter { it.id != "retry" }.map { it.copy(done = true) }
            // Ringkasan langkah hanya berguna bila ada pencarian data; selain itu disembunyikan agar tidak ramai.
            val shownSteps = if (doneSteps.any { it.id == "search" }) doneSteps else emptyList()
            // Pesan pengguna di giliran ini disimpan server pada waktu [serverTime]; balasan AI +1 ms.
            val stamp = serverTime?.takeIf { it > 0 }
            val stamped = if (stamp != null) {
                val lastUser = st.messages.indexOfLast { it.role == "user" }
                if (lastUser >= 0) st.messages.toMutableList().also { it[lastUser] = it[lastUser].copy(serverTime = stamp) } else st.messages
            } else st.messages
            st.copy(
                messages = stamped + LnAiMessage("assistant", answer, cards = cards ?: st.streamingCards, steps = shownSteps, serverTime = stamp?.plus(1)),
                conversationId = conversationId ?: st.conversationId,
                isSending = false, error = null, progress = null,
                steps = emptyList(), streamingText = "", streamingCards = emptyList()
            )
        }
        if (voiceMode.isOpen) voiceMode.onAnswerDone(LnAiRich.plainText(answer))
        else if (_uiState.value.autoSpeak) speakText(LnAiRich.plainText(answer), _uiState.value.messages.lastIndex)
        notifyDoneIfBackground(LnAiRich.plainText(answer))
    }

    private fun failSending(message: String?) {
        if (voiceMode.isOpen) voiceMode.onTurnError(message)
        _uiState.update {
            it.copy(
                isSending = false, progress = null, steps = emptyList(), streamingText = "", streamingCards = emptyList(),
                error = message ?: "Tidak dapat menghubungi LN AI."
            )
        }
    }

    // ---------- Edit pesan yang sudah dikirim ----------
    /**
     * Ganti isi pesan pengguna ke-[index] lalu kirim ulang: pesan itu dan semua yang sesudahnya dibuang
     * (di layar dan di server, agar riwayat yang dibaca LN AI konsisten), lalu LN AI menjawab ulang.
     */
    fun editAndResend(index: Int, newText: String) {
        val st = _uiState.value
        if (st.isSending || st.isGeneratingImage) return
        val target = st.messages.getOrNull(index) ?: return
        if (target.role != "user" || target.imagePath != null) return
        val text = newText.trim()
        if (text.isEmpty()) return
        val convId = st.conversationId
        // Titik potong di server: waktu simpan pesan pertama (sejak pesan ini) yang sudah tercatat di sana.
        val cutAt = st.messages.drop(index).firstNotNullOfOrNull { it.serverTime }
        val previous = st.messages
        voice.stop()
        _uiState.update { it.copy(messages = previous.take(index), replyTarget = target.quote, speakingIndex = -1, error = null) }
        viewModelScope.launch {
            if (convId != null && cutAt != null) {
                val result = repository.truncateConversation(convId, cutAt)
                if (result.isFailure) {
                    _uiState.update { it.copy(messages = previous, replyTarget = null, notice = result.exceptionOrNull()?.message ?: "Gagal mengedit pesan.") }
                    return@launch
                }
            }
            sendMessage(text)
        }
    }

    // ---------- Balas pesan tertentu ----------
    fun setReplyTarget(index: Int) {
        val message = _uiState.value.messages.getOrNull(index) ?: return
        val text = LnAiRich.plainText(message.content).trim().ifBlank { if (message.imagePath != null) "🖼️ Gambar" else return }
        _uiState.update { it.copy(replyTarget = LnAiQuote(message.role, text.take(600))) }
    }

    fun clearReply() { _uiState.update { it.copy(replyTarget = null) } }

    /** Hentikan permintaan yang sedang berjalan (tombol Stop). Pesan yang sudah dikirim tetap tampil. */
    fun stopGenerating(silent: Boolean = false) {
        sendJob?.cancel()
        sendJob = null
        flushDelta()
        _uiState.update { st ->
            val partial = lnAiStreamingDisplay(st.streamingText)
            st.copy(
                messages = if (partial.isNotEmpty()) st.messages + LnAiMessage("assistant", partial, cards = st.streamingCards) else st.messages,
                isSending = false, isGeneratingImage = false, progress = null, notice = if (silent) null else "Dihentikan",
                steps = emptyList(), streamingText = "", streamingCards = emptyList()
            )
        }
    }

    // ---------- Riwayat & sesi ----------
    fun openConversation(id: String) {
        sendJob?.cancel(); sendJob = null
        voice.stop()
        studyText = null; studyIndex = null
        _uiState.update {
            it.copy(
                messages = emptyList(), conversationId = id, isRestoring = true, isSending = false,
                progress = null, error = null, speakingIndex = -1, studyDocName = null, studyDocPages = 0, studyDocInfo = "",
                steps = emptyList(), streamingText = "", streamingCards = emptyList(), replyTarget = null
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
                            messages = list.map { it.toUiMessage() }
                        )
                    }
                    hydrateImages(id)
                }
                .onFailure { _uiState.update { st -> st.copy(isRestoring = false) } }
        }
    }

    /** Unduh gambar riwayat satu per satu (tersimpan di cache HP, jadi buka berikutnya instan) lalu tampilkan di pesannya. */
    private fun hydrateImages(conversationId: String) {
        val pending = _uiState.value.messages.filter { it.imageKey != null && it.imagePath == null }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            val dir = File(context.cacheDir, "ai_images")
            for (msg in pending) {
                val key = msg.imageKey ?: continue
                val file = repository.downloadImage(key, File(dir, key)).getOrNull() ?: continue
                _uiState.update { st ->
                    if (st.conversationId != conversationId) st
                    else st.copy(messages = st.messages.map { if (it.imageKey == key && it.imagePath == null) it.copy(imagePath = file.absolutePath) else it })
                }
            }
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

    /** Muat semua prompt yang pernah dikirim (untuk tab "Semua prompt" di Riwayat). */
    fun loadPrompts() {
        viewModelScope.launch {
            repository.getPrompts()
                .onSuccess { list -> _uiState.update { it.copy(prompts = list) } }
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

    /** Buat gambar dari deskripsi, atau (bila [sourceUri] ada) EDIT foto tersebut sesuai prompt bebas dari pengguna. */
    fun generateImage(rawPrompt: String, sourceUri: Uri? = null) {
        val prompt = rawPrompt.trim()
        val current = _uiState.value
        if (prompt.length < 3 || current.isSending) return
        val editing = sourceUri != null
        // Gambar masuk riwayat percakapan yang sama (dibuat bila belum ada), jadi tidak hilang saat aplikasi ditutup.
        val conversationId = current.conversationId ?: UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LAST_CONVERSATION, conversationId).apply()
        _uiState.value = current.copy(
            // Mode edit: pesan pengguna ditambahkan setelah foto siap (supaya tampil bersama fotonya).
            messages = if (editing) current.messages else current.messages + LnAiMessage("user", prompt),
            conversationId = conversationId,
            isSending = true,
            isGeneratingImage = true,
            error = null,
            progress = if (editing) "Menyiapkan foto..." else null
        )
        sendJob = viewModelScope.launch {
            var sourceBase64: String? = null
            if (sourceUri != null) {
                val prepared = runCatching {
                    val media = mediaHelper.prepareCompressedImage(sourceUri, 1280, 85)
                    val b64 = withContext(Dispatchers.IO) { Base64.encodeToString(media.file.readBytes(), Base64.NO_WRAP) }
                    media.file.absolutePath to b64
                }.getOrElse {
                    ensureActive()
                    _uiState.update { st -> st.copy(isSending = false, isGeneratingImage = false, progress = null, error = it.message ?: "Gambar tidak dapat dibaca.") }
                    return@launch
                }
                sourceBase64 = prepared.second
                _uiState.update { st ->
                    st.copy(messages = st.messages + LnAiMessage("user", prompt, imagePath = prepared.first), progress = null)
                }
            }
            val imageResult = repository.generateImage(prompt, conversationId, sourceBase64, sourceBase64?.let { "image/jpeg" })
                .mapCatching { response ->
                    withContext(Dispatchers.IO) {
                        val bytes = Base64.decode(response.imageBase64, Base64.DEFAULT)
                        val dir = File(context.cacheDir, "ai_images").apply { mkdirs() }
                        // Dinamai sesuai kunci server supaya saat riwayat dibuka lagi file ini langsung dipakai.
                        File(dir, response.imageKey ?: "${UUID.randomUUID()}.jpg").also { it.writeBytes(bytes) }.absolutePath
                    }
                }
            ensureActive()
            imageResult
                .onSuccess { path ->
                    notifyDoneIfBackground(if (editing) "Hasil edit fotomu sudah jadi ✨" else "Gambarmu sudah jadi ✨")
                    _uiState.value = _uiState.value.copy(
                        messages = _uiState.value.messages + LnAiMessage("assistant", if (editing) "Ini hasil editnya ✨" else "Ini gambarnya ✨", imagePath = path),
                        isSending = false,
                        isGeneratingImage = false,
                        progress = null,
                        error = null
                    )
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isSending = false,
                        isGeneratingImage = false,
                        progress = null,
                        error = error.message ?: if (editing) "Tidak dapat mengedit gambar." else "Tidak dapat membuat gambar."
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

    /**
     * Lampirkan file apa saja (PDF, Word, Excel, PowerPoint, teks, CSV, dll). Teks dibaca di HP;
     * tiap pertanyaan hanya mengirim bagian yang relevan. [thenProofread] langsung menjalankan koreksi setelah file siap.
     */
    fun attachDocument(uri: Uri, thenProofread: Boolean = false) {
        val current = _uiState.value
        if (current.isSending) return
        val fileName = PdfTools.displayName(context, uri)
        _uiState.value = current.copy(isSending = true, error = null, progress = "Membaca file...")
        sendJob = viewModelScope.launch {
            val doc = withContext(Dispatchers.IO) { runCatching { DocTools.extract(context, uri, fileName) } }
                .getOrElse { err ->
                    ensureActive()
                    _uiState.update { st -> st.copy(isSending = false, progress = null, error = err.message ?: "File tidak dapat dibaca.") }
                    return@launch
                }
            ensureActive()
            studyText = doc.text
            studyIndex = doc.index.ifBlank { null }
            val label = if (doc.info.isNotEmpty()) " (${doc.info})" else ""
            _uiState.update { st ->
                st.copy(
                    isSending = false, progress = null, studyDocName = fileName, studyDocPages = 0, studyDocInfo = doc.info,
                    notice = if (doc.index.isNotBlank()) "Zip siap$label. Tanyakan isinya atau minta periksa/perbaiki kode, mis. \u201Ccek bug di MainActivity.kt\u201D." else "File siap$label. Tanyakan isinya, atau ketik \u201Ckoreksi\u201D untuk memperbaiki ejaan."
                )
            }
            if (thenProofread && doc.index.isBlank()) proofreadAttached("Tolong koreksi dokumen ini.")
        }
    }

    fun removeStudyPdf() {
        studyText = null; studyIndex = null
        _uiState.update { it.copy(studyDocName = null, studyDocPages = 0, studyDocInfo = "") }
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
            proofreadText(fileName, pdf.text, "${pdf.pageCount} halaman, ", "📄 $fileName\nTolong koreksi dokumen ini.")
        }
    }

    /** Koreksi file yang sudah terlampir (semua format), dipicu dari kalimat pengguna seperti "koreksi dokumen ini". */
    private fun proofreadAttached(userMessage: String) {
        val current = _uiState.value
        val full = studyText ?: return
        val fileName = current.studyDocName ?: "dokumen"
        _uiState.value = current.copy(
            messages = current.messages + LnAiMessage("user", "📄 $fileName\n$userMessage"),
            isSending = true, error = null, progress = "Menyiapkan koreksi..."
        )
        sendJob = viewModelScope.launch {
            val info = current.studyDocInfo
            proofreadText(fileName, full, if (info.isNotEmpty()) "$info, " else "", "📄 $fileName\n$userMessage")
        }
    }

    /** True bila teks yang menyertai foto meminta foto itu DIUBAH/DIGAMBAR ULANG (bukan ditanyakan isinya). */
    internal fun wantsImageEdit(message: String): Boolean = Companion.wantsImageEdit(message)
    private fun looksLikeQuestion(message: String): Boolean = Companion.looksLikeQuestion(message)

    private fun wantsProofread(message: String): Boolean {
        val m = message.lowercase()
        val verb = Regex("\\b(koreksi|proofread|periksa|perbaiki|cek)\\b").containsMatchIn(m)
        val target = Regex("\\b(ejaan|typo|salah ketik|tata bahasa|dokumen ini|file ini|naskah|tulisan)\\b").containsMatchIn(m)
        val bare = m.length <= 25 && Regex("^(tolong )?(koreksi|proofread)\\b").containsMatchIn(m)
        return (verb && target) || bare
    }

    /** Inti koreksi: potong per bagian, koreksi lewat server, lalu tampilkan ringkasan + hasil yang bisa disimpan sebagai PDF. */
    private suspend fun CoroutineScope.proofreadText(fileName: String, fullText: String, sizeLabel: String, userText: String) {
        var text = fullText
        var trimmed = false
        if (text.length > PdfTools.MAX_CHARS) {
            val cut = text.lastIndexOf("\n\n", PdfTools.MAX_CHARS).takeIf { it > 0 } ?: PdfTools.MAX_CHARS
            text = text.substring(0, cut); trimmed = true
        }
        val chunks = PdfTools.chunk(text)
        val out = StringBuilder()
        var changed = 0; var skipped = 0; var failed = 0; var limitHit = false

        // Koreksi beberapa bagian sekaligus (paralel) supaya dokumen panjang jauh lebih cepat selesai.
        val results = arrayOfNulls<Result<com.lnconnect.app.data.api.AiProofreadResponse>>(chunks.size)
        for (batch in chunks.indices.chunked(PROOFREAD_PARALLEL)) {
            if (limitHit) break
            _uiState.value = _uiState.value.copy(
                progress = "Mengoreksi bagian ${batch.first() + 1}-${batch.last() + 1} dari ${chunks.size}..."
            )
            val jobs = batch.map { idx ->
                async {
                    var r = repository.proofread(chunks[idx])
                    val e = r.exceptionOrNull()
                    if (e != null && !(e is ProofreadHttpException && e.code == 429)) r = repository.proofread(chunks[idx]) // coba ulang sekali
                    idx to r
                }
            }
            jobs.awaitAll().forEach { (idx, r) -> results[idx] = r }
            ensureActive()
            if (batch.any { (results[it]?.exceptionOrNull() as? ProofreadHttpException)?.code == 429 }) limitHit = true
        }

        for ((i, chunk) in chunks.withIndex()) {
            if (out.isNotEmpty()) out.append("\n\n")
            val result = results[i]
            if (result == null) { out.append(chunk); continue } // belum diproses (batas pemakaian tercapai)
            val response = result.getOrNull()
            val error = result.exceptionOrNull()
            when {
                response != null -> {
                    out.append(response.corrected)
                    if (response.skipped) skipped++ else if (response.corrected.trim() != chunk.trim()) changed++
                }
                error is ProofreadHttpException && error.code == 429 -> {
                    out.append(chunk)
                    if (i == 0) { failProofread(error.message ?: "Batas pemakaian tercapai."); return }
                }
                else -> { failed++; out.append(chunk) }
            }
        }
        if (failed == chunks.size) { failProofread("Koreksi gagal. Periksa koneksi lalu coba lagi."); return }

        val summary = buildString {
            append("Koreksi selesai ✨\n")
            append("• ${sizeLabel}${chunks.size} bagian\n")
            append("• $changed bagian diperbaiki")
            if (skipped > 0) append("\n• $skipped bagian dilewati karena hasil AI tidak meyakinkan (dibiarkan seperti asli)")
            if (failed > 0) append("\n• $failed bagian gagal diproses (dibiarkan seperti asli)")
            if (limitHit) append("\n• Batas pemakaian tercapai, sisa dokumen belum dikoreksi")
            if (trimmed) append("\n• Dokumen terlalu panjang, hanya sebagian awal yang diproses")
        }
        val corrected = out.toString().trim()
        // Hasil koreksi ikut masuk riwayat (teksnya; tombol simpan PDF hanya ada di sesi ini).
        val conversationId = _uiState.value.conversationId ?: UUID.randomUUID().toString()
        prefs.edit().putString(KEY_LAST_CONVERSATION, conversationId).apply()
        _uiState.value = _uiState.value.copy(
            messages = _uiState.value.messages + LnAiMessage(
                "assistant", summary, docName = fileName, docText = corrected
            ),
            conversationId = conversationId,
            isSending = false, progress = null, error = null
        )
        viewModelScope.launch { repository.appendTurn(conversationId, userText, "$summary\n\n$corrected") }
    }

    /** Simpan teks sebagai PDF baru ke [uri] pilihan user. [markdown] true untuk jawaban AI (judul, tebal, daftar dirapikan). */
    fun savePdf(uri: Uri, title: String, text: String, markdown: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri) ?: error("Tidak bisa menulis file.")
                    out.use { PdfTools.writePdf(it, title, text, markdown) }
                }
            }.onSuccess {
                _uiState.value = _uiState.value.copy(notice = if (markdown) "PDF tersimpan" else "PDF hasil koreksi tersimpan")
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

    /** Nyalakan/matikan menyela AI dengan suara (matikan bila speaker HP membuat AI terpotong sendiri). */
    fun toggleBargeIn() {
        val enabled = !_uiState.value.bargeInEnabled
        prefs.edit().putBoolean(KEY_BARGE_IN, enabled).apply()
        _uiState.update { it.copy(bargeInEnabled = enabled) }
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

    /** Buka mode suara layar penuh. Izin mikrofon harus sudah diberikan oleh pemanggil. */
    fun startVoiceMode() {
        stopSpeaking()
        voiceMode.start()
    }

    fun stopVoiceMode() = voiceMode.stop()

    /** Nyalakan/matikan panggilan "Leo". Izin mikrofon harus sudah diberikan saat menyalakan. */
    fun setWakeWordEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WAKE_WORD, enabled).apply()
        _uiState.update { it.copy(wakeEnabled = enabled) }
        if (!enabled) wakeWord.stop()
    }

    /** Mulai mendengar "Leo" (dipanggil layar saat kondisinya cocok). */
    fun startWakeWord() {
        if (_uiState.value.wakeEnabled) {
            wakeWord.start()
            voiceMode.prefetchPhrases() // siapkan suara sapaan agar "Iya?" bisa langsung diputar saat dipanggil
        }
    }

    fun stopWakeWord() = wakeWord.stop()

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
    /** Bagikan gambar lewat lembar Bagikan Android (WhatsApp, Drive, Gmail, dll). */
    fun shareImageExternal(path: String) {
        val file = File(path)
        if (!file.exists()) {
            _uiState.update { it.copy(notice = "Gambar tidak ditemukan.") }
            return
        }
        val mime = when (file.extension.lowercase()) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
        if (!mediaHelper.shareFiles(listOf(file), listOf(mime))) {
            _uiState.update { it.copy(notice = "Tidak bisa membagikan gambar.") }
        }
    }

    /** Bagikan hasil koreksi dokumen sebagai file PDF. */
    fun shareDocumentPdf(title: String, text: String) {
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "ai_share").apply { mkdirs() }
                    val safe = title.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "dokumen" }.take(60)
                    File(dir, "${safe}_dikoreksi.pdf").also { f -> f.outputStream().use { PdfTools.writePdf(it, title, text) } }
                }
            }.getOrNull()
            val ok = file != null && mediaHelper.shareFiles(listOf(file), listOf("application/pdf"))
            if (!ok) _uiState.update { it.copy(notice = "Tidak bisa membagikan PDF.") }
        }
    }

    /** Bagikan jawaban AI (markdown) sebagai file PDF lewat lembar Bagikan Android (WhatsApp, Drive, dll). */
    fun shareAnswerPdf(title: String, markdown: String) {
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "ai_share").apply { mkdirs() }
                    File(dir, "${PdfTools.safeFileName(title)}.pdf").also { f -> f.outputStream().use { PdfTools.writePdf(it, title, markdown, markdown = true) } }
                }
            }.getOrNull()
            val ok = file != null && mediaHelper.shareFiles(listOf(file), listOf("application/pdf"))
            if (!ok) _uiState.update { it.copy(notice = "Tidak bisa membagikan PDF.") }
        }
    }

    /** Simpan file buatan LN AI (PDF, Word, Excel, PowerPoint, teks/kode) ke [uri] pilihan user. */
    fun saveGeneratedFile(uri: Uri, rawName: String, content: String) {
        val name = AiFileKinds.sanitize(rawName)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = AiFileBuilder.build(name, content)
                    val out = context.contentResolver.openOutputStream(uri) ?: error("Tidak bisa menulis file.")
                    out.use { it.write(bytes) }
                }
            }.onSuccess {
                _uiState.update { it.copy(notice = "File tersimpan") }
            }.onFailure { error ->
                _uiState.update { it.copy(notice = error.message ?: "Gagal menyimpan file.") }
            }
        }
    }

    /** Bagikan file buatan LN AI lewat lembar Bagikan Android (WhatsApp, Drive, email, dll). */
    fun shareGeneratedFile(rawName: String, content: String) {
        val name = AiFileKinds.sanitize(rawName)
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "ai_share").apply { mkdirs() }
                    File(dir, name).also { f -> f.writeBytes(AiFileBuilder.build(name, content)) }
                }
            }.getOrNull()
            val ok = file != null && mediaHelper.shareFiles(listOf(file), listOf(AiFileKinds.mime(name)))
            if (!ok) _uiState.update { it.copy(notice = "Tidak bisa membagikan file.") }
        }
    }

    /** Bagikan teks jawaban lewat lembar Bagikan Android. */
    fun shareText(text: String) {
        if (text.isBlank()) return
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(
                android.content.Intent.createChooser(send, "Bagikan jawaban").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { _uiState.update { st -> st.copy(notice = "Tidak bisa membagikan teks.") } }
    }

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
        studyText = null; studyIndex = null
        _uiState.update {
            LnAiUiState(
                voiceLang = it.voiceLang, autoSpeak = it.autoSpeak, wakeEnabled = it.wakeEnabled, bargeInEnabled = it.bargeInEnabled,
                conversations = it.conversations, prompts = it.prompts, selectedModel = it.selectedModel, models = it.models
            )
        }
    }
    fun clearError() { _uiState.value = _uiState.value.copy(error = null) }
    fun clearNotice() { _uiState.value = _uiState.value.copy(notice = null) }

    private companion object {
        /** Pesan yang jelas bertanya tentang isi foto: tak perlu bertanya ke AI untuk menebak maksudnya. */
        fun looksLikeQuestion(message: String): Boolean =
            Regex("\\?|\\b(jelaskan|jelasin|apa|siapa|berapa|kenapa|mengapa|bagaimana|gimana|baca|terjemahkan|ringkas|deskripsikan|describe|explain|what|who|why|how|translate|read|soal|rangkum)\\b")
                .containsMatchIn(message.lowercase())

        /** Bahasa gaul seperti "editin", "ubahin", "jadiin" ikut dikenali lewat akhiran \\w*. */
        fun wantsImageEdit(message: String): Boolean {
            val m = message.lowercase().trim()
            if (m.length < 5) return false
            // Pertanyaan tentang isi foto -> tanya jawab biasa.
            if (Regex("\\b(jelaskan|jelasin|apa|siapa|berapa|kenapa|mengapa|bagaimana|gimana|baca|terjemahkan|ringkas|deskripsikan|describe|explain|what|who|why|how|translate|read|soal|rangkum)\\b").containsMatchIn(m)) return false
            val filler = "(?:tolong\\s+|please\\s+|coba\\s+|bisa\\s+|bisakah\\s+|minta\\s+|dong\\s+|yuk\\s+)*"
            val strongVerb = Regex("^" + filler + "(jadikan|jadiin|ubah|ubahlah|ubahin|edit|editin|editkan|ganti|gantiin|hapus|hapusin|hilangkan|hilangin|tambah|tambahin|tambahkan|percantik|perindah|warnai|warnain|make|turn|change|remove|erase|add|convert|transform|retouch|cartoonize)\\w*\\b").containsMatchIn(m)
            val makeVerb = Regex("^" + filler + "(buat|buatkan|bikin|bikinkan|bikinin|gambar|gambarkan)\\b").containsMatchIn(m)
            val styleWord = Regex("\\b(karikatur|kartun|cartoon|anime|sketsa|sketch|lukisan|ilustrasi|pixel|poster|3d|chibi|manga|watercolor|cat air|pensil|komik|caricature)\\b").containsMatchIn(m)
            val transformWord = Regex("\\b(menjadi|jadi|versi|gaya|style|seperti|into|as a)\\b").containsMatchIn(m)
            val imageWord = Regex("\\b(gambar|foto|image|picture|photo)\\b").containsMatchIn(m)
            // "biar jadi kartun" + foto terlampir sudah jelas maksudnya, walau tanpa kata kerja di depan.
            return strongVerb || (styleWord && transformWord) || (makeVerb && (styleWord || (transformWord && imageWord)))
        }

        const val KEY_LAST_CONVERSATION = "last_conversation_id"
        const val KEY_WAKE_WORD = "wake_word_enabled"
        const val KEY_BARGE_IN = "voice_barge_in_enabled"
        const val KEY_MODEL = "selected_model"
        const val KEY_VOICE = "selected_voice"
        /** Jumlah bagian dokumen yang dikoreksi bersamaan. */
        const val PROOFREAD_PARALLEL = 3
    }
}
