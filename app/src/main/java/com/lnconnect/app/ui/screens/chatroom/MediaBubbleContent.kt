package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.VoicePlaybackState
import com.lnconnect.app.ui.theme.LNTheme
import java.io.File

@Composable
fun ChatWallpaperBackground(
    wallpaperKey: String?,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    if (wallpaperKey.isNullOrBlank()) return

    if (wallpaperKey.startsWith("preset:")) {
        val brush = when (wallpaperKey) {
            "preset:aurora" -> Brush.linearGradient(
                listOf(Color(0xFF1A103D), Color(0xFF0A2438), Color(0xFF101322))
            )
            "preset:midnight" -> Brush.verticalGradient(
                listOf(Color(0xFF0D0E18), Color(0xFF1B1936), Color(0xFF0B0B12))
            )
            "preset:ocean" -> Brush.linearGradient(
                listOf(Color(0xFF042A3B), Color(0xFF0E4D64), Color(0xFF081926))
            )
            "preset:rose" -> Brush.linearGradient(
                listOf(Color(0xFF2B102E), Color(0xFF42183B), Color(0xFF130D1C))
            )
            else -> colors.primaryBrush
        }
        Box(modifier = modifier.background(brush))
    } else {
        Box(modifier = modifier) {
            AsyncImage(
                model = MediaHelper.buildMediaRequestUrl(wallpaperKey),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = 0.45f))
            )
        }
    }
}

@Composable
fun MessageMediaContent(
    message: MessageEntity,
    meta: MediaMeta?,
    isOutgoing: Boolean,
    playbackState: VoicePlaybackState,
    onOpenImage: (MessageEntity) -> Unit,
    onOpenVideo: (MessageEntity) -> Unit,
    onToggleVoice: (MessageEntity) -> Unit,
    onSeekVoice: (String, Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onOpenDocument: (MessageEntity) -> Unit
) {
    val colors = LNTheme.colors

    if (message.viewOnce && (message.type == "image" || message.type == "video")) {
        val alreadyOpened = message.mediaKey == null && message.localMediaPath == null
        Surface(
            onClick = {
                if (!alreadyOpened) {
                    if (message.type == "image") onOpenImage(message) else onOpenVideo(message)
                }
            },
            enabled = !alreadyOpened,
            color = if (isOutgoing) Color.Black.copy(alpha = 0.22f) else colors.surface.copy(alpha = 0.78f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (isOutgoing) Color.White.copy(alpha = 0.24f) else colors.outline
            ),
            modifier = Modifier.padding(bottom = 4.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (alreadyOpened) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                    tint = if (isOutgoing) Color.White else colors.primaryEnd,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = when {
                        alreadyOpened -> "Media sekali lihat telah dibuka"
                        message.type == "video" -> "Video sekali lihat • Ketuk lihat"
                        else -> "Foto sekali lihat • Ketuk lihat"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isOutgoing) Color.White else colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        return
    }

    val model: Any? = when {
        !message.localMediaPath.isNullOrBlank() && File(message.localMediaPath).exists() ->
            File(message.localMediaPath)
        !message.mediaKey.isNullOrBlank() ->
            MediaHelper.buildMediaRequestUrl(message.mediaKey)
        else -> null
    }

    when (message.type) {
        "image" -> {
            val ratio = if (meta != null && meta.width > 0 && meta.height > 0) {
                (meta.width.toFloat() / meta.height.toFloat()).coerceIn(0.65f, 1.55f)
            } else 1.2f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.elevated)
                    .clickable(enabled = model != null) { onOpenImage(message) }
            ) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = "Gambar pesan",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            if (message.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
            }
        }

        "video" -> {
            val ratio = if (meta != null && meta.width > 0 && meta.height > 0) {
                (meta.width.toFloat() / meta.height.toFloat()).coerceIn(0.75f, 1.6f)
            } else 1.35f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF101322))
                    .clickable(enabled = model != null) { onOpenVideo(message) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Putar video",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(LNTheme.shapes.pill)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = MediaHelper.formatDuration(meta?.durationMs ?: 0L),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
            if (message.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
            }
        }

        "audio" -> {
            val isThisActive = playbackState.activeMessageId == message.id
            val isPlaying = isThisActive && playbackState.isPlaying
            val totalMs = if (isThisActive && playbackState.durationMs > 0L) {
                playbackState.durationMs
            } else {
                meta?.durationMs ?: 0L
            }
            val progress = if (isThisActive && totalMs > 0L) {
                (playbackState.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val bars = meta?.waveform?.takeIf { it.isNotEmpty() }
                ?: listOf(28, 46, 70, 52, 85, 64, 42, 76, 90, 58, 38, 66, 82, 48, 34, 60, 74, 44, 52, 32)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { onToggleVoice(message) },
                    shape = CircleShape,
                    color = if (isOutgoing) Color.White.copy(alpha = 0.22f) else colors.primaryStart.copy(alpha = 0.22f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda pesan suara" else "Putar pesan suara",
                            tint = if (isOutgoing) Color.White else colors.primaryEnd,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    val activeBarColor = if (isOutgoing) Color.White else colors.primaryEnd
                    val idleBarColor = if (isOutgoing) Color.White.copy(alpha = 0.36f) else colors.textMuted.copy(alpha = 0.45f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(message.id) {
                                detectTapGestures { offset ->
                                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    onSeekVoice(message.id, fraction)
                                }
                            }
                    ) {
                        val count = bars.size
                        val slot = size.width / count.toFloat()
                        val barWidth = (slot * 0.58f).coerceAtLeast(3f)
                        bars.forEachIndexed { idx, amp ->
                            val frac = (idx + 0.5f) / count.toFloat()
                            val h = (size.height * (amp / 100f)).coerceAtLeast(4f)
                            val y = (size.height - h) / 2f
                            drawRoundRect(
                                color = if (frac <= progress) activeBarColor else idleBarColor,
                                topLeft = Offset(idx * slot, y),
                                size = Size(barWidth, h),
                                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val shownMs = if (isThisActive && playbackState.positionMs > 0L) {
                            playbackState.positionMs
                        } else totalMs
                        Text(
                            text = MediaHelper.formatDuration(shownMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOutgoing) Color.White.copy(alpha = 0.85f) else colors.textSecondary
                        )
                        if (isThisActive) {
                            Surface(
                                onClick = onCycleSpeed,
                                shape = LNTheme.shapes.pill,
                                color = if (isOutgoing) Color.Black.copy(alpha = 0.22f) else colors.elevated
                            ) {
                                val speedLabel = when (playbackState.speed) {
                                    1.5f -> "1.5x"
                                    2.0f -> "2x"
                                    else -> "1x"
                                }
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOutgoing) Color.White else colors.primaryEnd,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        "file" -> {
            Surface(
                onClick = { onOpenDocument(message) },
                color = if (isOutgoing) Color.Black.copy(alpha = 0.2f) else colors.surface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (message.body.isNotBlank()) 6.dp else 0.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOutgoing) Color.White.copy(alpha = 0.2f)
                                else colors.primaryStart.copy(alpha = 0.2f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = if (isOutgoing) Color.White else colors.primaryEnd
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = meta?.fileName?.ifBlank { "Dokumen" } ?: "Dokumen",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isOutgoing) Color.White else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = MediaHelper.formatFileSize(meta?.size ?: 0L),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.textMuted
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Buka dokumen",
                        tint = if (isOutgoing) Color.White else colors.primaryEnd
                    )
                }
            }
        }
    }
}
