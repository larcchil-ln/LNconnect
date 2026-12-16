package com.lnconnect.app.data.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class VoicePlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f
)

@Singleton
class VoiceAudioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var progressJob: Job? = null

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(): ExoPlayer {
        val existing = exoPlayer
        if (existing != null) return existing

        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
        val player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
                if (isPlaying) startProgressTicker() else progressJob?.cancel()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    progressJob?.cancel()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = 0L
                        )
                    }
                    player.seekTo(0L)
                    player.pause()
                } else if (playbackState == Player.STATE_READY) {
                    val dur = player.duration.coerceAtLeast(0L)
                    if (dur > 0L) {
                        _state.update { it.copy(durationMs = dur) }
                    }
                }
            }
        })
        exoPlayer = player
        return player
    }

    fun togglePlay(
        messageId: String,
        localPath: String?,
        mediaKey: String?,
        fallbackDurationMs: Long = 0L
    ) {
        val player = ensurePlayer()
        val current = _state.value

        if (current.activeMessageId == messageId) {
            if (player.isPlaying) {
                player.pause()
            } else {
                player.play()
            }
            return
        }

        val uri = when {
            !localPath.isNullOrBlank() && File(localPath).exists() -> Uri.fromFile(File(localPath))
            !mediaKey.isNullOrBlank() -> Uri.parse(MediaHelper.buildMediaRequestUrl(mediaKey))
            else -> return
        }

        player.setMediaItem(MediaItem.fromUri(uri))
        player.playbackParameters = PlaybackParameters(current.speed)
        player.prepare()
        player.play()

        _state.update {
            it.copy(
                activeMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = fallbackDurationMs
            )
        }
        startProgressTicker()
    }

    fun seekToFraction(messageId: String, fraction: Float) {
        val current = _state.value
        if (current.activeMessageId != messageId) return
        val player = exoPlayer ?: return
        val dur = player.duration.coerceAtLeast(current.durationMs)
        if (dur <= 0L) return
        val target = (dur * fraction.coerceIn(0f, 1f)).toLong()
        player.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun cycleSpeed() {
        val next = when (_state.value.speed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        exoPlayer?.playbackParameters = PlaybackParameters(next)
        _state.update { it.copy(speed = next) }
    }

    fun stopAll() {
        progressJob?.cancel()
        exoPlayer?.stop()
        _state.value = VoicePlaybackState()
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = exoPlayer ?: break
                val dur = player.duration.coerceAtLeast(_state.value.durationMs)
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = dur
                    )
                }
                if (!player.isPlaying) break
                delay(80L)
            }
        }
    }
}
