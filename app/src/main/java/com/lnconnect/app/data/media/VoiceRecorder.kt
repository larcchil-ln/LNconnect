package com.lnconnect.app.data.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

data class VoiceRecordState(
    val isRecording: Boolean = false,
    val isLocked: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Int> = emptyList()
)

data class RecordedVoiceNote(
    val file: File,
    val durationMs: Long,
    val waveform: List<Int>
)

@Singleton
class VoiceRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoiceRecordState())
    val state: StateFlow<VoiceRecordState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var sampleJob: Job? = null
    private var activeStartMs: Long = 0L
    private var accumulatedMs: Long = 0L
    private val collectedAmps = mutableListOf<Int>()

    fun start(locked: Boolean = false): Boolean {
        stopInternal(deleteFile = true)
        val dir = File(context.cacheDir, "media_out").apply { mkdirs() }
        val file = File(dir, "vn_${UUID.randomUUID()}.m4a")

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return runCatching {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64_000)
            mr.setAudioSamplingRate(44_100)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            outputFile = file
            collectedAmps.clear()
            accumulatedMs = 0L
            activeStartMs = System.currentTimeMillis()
            _state.value = VoiceRecordState(
                isRecording = true,
                isLocked = locked,
                isPaused = false,
                elapsedMs = 0L,
                amplitudes = emptyList()
            )
            startSampler()
            true
        }.getOrElse {
            runCatching { mr.release() }
            file.delete()
            false
        }
    }

    fun setLocked(locked: Boolean) {
        _state.update { it.copy(isLocked = locked) }
    }

    fun togglePause() {
        val mr = recorder ?: return
        val current = _state.value
        if (!current.isRecording) return

        if (current.isPaused) {
            runCatching { mr.resume() }
            activeStartMs = System.currentTimeMillis()
            _state.update { it.copy(isPaused = false) }
            startSampler()
        } else {
            accumulatedMs += (System.currentTimeMillis() - activeStartMs).coerceAtLeast(0L)
            runCatching { mr.pause() }
            sampleJob?.cancel()
            _state.update { it.copy(isPaused = true, elapsedMs = accumulatedMs) }
        }
    }

    fun stopAndFinalize(): RecordedVoiceNote? {
        val current = _state.value
        if (!current.isRecording) return null
        val totalMs = if (current.isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (System.currentTimeMillis() - activeStartMs).coerceAtLeast(0L)
        }
        val file = outputFile
        stopInternal(deleteFile = false)

        if (file == null || !file.exists() || totalMs < 400L) {
            file?.delete()
            return null
        }

        val normalized = stretchWaveform(downsampleWaveform(collectedAmps, targetBars = 28))
        return RecordedVoiceNote(
            file = file,
            durationMs = totalMs,
            waveform = normalized
        )
    }

    fun cancel() {
        stopInternal(deleteFile = true)
    }

    private fun startSampler() {
        sampleJob?.cancel()
        sampleJob = scope.launch {
            while (isActive && _state.value.isRecording && !_state.value.isPaused) {
                val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val level = (kotlin.math.sqrt(rawAmp / 32767f) * 100f).roundToInt().coerceIn(8, 100)
                collectedAmps.add(level)
                val elapsed = accumulatedMs + (System.currentTimeMillis() - activeStartMs).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        elapsedMs = elapsed,
                        amplitudes = collectedAmps.takeLast(36)
                    )
                }
                delay(70L)
            }
        }
    }

    private fun stopInternal(deleteFile: Boolean) {
        sampleJob?.cancel()
        sampleJob = null
        recorder?.let { mr ->
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        recorder = null
        if (deleteFile) {
            outputFile?.delete()
        }
        outputFile = null
        _state.value = VoiceRecordState()
    }

    /** Regangkan ke rentang 8..100; rekaman yang hening tetap datar. */
    private fun stretchWaveform(bars: List<Int>): List<Int> {
        val peak = bars.maxOrNull() ?: return bars
        if (peak <= 15) return bars
        val floor = bars.minOrNull() ?: 0
        val span = (peak - floor).coerceAtLeast(20)
        return bars.map { (8 + (it - floor) * 92 / span).coerceIn(8, 100) }
    }

    private fun downsampleWaveform(samples: List<Int>, targetBars: Int): List<Int> {
        if (samples.isEmpty()) return List(targetBars) { 25 }
        if (samples.size <= targetBars) return samples
        val step = samples.size.toFloat() / targetBars.toFloat()
        return List(targetBars) { idx ->
            val start = (idx * step).toInt().coerceIn(0, samples.lastIndex)
            val end = (((idx + 1) * step).toInt()).coerceIn(start + 1, samples.size)
            samples.subList(start, end).max().coerceIn(10, 100)
        }
    }
}
