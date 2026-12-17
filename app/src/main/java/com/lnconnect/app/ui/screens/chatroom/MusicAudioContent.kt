package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.VoicePlaybackState
import com.lnconnect.app.ui.theme.LNTheme

/** Pemutar untuk berkas audio/musik (catatan suara tetap memakai tampilan gelombang). */
@Composable
fun MusicAudioContent(
    message: MessageEntity,
    meta: MediaMeta?,
    isOutgoing: Boolean,
    playbackState: VoicePlaybackState,
    onToggle: (MessageEntity) -> Unit,
    onSeek: (String, Float) -> Unit
) {
    val colors = LNTheme.colors
    val active = playbackState.activeMessageId == message.id
    val playing = active && playbackState.isPlaying
    val total = if (active && playbackState.durationMs > 0L) playbackState.durationMs else meta?.durationMs ?: 0L
    val progress = if (active && total > 0L) (playbackState.positionMs.toFloat() / total).coerceIn(0f, 1f) else 0f
    val main = if (isOutgoing) Color.White else colors.textPrimary
    val soft = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.textSecondary

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Column(
            modifier = Modifier.size(52.dp).clip(CircleShape).background(Color(0xFFFF6634)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Rounded.Headphones, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(
                MediaHelper.formatDuration(if (active) playbackState.positionMs else total),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
        IconButton(onClick = { onToggle(message) }, modifier = Modifier.size(40.dp)) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (playing) "Jeda audio" else "Putar audio",
                tint = main,
                modifier = Modifier.size(32.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Canvas(
                Modifier.fillMaxWidth().height(24.dp).pointerInput(message.id) {
                    detectTapGestures { onSeek(message.id, (it.x / size.width).coerceIn(0f, 1f)) }
                }
            ) {
                val y = size.height / 2
                drawLine(soft.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(main, Offset(0f, y), Offset(size.width * progress, y), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(Color(0xFFFFBC38), 6.dp.toPx(), Offset(size.width * progress, y))
            }
            Text(
                meta?.fileName?.ifBlank { "Audio" } ?: "Audio",
                style = MaterialTheme.typography.labelSmall,
                color = soft,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
