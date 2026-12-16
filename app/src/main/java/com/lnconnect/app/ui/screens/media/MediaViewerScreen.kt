package com.lnconnect.app.ui.screens.media

import android.graphics.Outline
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.lnconnect.app.R
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.repo.ChatRepository
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.theme.LNTheme
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaViewerEntryPoint {
    fun okHttpClient(): OkHttpClient
    fun chatRepository(): ChatRepository
    fun mediaHelper(): MediaHelper
}

@OptIn(UnstableApi::class)
@Composable
fun MediaViewerScreen(
    messageId: String,
    type: String,
    mediaKeyOrPath: String,
    senderName: String,
    caption: String,
    isViewOnce: Boolean,
    isIncoming: Boolean,
    onBack: () -> Unit,
    isVideoNote: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, MediaViewerEntryPoint::class.java)
    }

    DisposableEffect(messageId, isViewOnce, isIncoming) {
        onDispose {
            if (isViewOnce && isIncoming && messageId.isNotBlank()) {
                CoroutineScope(Dispatchers.IO).launch {
                    entryPoint.chatRepository().markViewOnceOpened(messageId)
                }
            }
        }
    }

    val mediaModel: Any = remember(mediaKeyOrPath) {
        val f = File(mediaKeyOrPath)
        if (mediaKeyOrPath.startsWith("/") && f.exists()) {
            f
        } else {
            MediaHelper.buildMediaRequestUrl(mediaKeyOrPath)
        }
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var showChrome by remember { mutableStateOf(true) }
    var isSavingPhoto by remember { mutableStateOf(false) }

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = tween(durationMillis = 120),
        label = "viewer_zoom_scale"
    )

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { PillSnackbarHost(snackbarHostState) }
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { containerSize = it }
        ) {
            if (type == "video") {
                val exoPlayer = remember(mediaKeyOrPath) {
                    val okFactory = OkHttpDataSource.Factory(entryPoint.okHttpClient())
                    val dsFactory = DefaultDataSource.Factory(context, okFactory)
                    val uri = if (mediaModel is File) {
                        Uri.fromFile(mediaModel)
                    } else {
                        Uri.parse(mediaModel.toString())
                    }
                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                        .build()
                        .apply {
                            setMediaItem(MediaItem.fromUri(uri))
                            if (isVideoNote) repeatMode = Player.REPEAT_MODE_ONE
                            prepare()
                            playWhenReady = true
                        }
                }

                DisposableEffect(exoPlayer) {
                    onDispose {
                        exoPlayer.release()
                    }
                }

                if (isVideoNote) {
                    // Catatan video: tampil bulat di tengah layar (bukan fullscreen hasil rekaman).
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        val diameter = (minOf(maxWidth, maxHeight) * 0.88f).coerceAtMost(420.dp)
                        Box(
                            modifier = Modifier
                                .size(diameter)
                                .clip(CircleShape)
                                .background(Color.Black)
                                .pointerInput(exoPlayer) {
                                    detectTapGestures(
                                        onTap = { exoPlayer.playWhenReady = !exoPlayer.playWhenReady }
                                    )
                                }
                                .testTag("video_note_viewer_circle")
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    val playerView = LayoutInflater.from(ctx)
                                        .inflate(R.layout.view_texture_player, null, false) as PlayerView
                                    playerView.player = exoPlayer
                                    playerView.layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    playerView.outlineProvider = object : ViewOutlineProvider() {
                                        override fun getOutline(view: View, outline: Outline) {
                                            outline.setOval(0, 0, view.width, view.height)
                                        }
                                    }
                                    playerView.clipToOutline = true
                                    playerView
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                AsyncImage(
                    model = mediaModel,
                    contentDescription = "Foto penuh",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showChrome = !showChrome },
                                onDoubleTap = {
                                    if (scale > 1.25f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.6f
                                    }
                                }
                            )
                        }
                        .pointerInput(containerSize) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                if (nextScale > 1.02f) {
                                    val maxX = (containerSize.width * (nextScale - 1f)) / 2f
                                    val maxY = (containerSize.height * (nextScale - 1f)) / 2f
                                    offset = Offset(
                                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                } else {
                                    offset = Offset.Zero
                                }
                            }
                        }
                        .graphicsLayer(
                            scaleX = animatedScale,
                            scaleY = animatedScale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }

            // Top Bar
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .clip(CircleShape)
                            .testTag("media_viewer_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = senderName.ifBlank { if (isVideoNote) "Catatan video" else "Media" },
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        if (isViewOnce) {
                            Text(
                                text = "Media sekali lihat",
                                style = MaterialTheme.typography.labelSmall,
                                color = LNTheme.colors.primaryEnd
                            )
                        } else if (type != "video") {
                            Text(
                                text = if (scale > 1.05f) "Zoom ${"%.1f".format(scale)}x • Ketuk 2x reset" else "Cubit untuk zoom • Ketuk 2x",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    if (type != "video" && !isViewOnce) {
                        IconButton(
                            enabled = !isSavingPhoto,
                            onClick = {
                                scope.launch {
                                    isSavingPhoto = true
                                    val saved = entryPoint.mediaHelper().saveImageToGallery(mediaKeyOrPath)
                                    isSavingPhoto = false
                                    snackbarHostState.showSnackbar(
                                        if (saved) "Foto tersimpan ke Galeri" else "Gagal menyimpan foto"
                                    )
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .testTag("media_viewer_save_button")
                        ) {
                            if (isSavingPhoto) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Simpan Foto",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }

            if (caption.isNotBlank() && showChrome) {
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}
