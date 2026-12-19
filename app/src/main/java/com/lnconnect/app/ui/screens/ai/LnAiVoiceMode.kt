package com.lnconnect.app.ui.screens.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.lnconnect.app.data.repo.AiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.sin
import kotlin.math.sqrt

/** Fase percakapan suara dengan Leo. */
enum class VoicePhase { Idle, Listening, Thinking, Speaking, Paused, Error }

data class VoiceModeState(
    val active: Boolean = false,
    val phase: VoicePhase = VoicePhase.Idle,
    /** Ucapan pengguna (sementara maupun final) untuk teks di layar. */
    val userText: String = "",
    /** Teks jawaban AI yang sedang diucapkan (subtitle). */
    val aiText: String = "",
    /** Pesan kesalahan untuk fase [VoicePhase.Error]. */
    val message: String? = null,
    /** Catatan kecil bila suara ElevenLabs gagal dan suara bawaan HP dipakai sebagai cadangan. */
    val voiceNote: String? = null
)

/**
 * Mode suara layar penuh: mendengar -> kirim ke LN AI -> jawaban dibacakan dengan suara ElevenLabs
 * (per kalimat, mulai sebelum jawaban selesai ditulis) -> otomatis mendengar lagi.
 *
 * Semua pemanggilan publik dilakukan dari main thread. Jawaban LN AI datang dari [LnAiViewModel]
 * lewat [onDelta], [onAnswerDone], dan [onTurnError]; ucapan pengguna dikirim lewat [onSubmit].
 */
class LnAiVoiceMode(
    private val context: Context,
    private val fallbackVoice: LnAiVoice,
    private val repository: AiRepository,
    private val languageTag: () -> String,
    /** Id suara Leo yang dipilih ("default", id dari server, atau "device" = suara bawaan HP). */
    private val voiceId: () -> String = { "default" },
    private val onSubmit: (String) -> Unit,
    private val onInterrupt: () -> Unit,
    /** Apakah pengguna boleh menyela AI dengan suara (tanpa mengetuk orb). */
    private val bargeInEnabled: () -> Boolean = { true }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoiceModeState())
    val state: StateFlow<VoiceModeState> = _state.asStateFlow()

    /** Tinggi suara 0..1 (mikrofon saat mendengar, keluaran saat bicara) untuk animasi orb. */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    val isOpen: Boolean get() = _state.value.active

    /** Hanya berubah saat mode suara dibuka/ditutup (aman dikoleksi layar besar tanpa recompose tiap kata). */
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()
    private val phase: VoicePhase get() = _state.value.phase

    // ---------- Pengenalan suara ----------
    private var recognizer: SpeechRecognizer? = null
    private var recognizerGen = 0
    private var silentRounds = 0
    private var retryCount = 0

    // ---------- Satu giliran jawaban ----------
    private var turnScope: CoroutineScope? = null
    private var turnQueue: Channel<Pair<String, Deferred<File?>>>? = null
    private var turnId = 0
    private var turnGotText = false
    private var turnAnswered = false
    private val chunker = LnAiSentenceChunker()
    private val caption = StringBuilder()
    private val fetchGate = Semaphore(2)
    private var ttsFailures = 0
    private var lastVoiceSeen: String? = null
    private var elevenDown = false

    @Volatile private var lastVizSignalNs = 0L

    // ---------- Respons cepat: sapaan saat dipanggil & kalimat pengisi saat berpikir ----------
    private var lastAck: String? = null
    private var lastFiller: String? = null
    private var phrasesPrefetchedFor: String? = null
    /** Giliran ini hanya sapaan singkat: mikrofon dibuka lagi lebih cepat dan tidak perlu mendengar sela. */
    private var turnQuick = false

    // ---------- Menyela dengan suara ----------
    /** True bila pengenal suara sedang aktif di tengah AI bicara (bukan untuk perintah biasa). */
    private var bargeMode = false
    private var bargeBlocked = false
    private var bargeRetries = 0
    /** Kata-kata yang baru diucapkan AI/HP; dipakai untuk membedakan gema suara AI dari suara pengguna. */
    private val echoTokens = HashSet<String>()

    // ================= Kontrol dari UI =================

    fun start(initialText: String = "", acknowledge: Boolean = false) {
        if (isOpen) return
        silentRounds = 0
        retryCount = 0
        ttsFailures = 0
        elevenDown = false
        bargeBlocked = false
        _state.value = VoiceModeState(active = true, phase = VoicePhase.Idle)
        _open.value = true
        prefetchPhrases()
        when {
            initialText.isNotBlank() -> submit(initialText.trim())
            acknowledge -> acknowledge()
            else -> startListening()
        }
    }

    /**
     * Dipanggil saat kata panggil "Leo" terdengar. Membuka mode suara bila tertutup, atau melanjutkan
     * mode suara yang sedang dijeda. Sisa perintah ([text]) langsung dikirim bila ada.
     */
    fun onWake(text: String) {
        when {
            !isOpen -> start(text, acknowledge = true)
            phase == VoicePhase.Paused || phase == VoicePhase.Idle ->
                if (text.isNotBlank()) submit(text.trim()) else acknowledge()
            else -> Unit
        }
    }

    fun stop() {
        if (!isOpen) return
        cancelTurn()
        destroyRecognizer()
        onInterrupt()
        _level.value = 0f
        _state.value = VoiceModeState()
        _open.value = false
    }

    fun release() {
        stop()
        scope.cancel()
    }

    /** Ketuk orb: sela AI yang sedang berpikir/bicara, atau lanjutkan mendengar bila sedang jeda/error. */
    fun onOrbTap() {
        when (phase) {
            VoicePhase.Speaking, VoicePhase.Thinking -> interrupt()
            VoicePhase.Paused, VoicePhase.Idle, VoicePhase.Error -> resumeListening()
            VoicePhase.Listening -> Unit
        }
    }

    /** Tombol mikrofon: jeda/lanjutkan. */
    fun toggleMic() {
        when (phase) {
            VoicePhase.Listening -> pauseListening()
            VoicePhase.Speaking, VoicePhase.Thinking -> interrupt()
            else -> resumeListening()
        }
    }

    private fun interrupt() {
        if (!isOpen) return
        cancelTurn()
        onInterrupt()
        silentRounds = 0
        startListening()
    }

    private fun resumeListening() {
        if (!isOpen) return
        silentRounds = 0
        retryCount = 0
        startListening()
    }

    private fun pauseListening() {
        destroyRecognizer()
        _level.value = 0f
        _state.update { it.copy(phase = VoicePhase.Paused, userText = "", message = null) }
    }

    // ================= Dari LnAiViewModel =================

    fun onDelta(text: String) {
        if (!isOpen || turnQueue == null) return
        turnGotText = true
        turnAnswered = true
        caption.append(text)
        _state.update { it.copy(aiText = captionText()) }
        chunker.push(text).forEach { enqueue(it) }
    }

    fun onAnswerDone(answer: String) {
        val queue = turnQueue ?: return
        turnAnswered = true
        if (!turnGotText) {
            // Jalur cadangan tanpa streaming: ucapkan jawaban utuh.
            caption.append(answer)
            _state.update { it.copy(aiText = captionText()) }
            chunker.push(answer).forEach { enqueue(it) }
        }
        chunker.finish().forEach { enqueue(it) }
        // Antrean ditutup: setelah kalimat terakhir selesai diputar, pemutar memanggil onTurnFinished().
        queue.close()
    }

    fun onTurnError(message: String?) {
        if (!isOpen) return
        cancelTurn()
        fail(message ?: "Tidak dapat menghubungi LN AI.")
    }

    // ================= Mendengar =================

    private fun startListening() = beginRecognizer(barge = false)

    /**
     * Membuka pengenal suara. [barge] = true berarti mendengarkan di tengah AI bicara (untuk disela):
     * fase tetap "Berbicara" sampai terdengar ucapan pengguna yang bukan gema suara AI.
     */
    private fun beginRecognizer(barge: Boolean) {
        if (!isOpen) return
        if (!barge) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                fail("Izin mikrofon diperlukan untuk mode suara.")
                return
            }
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                fail("Pengenalan suara tidak tersedia di HP ini. Pastikan aplikasi Google terpasang dan aktif.")
                return
            }
        }
        destroyRecognizer()
        bargeMode = barge
        val gen = ++recognizerGen
        val r = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            recognizerProblem("Pengenalan suara gagal dimulai.")
            return
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (gen != recognizerGen) return
                retryCount = 0
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (gen != recognizerGen || bargeMode || phase != VoicePhase.Listening) return
                val target = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                val cur = _level.value
                _level.value = if (target > cur) cur + (target - cur) * 0.6f else cur + (target - cur) * 0.2f
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                if (gen != recognizerGen || bargeMode) return
                _level.value = 0f
            }

            override fun onError(error: Int) {
                if (gen != recognizerGen) return
                if (bargeMode) handleBargeError(error) else handleRecognizerError(error)
            }

            override fun onResults(results: Bundle?) {
                if (gen != recognizerGen) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                when {
                    bargeMode -> handleBargeResult(text)
                    text.isEmpty() -> handleSilence()
                    else -> submit(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (gen != recognizerGen) return
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                if (bargeMode) handleBargePartial(text)
                else if (text.isNotEmpty()) _state.update { it.copy(userText = text) }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer = r
        if (!barge) _state.update { it.copy(phase = VoicePhase.Listening, userText = "", message = null) }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            recognizerProblem("Pengenalan suara gagal dimulai.")
        }
    }

    /** Masalah pengenal suara: saat menyela cukup matikan fitur sela untuk giliran ini, bukan seluruh mode suara. */
    private fun recognizerProblem(message: String) {
        if (bargeMode) giveUpBarge() else fail(message)
    }

    private fun destroyRecognizer() {
        val old = recognizer
        recognizer = null
        bargeMode = false
        recognizerGen++
        if (old != null) scope.launch { runCatching { old.cancel() }; runCatching { old.destroy() } }
    }

    private fun handleSilence() {
        silentRounds++
        _level.value = 0f
        if (silentRounds >= 3) {
            // Tidak ada yang bicara beberapa kali berturut-turut: berhenti mendengar agar hemat baterai.
            destroyRecognizer()
            _state.update { it.copy(phase = VoicePhase.Paused, userText = "", message = null) }
        } else {
            retryListeningSoon(200)
        }
    }

    private fun retryListeningSoon(delayMs: Long) {
        scope.launch {
            delay(delayMs)
            if (isOpen && phase == VoicePhase.Listening) startListening()
        }
    }

    private fun handleRecognizerError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> handleSilence()
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                retryCount++
                if (retryCount > 3) fail("Pengenalan suara sedang sibuk. Ketuk orb untuk mencoba lagi.")
                else retryListeningSoon(600)
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                fail("Izin mikrofon ditolak. Aktifkan di Pengaturan HP.")
            SpeechRecognizer.ERROR_AUDIO ->
                fail("Mikrofon tidak bisa dipakai. Tutup aplikasi lain yang memakai mikrofon (mis. panggilan) lalu ketuk orb.")
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                fail("Pengenalan suara butuh internet. Periksa koneksi lalu ketuk orb.")
            10 -> fail("Pengenalan suara dibatasi sementara. Tunggu sebentar lalu ketuk orb.")
            12, 13 -> fail("Bahasa suara ini belum didukung atau belum terpasang di layanan suara Google.")
            else -> fail("Pengenalan suara gagal (kode $error). Ketuk orb untuk mencoba lagi.")
        }
    }

    private fun fail(message: String) {
        destroyRecognizer()
        _level.value = 0f
        _state.update { it.copy(phase = VoicePhase.Error, message = message) }
    }

    // ================= Mengirim & menjawab =================

    private fun submit(text: String) {
        silentRounds = 0
        destroyRecognizer()
        _level.value = 0f
        beginTurn()
        _state.update { it.copy(phase = VoicePhase.Thinking, userText = text, aiText = "", message = null) }
        scheduleFiller(turnId)
        onSubmit(text)
    }

    private fun beginTurn() {
        cancelTurn()
        val id = ++turnId
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val queue = Channel<Pair<String, Deferred<File?>>>(Channel.UNLIMITED)
        turnScope = sc
        turnQueue = queue
        turnGotText = false
        turnAnswered = false
        turnQuick = false
        bargeBlocked = false
        bargeRetries = 0
        echoTokens.clear()
        chunker.reset()
        caption.setLength(0)
        // Pengaman: bila server tidak membalas sama sekali, jangan menggantung di "Berpikir".
        sc.launch {
            delay(90_000)
            if (turnId == id && !turnAnswered && phase == VoicePhase.Thinking) {
                onInterrupt()
                cancelTurn()
                fail("LN AI belum merespons. Ketuk orb untuk mencoba lagi.")
            }
        }
        sc.launch {
            for ((text, audio) in queue) {
                val file = audio.await()
                playOne(text, file)
            }
            if (turnId == id) onTurnFinished()
        }
    }

    private fun cancelTurn() {
        turnId++
        turnScope?.cancel()
        turnScope = null
        turnQueue = null
        fallbackVoice.stop()
        _level.value = 0f
    }

    private fun captionText(): String = lnAiSpeechText(caption.toString()).takeLast(240)

    private fun enqueue(sentence: String) {
        val clean = lnAiSpeechText(sentence)
        if (clean.none { it.isLetterOrDigit() }) return
        val sc = turnScope ?: return
        val queue = turnQueue ?: return
        val lang = languageTag()
        // Angka, uang, tanggal, dan singkatan diubah jadi kata supaya terbaca seperti orang bicara.
        val spoken = lnAiSpokenText(clean, lang)
        echoTokens.addAll(tokenize(clean))
        echoTokens.addAll(tokenize(spoken))
        val audio = sc.async(Dispatchers.IO) { fetchAudio(spoken, lang) }
        queue.trySend(spoken to audio)
    }

    private suspend fun fetchAudio(text: String, lang: String): File? {
        val voice = voiceId()
        // Ganti suara = kesempatan baru: kegagalan ElevenLabs sebelumnya tidak lagi memblokir suara yang baru dipilih.
        if (voice != lastVoiceSeen) { lastVoiceSeen = voice; ttsFailures = 0; elevenDown = false }
        if (elevenDown) return null
        if (voice == "device") return null // pengguna memilih suara bawaan HP: langsung pakai TTS perangkat
        return fetchGate.withPermit {
            val dir = File(context.cacheDir, "ln_voice").apply { mkdirs() }
            val target = File(dir, "tts_${System.nanoTime()}.mp3")
            val result = repository.synthesizeSpeech(text, lang, target, voice)
            val file = result.getOrNull()
            if (file != null) {
                ttsFailures = 0
                file
            } else {
                ttsFailures++
                val reason = result.exceptionOrNull()?.message ?: "Suara ElevenLabs gagal."
                _state.update { it.copy(voiceNote = "$reason Memakai suara bawaan HP.") }
                if (ttsFailures >= 2) elevenDown = true
                null
            }
        }
    }

    // ================= Memutar suara =================

    private suspend fun playOne(text: String, file: File?) {
        _state.update { if (it.active && it.phase != VoicePhase.Error) it.copy(phase = VoicePhase.Speaking) else it }
        startBargeIn()
        if (file != null) {
            try {
                playFile(file)
            } finally {
                // Sapaan & kalimat pengisi disimpan di cache untuk dipakai lagi; suara jawaban dibuang.
                if (!isPhraseFile(file)) file.delete()
            }
        } else {
            val synth = startSyntheticLevel()
            try {
                fallbackVoice.speakAwait(text, Locale.forLanguageTag(languageTag()))
            } finally {
                synth.cancel()
                _level.value = 0f
            }
        }
    }

    private suspend fun playFile(file: File) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val session = audioManager.generateAudioSessionId()
        val player = MediaPlayer()
        var visualizer: Visualizer? = null
        var synth: Job? = null
        try {
            withTimeout(60_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                runCatching { player.audioSessionId = session }
                player.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                player.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
                player.setOnErrorListener { _, _, _ -> if (cont.isActive) cont.resume(Unit); true }
                player.setOnPreparedListener { p ->
                    visualizer = attachVisualizer(session)
                    synth = startSyntheticLevel()
                    p.start()
                }
                player.setDataSource(file.absolutePath)
                player.prepareAsync()
            }
            }
        } catch (e: TimeoutCancellationException) {
            // Pemutar macet: lewati kalimat ini.
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // File audio rusak: lewati kalimat ini.
        } finally {
            synth?.cancel()
            runCatching { visualizer?.setEnabled(false) }
            runCatching { visualizer?.release() }
            runCatching { player.stop() }
            runCatching { player.release() }
            _level.value = 0f
        }
    }

    /** Animasi napas pengganti saat Visualizer tidak memberi sinyal (HP tertentu memblokirnya). */
    private fun startSyntheticLevel(): Job = scope.launch {
        var t = 0f
        while (isActive) {
            t += 0.1f
            if (System.nanoTime() - lastVizSignalNs > 300_000_000L) {
                _level.value = (0.28f + 0.14f * sin(t * 2.3f) + 0.08f * sin(t * 5.1f)).coerceIn(0f, 1f)
            }
            delay(40)
        }
    }

    private fun attachVisualizer(session: Int): Visualizer? = runCatching {
        val v = Visualizer(session)
        v.setEnabled(false)
        v.setCaptureSize(Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128))
        v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                if (waveform == null || waveform.isEmpty()) return
                var sum = 0.0
                for (b in waveform) {
                    val s = (b.toInt() and 0xFF) - 128
                    sum += (s * s).toDouble()
                }
                val rms = sqrt(sum / waveform.size) / 128.0
                val target = (rms * 3.2).toFloat().coerceIn(0f, 1f)
                if (target > 0.03f) {
                    lastVizSignalNs = System.nanoTime()
                    val cur = _level.value
                    _level.value = if (target > cur) cur + (target - cur) * 0.7f else cur + (target - cur) * 0.25f
                }
            }

            override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) = Unit
        }, Visualizer.getMaxCaptureRate() / 2, true, false)
        v.setEnabled(true)
        v
    }.getOrNull()

    // ================= Respons cepat (sapaan & kalimat pengisi) =================

    /** Dipanggil saat dipanggil "Hei Leo" tanpa perintah: langsung membalas pendek ("Iya?") lalu mendengar. */
    private fun acknowledge() {
        val lang = languageTag()
        val phrase = LnAiVoicePhrases.pick(LnAiVoicePhrases.acks(lang), lastAck)
        if (phrase == null) {
            // Bahasa ini belum punya daftar sapaan: langsung mendengar saja.
            resumeListening()
            return
        }
        lastAck = phrase
        silentRounds = 0
        retryCount = 0
        destroyRecognizer()
        beginTurn()
        turnAnswered = true // bukan jawaban AI: matikan pengaman 90 detik
        turnQuick = true
        echoTokens.addAll(tokenize(phrase))
        _state.update { it.copy(phase = VoicePhase.Speaking, userText = "", aiText = phrase, message = null) }
        val sc = turnScope ?: return
        val queue = turnQueue ?: return
        queue.trySend(phrase to sc.async(Dispatchers.IO) { phraseFile(phrase, lang, fetch = true) })
        queue.close()
    }

    /**
     * Bila jawaban belum mulai datang setelah sekitar 0,7 detik, ucapkan kalimat pengisi singkat
     * ("Hmm, bentar ya.") supaya tidak terasa diam. Hanya dipakai bila suaranya sudah ada di cache,
     * karena mengunduhnya sekarang tidak akan lebih cepat dari jawabannya.
     */
    private fun scheduleFiller(id: Int) {
        val sc = turnScope ?: return
        sc.launch {
            delay(FILLER_DELAY_MS)
            if (turnId != id || turnGotText || turnQuick || phase != VoicePhase.Thinking) return@launch
            val queue = turnQueue ?: return@launch
            val lang = languageTag()
            val phrase = LnAiVoicePhrases.pick(LnAiVoicePhrases.fillers(lang), lastFiller) ?: return@launch
            val file = phraseFile(phrase, lang, fetch = false) ?: return@launch
            lastFiller = phrase
            echoTokens.addAll(tokenize(phrase))
            _state.update { it.copy(aiText = phrase) }
            queue.trySend(phrase to CompletableDeferred<File?>(file))
        }
    }

    /** Siapkan suara sapaan & kalimat pengisi di cache (sekali per bahasa) agar bisa diputar seketika. */
    fun prefetchPhrases() {
        val lang = languageTag()
        val prefetchKey = "${voiceId()}|$lang"
        if (phrasesPrefetchedFor == prefetchKey || elevenDown || voiceId() == "device") return
        val phrases = LnAiVoicePhrases.acks(lang) + LnAiVoicePhrases.fillers(lang)
        if (phrases.isEmpty()) return
        phrasesPrefetchedFor = prefetchKey
        scope.launch(Dispatchers.IO) {
            delay(1500) // beri jalan dulu untuk giliran pertama
            File(context.cacheDir, PHRASE_DIR).listFiles()?.forEach {
                if (System.currentTimeMillis() - it.lastModified() > PHRASE_TTL_MS) it.delete()
            }
            for (p in phrases) {
                if (elevenDown) break
                phraseFile(p, lang, fetch = true)
            }
        }
    }

    private fun phraseDir(): File = File(context.cacheDir, PHRASE_DIR).apply { mkdirs() }

    private fun isPhraseFile(file: File): Boolean = file.parentFile?.name == PHRASE_DIR

    /** File suara untuk [text]: dari cache bila ada; bila tidak dan [fetch] true, dibuat lewat ElevenLabs. */
    private suspend fun phraseFile(text: String, lang: String, fetch: Boolean): File? {
        val voice = voiceId()
        if (voice == "device") return null
        // Nama file memuat id suara supaya ganti suara tidak memutar sapaan lama dengan suara sebelumnya.
        val target = File(phraseDir(), "p_${voice.hashCode()}_${lang}_${text.hashCode()}.mp3")
        if (target.exists() && target.length() > 0L) return target
        if (!fetch || elevenDown) return null
        return fetchGate.withPermit {
            val part = File(target.parentFile, target.name + ".part")
            val made = repository.synthesizeSpeech(text, lang, part, voice).getOrNull() ?: return@withPermit null
            if (made.renameTo(target)) target else { made.delete(); null }
        }
    }

    // ================= Menyela dengan suara =================

    private fun tokenize(text: String): List<String> =
        TOKEN.findAll(text.lowercase()).map { it.value }.toList()

    /**
     * Apakah [heard] benar-benar suara pengguna, bukan gema suara AI dari speaker? Gema hampir semuanya
     * berisi kata yang baru diucapkan AI, jadi hanya kata yang "baru" yang dihitung.
     */
    private fun isUserSpeech(heard: String): Boolean {
        val tokens = tokenize(heard)
        if (tokens.isEmpty()) return false
        val novel = tokens.filter { it !in echoTokens }
        if (novel.any { it in STOP_WORDS }) return true
        return novel.size >= 3 && novel.size * 100 >= tokens.size * 60
    }

    private fun startBargeIn() {
        if (bargeMode || bargeBlocked || turnQuick || !isOpen || phase != VoicePhase.Speaking) return
        if (!bargeInEnabled()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            !SpeechRecognizer.isRecognitionAvailable(context)
        ) {
            bargeBlocked = true
            return
        }
        beginRecognizer(barge = true)
    }

    private fun handleBargePartial(text: String) {
        if (phase != VoicePhase.Speaking || text.isBlank() || !isUserSpeech(text)) return
        // Pengguna mulai bicara: hentikan suara AI, tapi pakai pengenal yang sama supaya kata pertama tidak hilang.
        bargeMode = false
        cancelTurn()
        onInterrupt()
        silentRounds = 0
        _state.update { it.copy(phase = VoicePhase.Listening, userText = text, message = null) }
    }

    private fun handleBargeResult(text: String) {
        if (phase != VoicePhase.Speaking) return
        if (text.isNotBlank() && isUserSpeech(text)) {
            cancelTurn()
            onInterrupt()
            submit(text)
        } else {
            retryBargeSoon(150)
        }
    }

    private fun handleBargeError(error: Int) {
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> retryBargeSoon(250)
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                bargeRetries++
                if (bargeRetries > 3) giveUpBarge() else retryBargeSoon(600)
            }
            else -> giveUpBarge()
        }
    }

    private fun giveUpBarge() {
        bargeBlocked = true
        destroyRecognizer()
    }

    private fun retryBargeSoon(delayMs: Long) {
        val id = turnId
        scope.launch {
            delay(delayMs)
            if (isOpen && turnId == id && phase == VoicePhase.Speaking && turnQueue != null && !bargeBlocked) {
                beginRecognizer(barge = true)
            }
        }
    }

    private fun onTurnFinished() {
        turnScope?.cancel()
        turnScope = null
        turnQueue = null
        _level.value = 0f
        if (!isOpen || phase == VoicePhase.Error) return
        // Jeda singkat agar suara AI benar-benar habis sebelum mikrofon dibuka lagi (hindari menangkap gema).
        scope.launch {
            delay(if (turnQuick) 120 else 350)
            if (isOpen && turnQueue == null && (phase == VoicePhase.Speaking || phase == VoicePhase.Thinking)) {
                silentRounds = 0
                startListening()
            }
        }
    }

    private companion object {
        const val PHRASE_DIR = "ln_voice_ack"
        const val PHRASE_TTL_MS = 6L * 60 * 60 * 1000
        const val FILLER_DELAY_MS = 700L
        val TOKEN = Regex("[\\p{L}\\p{N}]+")
        /** Kata yang langsung dianggap menyela, bahkan bila hanya satu kata. */
        val STOP_WORDS = setOf("stop", "berhenti", "tunggu", "bentar", "sebentar", "cukup", "diam", "leo", "wait", "hold")
    }
}
