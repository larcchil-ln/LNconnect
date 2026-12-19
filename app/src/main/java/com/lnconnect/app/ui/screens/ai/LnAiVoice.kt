package com.lnconnect.app.ui.screens.ai

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Bahasa yang bisa dipilih untuk suara (pengenalan ucapan & pembacaan balasan). */
val LnAiVoiceLanguages = listOf(
    "id-ID" to "Indonesia",
    "en-US" to "Inggris",
    "ja-JP" to "Jepang",
    "ko-KR" to "Korea",
    "zh-CN" to "Mandarin",
    "ar-SA" to "Arab",
    "es-ES" to "Spanyol",
    "fr-FR" to "Prancis",
    "de-DE" to "Jerman"
)

/**
 * Pembungkus TextToSpeech bawaan Android: membacakan teks dan membuat file suara (WAV).
 * Semua suara dibuat di HP (offline-friendly, tanpa biaya server).
 */
class LnAiVoice(context: Context, private val onSpeakingEnded: () -> Unit) {
    private val ready = CompletableDeferred<Boolean>()
    private val fileCallbacks = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            if (ok) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        val id = utteranceId ?: return
                        fileCallbacks.remove(id)?.invoke(true)
                        if (id.startsWith("ai_speak") && id.endsWith("_last")) onSpeakingEnded()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val id = utteranceId ?: return
                        fileCallbacks.remove(id)?.invoke(false)
                        if (id.startsWith("ai_speak")) onSpeakingEnded()
                    }
                })
            }
            ready.complete(ok)
        }
    }

    suspend fun isReady(): Boolean = ready.await()

    private fun applyLanguage(locale: Locale): Boolean {
        val engine = tts ?: return false
        val result = engine.setLanguage(locale)
        return result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
    }

    /** Bacakan [text]. Return false jika mesin/bahasa suara belum tersedia di HP. */
    suspend fun speak(text: String, locale: Locale): Boolean {
        if (!isReady() || !applyLanguage(locale)) return false
        val engine = tts ?: return false
        val pieces = split(lnAiSpokenText(clean(text), locale.toLanguageTag()))
        if (pieces.isEmpty()) return false
        engine.stop()
        pieces.forEachIndexed { i, piece ->
            val id = "ai_speak_${System.nanoTime()}_" + if (i == pieces.lastIndex) "last" else "mid"
            engine.speak(piece, TextToSpeech.QUEUE_ADD, null, id)
        }
        return true
    }

    fun stop() { tts?.stop() }

    /**
     * Bacakan [text] lalu tunggu sampai selesai (dipakai mode suara sebagai cadangan bila ElevenLabs gagal).
     * Return false jika mesin/bahasa suara belum tersedia atau terjadi error.
     */
    suspend fun speakAwait(text: String, locale: Locale): Boolean {
        if (!isReady() || !applyLanguage(locale)) return false
        val engine = tts ?: return false
        val cleaned = clean(text).take(TextToSpeech.getMaxSpeechInputLength() - 1)
        if (cleaned.isBlank()) return true
        return suspendCancellableCoroutine { cont ->
            val id = "ai_wait_${System.nanoTime()}"
            fileCallbacks[id] = { ok -> if (cont.isActive) cont.resume(ok) }
            cont.invokeOnCancellation { fileCallbacks.remove(id); engine.stop() }
            val r = engine.speak(cleaned, TextToSpeech.QUEUE_ADD, null, id)
            if (r != TextToSpeech.SUCCESS) {
                fileCallbacks.remove(id)
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    /** Simpan suara [text] ke [file] (WAV). Teks dipotong sesuai batas mesin suara. */
    suspend fun synthesizeToFile(text: String, locale: Locale, file: File): Boolean {
        if (!isReady() || !applyLanguage(locale)) return false
        val engine = tts ?: return false
        val cleaned = lnAiSpokenText(clean(text), locale.toLanguageTag()).take(TextToSpeech.getMaxSpeechInputLength() - 1)
        if (cleaned.isBlank()) return false
        return suspendCancellableCoroutine { cont ->
            val id = "ai_file_${System.nanoTime()}"
            fileCallbacks[id] = { ok -> if (cont.isActive) cont.resume(ok) }
            cont.invokeOnCancellation { fileCallbacks.remove(id) }
            val r = engine.synthesizeToFile(cleaned, Bundle(), file, id)
            if (r != TextToSpeech.SUCCESS) {
                fileCallbacks.remove(id)
                if (cont.isActive) cont.resume(false)
            }
        }
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        /** Buang markdown & emoji supaya tidak dibaca aneh oleh mesin suara. */
        fun clean(text: String): String = text
            .replace(Regex("[\\uD800-\\uDFFF\\u2600-\\u27BF]"), " ")
            .replace(Regex("[*_#`~>|]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        internal fun split(text: String): List<String> {
            val max = (TextToSpeech.getMaxSpeechInputLength() - 100).coerceAtLeast(500)
            if (text.length <= max) return if (text.isBlank()) emptyList() else listOf(text)
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            for (s in text.split(Regex("(?<=[.!?。！？])\\s*"))) {
                if (sb.isNotEmpty() && sb.length + s.length > max) { out += sb.toString(); sb.clear() }
                if (s.length > max) s.chunked(max).forEach { out += it } else sb.append(s).append(' ')
            }
            if (sb.isNotBlank()) out += sb.toString().trim()
            return out
        }
    }
}
