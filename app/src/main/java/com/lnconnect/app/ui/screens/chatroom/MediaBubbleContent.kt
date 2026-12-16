package com.lnconnect.app.ui.screens.chatroom

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.lnconnect.app.R
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.VoicePlaybackState
import com.lnconnect.app.ui.theme.LNTheme
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface InlineVideoEntryPoint {
    fun okHttpClient(): OkHttpClient
}

@Composable
fun ChatWallpaperBackground(
    wallpaperKey: String?,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    if (wallpaperKey.isNullOrBlank()) return

    if (wallpaperKey == "preset:ocean_mist" || wallpaperKey == "preset:ocean_mist_light") {
        Box(modifier = modifier) {
            Image(
                painter = painterResource(id = R.drawable.lnconnect_ocean_mist_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = if (colors.isDark) 0.36f else 0.14f))
            )
        }
    } else if (wallpaperKey.startsWith("preset:")) {
        val brush = when (wallpaperKey) {
            "preset:forest" -> if (colors.isDark) {
                Brush.linearGradient(listOf(Color(0xFF042219), Color(0xFF073B2B), Color(0xFF0D5942)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFEDF7F2), Color(0xFFD8EFE4), Color(0xFFC5E6D6)))
            }
            "preset:emerald" -> if (colors.isDark) {
                Brush.linearGradient(listOf(Color(0xFF042A1E), Color(0xFF07573E), Color(0xFF0D825D)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFE7FAF0), Color(0xFFCDF4DF), Color(0xFFB5ECD0)))
            }
            "preset:mint" -> if (colors.isDark) {
                Brush.linearGradient(listOf(Color(0xFF042624), Color(0xFF084B46), Color(0xFF0F766D)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFE6FBF7), Color(0xFFCAF5EC), Color(0xFFB2EDE2)))
            }
            "preset:deep_teal", "preset:ocean" -> if (colors.isDark) {
                Brush.linearGradient(listOf(Color(0xFF031F23), Color(0xFF073E44), Color(0xFF0F646B)))
            } else {
                Brush.linearGradient(listOf(Color(0xFFE2F3F4), Color(0xFFC7E7EA), Color(0xFFAFDCE0)))
            }
            "preset:aurora" -> Brush.linearGradient(
                listOf(Color(0xFF072B27), Color(0xFF0B4E47), Color(0xFF107A69))
            )
            "preset:midnight" -> Brush.verticalGradient(
                listOf(Color(0xFF051310), Color(0xFF0B241E), Color(0xFF04100D))
            )
            "preset:rose" -> Brush.linearGradient(
                listOf(Color(0xFF063235), Color(0xFF0E5A5E), Color(0xFF082226))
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
                    .background(colors.background.copy(alpha = if (colors.isDark) 0.45f else 0.22f))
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
    onOpenDocument: (MessageEntity) -> Unit,
    onDownloadDocument: (MessageEntity) -> Unit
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
                    tint = if (isOutgoing) Color.White else colors.iconPrimary,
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
            // Sharp, borderless modern photo presentation (no rounded clipping)
            val ratio = if (meta != null && meta.width > 0 && meta.height > 0) {
                (meta.width.toFloat() / meta.height.toFloat()).coerceIn(0.62f, 1.65f)
            } else 1.2f

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .background(colors.elevated)
                    .clickable(enabled = model != null) { onOpenImage(message) }
                    .testTag("photo_message_image")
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
            if (meta?.isVideoNote == true) {
                CircularVideoNoteBubbleContent(
                    model = model,
                    durationMs = meta.durationMs,
                    isOutgoing = isOutgoing,
                    onExpand = { onOpenVideo(message) }
                )
                if (message.body.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                }
            } else {
                val ratio = if (meta != null && meta.width > 0 && meta.height > 0) {
                    (meta.width.toFloat() / meta.height.toFloat()).coerceIn(0.75f, 1.6f)
                } else 1.35f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .background(Color(0xFF061B17))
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
                    color = if (isOutgoing) Color.White.copy(alpha = 0.22f) else colors.iconPrimary.copy(alpha = 0.14f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Jeda pesan suara" else "Putar pesan suara",
                            tint = if (isOutgoing) Color.White else colors.iconPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    val activeBarColor = if (isOutgoing) Color.White else colors.iconPrimary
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
                                    color = if (isOutgoing) Color.White else colors.iconPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        "file" -> {
            val fileName = meta?.fileName?.ifBlank { "Berkas" } ?: "Berkas"
            val ext = fileName.substringAfterLast('.', "").uppercase(Locale.US)
            val badgeLabel = ext.takeIf { it.isNotBlank() && it.length <= 5 } ?: "FILE"
            val fileIcon = when (ext) {
                "APK" -> Icons.Rounded.Android
                "ZIP", "RAR", "7Z" -> Icons.Rounded.FolderZip
                "PDF" -> Icons.Rounded.PictureAsPdf
                else -> Icons.Rounded.Description
            }

            Surface(
                onClick = { onOpenDocument(message) },
                color = if (isOutgoing) Color.Black.copy(alpha = 0.22f) else colors.surface.copy(alpha = 0.78f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (message.body.isNotBlank()) 6.dp else 0.dp)
                    .testTag("file_message_card")
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOutgoing) Color.White.copy(alpha = 0.2f)
                                else colors.iconPrimary.copy(alpha = 0.14f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = fileIcon,
                            contentDescription = null,
                            tint = if (isOutgoing) Color.White else colors.iconPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isOutgoing) Color.White else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "$badgeLabel • ${MediaHelper.formatFileSize(meta?.size ?: 0L)} • Ketuk buka",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onDownloadDocument(message) },
                        modifier = Modifier.testTag("file_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Unduh berkas",
                            tint = if (isOutgoing) Color.White else colors.iconPrimary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CircularVideoNoteBubbleContent(
    model: Any?,
    durationMs: Long,
    isOutgoing: Boolean,
    onExpand: () -> Unit
) {
    val context = LocalContext.current
    val colors = LNTheme.colors
    var isPlayingInline by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(210.dp)
            .clip(CircleShape)
            .background(Color(0xFF061B17))
            .border(
                width = 2.5.dp,
                color = if (isOutgoing) Color.White.copy(alpha = 0.55f) else colors.primaryEnd,
                shape = CircleShape
            )
            .clickable(enabled = model != null) {
                isPlayingInline = !isPlayingInline
            }
            .testTag("video_note_circle"),
        contentAlignment = Alignment.Center
    ) {
        if (isPlayingInline && model != null) {
            val entryPoint = remember(context) {
                EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    InlineVideoEntryPoint::class.java
                )
            }
            val exoPlayer = remember(model) {
                val okFactory = OkHttpDataSource.Factory(entryPoint.okHttpClient())
                val dsFactory = DefaultDataSource.Factory(context, okFactory)
                val uri = if (model is File) Uri.fromFile(model) else Uri.parse(model.toString())
                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                    .build()
                    .apply {
                        setMediaItem(MediaItem.fromUri(uri))
                        repeatMode = Player.REPEAT_MODE_ONE
                        prepare()
                        playWhenReady = true
                    }
            }
            DisposableEffect(exoPlayer) {
                onDispose { exoPlayer.release() }
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Putar catatan video",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        // Duration pill at bottom center
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
                .clip(LNTheme.shapes.pill)
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.RadioButtonChecked,
                contentDescription = null,
                tint = colors.primaryEnd,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = MediaHelper.formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }

        // Expand to fullscreen viewer button
        IconButton(
            onClick = onExpand,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "Layar penuh",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
