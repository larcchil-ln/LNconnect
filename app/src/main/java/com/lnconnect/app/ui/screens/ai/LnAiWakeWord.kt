package com.lnconnect.app.ui.screens.ai

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Pencocok kata panggil "Nana". Kata panggil harus berada di AWAL ucapan (boleh diawali "hei/hai/halo/oke"),
 * sehingga kalimat seperti "tadi nana bilang apa" atau "banana" / "nanas" tidak memicu.
 */
object LnAiWakeWordMatcher {
    private const val SEP = "[\\s,.!?:;…]"
    private val pattern = Regex(
        "^\\s*(?:(?:hey|hei|hai|halo|hallo|hello|hi|oke|ok|okay|eh|woi)$SEP+)?" +
            "(?:nana+h?|nanna|na\\s+na)(?=$SEP|$)$SEP*",
        RegexOption.IGNORE_CASE
    )

    /** @return `null` bila tidak ada kata panggil; selain itu sisa perintah setelah "Nana" (bisa kosong). */
    fun match(raw: String): String? {
        val m = pattern.find(raw) ?: return null
        return raw.substring(m.range.last + 1).trim()
    }
}

/**
 * Mendengarkan kata panggil "Nana" selama layar LN AI terbuka. Memakai pengenalan suara bawaan HP
 * (bukan layanan latar belakang), jadi hanya aktif saat dipanggil [start] dan berhenti di [stop].
 * Semua pemanggilan harus dari main thread.
 */
class LnAiWakeWord(
    private val context: Context,
    private val languageTag: () -> String,
    /** Dipanggil sekali saat "Nana" terdengar, dengan sisa perintah (kosong bila hanya memanggil). Pendengar sudah berhenti. */
    private val onWake: (String) -> Unit,
    /** Dipanggil bila pendengar tidak bisa lanjut (izin, internet, layanan suara). Pendengar sudah berhenti. */
    private val onProblem: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var gen = 0
    private var failures = 0

    var isRunning: Boolean = false
        private set

    fun start() {
        if (isRunning) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onProblem("Izin mikrofon diperlukan untuk memanggil Nana.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onProblem("Pengenalan suara tidak tersedia di HP ini, jadi panggilan \"Nana\" tidak bisa dipakai.")
            return
        }
        isRunning = true
        failures = 0
        listen()
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        destroy()
    }

    private fun giveUp(message: String) {
        stop()
        onProblem(message)
    }

    private fun restart(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ if (isRunning) listen() }, delayMs)
    }

    private fun destroy() {
        val old = recognizer
        recognizer = null
        gen++
        if (old != null) {
            runCatching { old.cancel() }
            runCatching { old.destroy() }
        }
    }

    private fun listen() {
        if (!isRunning) return
        destroy()
        val myGen = ++gen
        val r = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            giveUp("Pengenalan suara gagal dimulai.")
            return
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (myGen == gen) failures = 0
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onResults(results: Bundle?) {
                if (myGen != gen || !isRunning) return
                val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val rest = heard.firstNotNullOfOrNull { LnAiWakeWordMatcher.match(it) }
                if (rest != null) {
                    stop()
                    onWake(rest)
                } else {
                    restart(150)
                }
            }

            override fun onError(error: Int) {
                if (myGen != gen || !isRunning) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restart(300)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        giveUp("Izin mikrofon ditolak. Aktifkan di Pengaturan HP.")
                    SpeechRecognizer.ERROR_AUDIO ->
                        giveUp("Mikrofon sedang dipakai aplikasi lain, jadi panggilan \"Nana\" dimatikan.")
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        giveUp("Panggilan \"Nana\" butuh internet. Periksa koneksi lalu aktifkan lagi.")
                    10, 12, 13 ->
                        giveUp("Layanan suara Google membatasi atau belum mendukung bahasa ini.")
                    else -> {
                        failures++
                        if (failures > 5) giveUp("Panggilan \"Nana\" berhenti karena pengenalan suara terus gagal.")
                        else restart(800L * failures)
                    }
                }
            }
        })
        recognizer = r
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            giveUp("Pengenalan suara gagal dimulai.")
        }
    }
}
