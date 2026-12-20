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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.delay
import kotlin.math.max

/**
 * Mengetik dengan suara DI DALAM aplikasi (tanpa dialog "Silakan bicara" milik Google).
 * Mendengar terus-menerus: setiap jeda bicara hasilnya disambung, hasil sementara langsung dikirim
 * lewat [onText], dan tingkat suara lewat [onLevel] (0..1) untuk animasi gelombang.
 * Semua pemanggilan harus dari main thread.
 */
class LnAiDictation(
    private val context: Context,
    private val languageTag: () -> String,
    /** Seluruh teks yang sudah terdengar sejauh ini (final + sementara). */
    private val onText: (String) -> Unit,
    /** Tingkat suara 0..1. */
    private val onLevel: (Float) -> Unit,
    /** Dipanggil bila tidak bisa lanjut (izin, internet, mikrofon dipakai). Perekaman sudah berhenti. */
    private val onProblem: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var gen = 0
    private var failures = 0
    private val committed = StringBuilder()
    private var partial = ""

    var isRunning: Boolean = false
        private set

    private fun currentText(): String =
        listOf(committed.toString().trim(), partial.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun start() {
        if (isRunning) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onProblem("Izin mikrofon diperlukan untuk mengetik dengan suara.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onProblem("Pengenalan suara tidak tersedia di HP ini.")
            return
        }
        committed.setLength(0)
        partial = ""
        failures = 0
        isRunning = true
        listen()
    }

    /** Berhenti dan mengembalikan seluruh teks yang terdengar. */
    fun stop(): String {
        val text = currentText()
        shutdown()
        return text
    }

    /** Berhenti tanpa hasil. */
    fun cancel() {
        shutdown()
        committed.setLength(0)
        partial = ""
    }

    private fun shutdown() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        destroy()
        onLevel(0f)
    }

    private fun giveUp(message: String) {
        shutdown()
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

    private fun commitPartial() {
        if (partial.isNotBlank()) {
            if (committed.isNotEmpty()) committed.append(' ')
            committed.append(partial.trim())
        }
        partial = ""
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
            override fun onRmsChanged(rmsdB: Float) {
                if (myGen != gen || !isRunning) return
                // rmsdB kira-kira -2 (sunyi) .. 10 (keras).
                onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                if (myGen != gen || !isRunning) return
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    partial = text
                    onText(currentText())
                }
            }

            override fun onResults(results: Bundle?) {
                if (myGen != gen || !isRunning) return
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) partial = text
                commitPartial()
                onText(currentText())
                restart(120)
            }

            override fun onError(error: Int) {
                if (myGen != gen || !isRunning) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        commitPartial()
                        onText(currentText())
                        restart(200)
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        giveUp("Izin mikrofon ditolak. Aktifkan di Pengaturan HP.")
                    SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                        giveUp("Mikrofon sedang dipakai (mis. saat panggilan), jadi tidak bisa mengetik dengan suara.")
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        giveUp("Mengetik dengan suara butuh internet. Periksa koneksi lalu coba lagi.")
                    10, 12, 13 ->
                        giveUp("Layanan suara Google membatasi atau belum mendukung bahasa ini.")
                    else -> {
                        failures++
                        if (failures > 4) giveUp("Pengenalan suara terus gagal.")
                        else { commitPartial(); restart(500L * failures) }
                    }
                }
            }
        })
        recognizer = r
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            r.startListening(intent)
        } catch (e: Exception) {
            giveUp("Pengenalan suara gagal dimulai.")
        }
    }
}

/**
 * Kolom input saat mengetik dengan suara: gelombang suara bergerak langsung di dalam kolom teks
 * (seperti Claude), teks yang terdengar tampil di atasnya, tombol X untuk batal dan centang untuk selesai.
 */
@Composable
fun LnAiDictationBar(
    level: Float,
    liveText: String,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    val bars = 42
    val levels = remember { mutableStateListOf<Float>().apply { repeat(bars) { add(0f) } } }
    val latest = rememberUpdatedState(level)
    LaunchedEffect(Unit) {
        var smooth = 0f
        while (true) {
            delay(55)
            // Naik cepat, turun pelan, supaya gelombang terasa halus.
            smooth = max(latest.value, smooth * 0.78f)
            levels.removeAt(0)
            levels.add(smooth)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(colors.textSecondary.copy(alpha = 0.14f))
                .clickable(onClick = onCancel),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Batalkan", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(
                text = if (liveText.isBlank()) "Mendengarkan…" else (if (liveText.length > 70) "…" + liveText.takeLast(70) else liveText),
                style = MaterialTheme.typography.labelMedium,
                color = if (liveText.isBlank()) colors.textSecondary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val start = colors.primaryEnd
            val end = colors.primaryStart
            Canvas(Modifier.fillMaxWidth().height(30.dp)) {
                val n = levels.size
                val slot = size.width / n
                val barW = slot * 0.52f
                val minH = 3.dp.toPx()
                levels.forEachIndexed { i, v ->
                    val h = max(minH, v * size.height)
                    val x = i * slot + (slot - barW) / 2f
                    val age = (i + 1f) / n
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(start, end)),
                        topLeft = Offset(x, (size.height - h) / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        alpha = 0.22f + 0.78f * age
                    )
                }
            }
        }

        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(colors.primaryEnd, colors.primaryStart)))
                .clickable(onClick = onDone),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, contentDescription = "Selesai", tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}
