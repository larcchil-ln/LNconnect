package com.lnconnect.app.ui.screens.chatroom

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.Fullscreen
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.lnconnect.app.data.media.LinkPreviewData
import com.lnconnect.app.data.media.LinkPreviewHelper
import com.lnconnect.app.data.media.LinkVideoPlatform
import com.lnconnect.app.ui.theme.LNTheme
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LinkPreviewEntryPoint {
    fun linkPreviewHelper(): LinkPreviewHelper
    fun okHttpClient(): OkHttpClient
}

@Composable
fun MessageLinkPreviewCard(
    url: String,
    isOutgoing: Boolean,
    onOpenWebLink: (String) -> Unit,
    onPlayVideoLink: (LinkPreviewData) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LNTheme.colors
    val helper = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LinkPreviewEntryPoint::class.java
        ).linkPreviewHelper()
    }

    val initial = remember(url) { helper.getCached(url) ?: LinkPreviewHelper.buildQuickPreview(url) }
    val preview by produceState(initialValue = initial, key1 = url) {
        value = helper.fetchPreview(url)
    }

    var playingInline by remember(url) { mutableStateOf(false) }
    val isVerticalVideo = preview.videoPlatform == LinkVideoPlatform.TIKTOK ||
        preview.videoPlatform == LinkVideoPlatform.INSTAGRAM

    val cardBg = if (isOutgoing) Color.Black.copy(alpha = 0.22f) else colors.surface.copy(alpha = 0.88f)
    val borderColor = if (isOutgoing) Color.White.copy(alpha = 0.18f) else colors.outline

    Surface(
        onClick = {
            if (preview.isPlayableVideo) {
                playingInline = true
            } else {
                onOpenWebLink(preview.url)
            }
        },
        color = cardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.8.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .testTag("link_preview_card")
    ) {
        Column {
            if (!preview.imageUrl.isNullOrBlank() || preview.isPlayableVideo) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            when {
                                playingInline && isVerticalVideo -> Modifier.height(440.dp)
                                playingInline -> Modifier.aspectRatio(16f / 9f)
                                else -> Modifier.height(148.dp)
                            }
                        )
                        .background(Color(0xFF071B17)),
                    contentAlignment = Alignment.Center
                ) {
                    if (playingInline) {
                        InlineVideoPlayer(
                            preview = preview,
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InlineVideoControl(Icons.Rounded.Fullscreen, "Layar penuh", "link_video_fullscreen") {
                                playingInline = false
                                onPlayVideoLink(preview)
                            }
                            InlineVideoControl(Icons.Rounded.Close, "Hentikan video", "link_video_stop") {
                                playingInline = false
                            }
                        }
                    } else {
                    if (!preview.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = preview.imageUrl,
                            contentDescription = preview.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    if (preview.isPlayableVideo) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Putar video tautan",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        val badgeLabel = when (preview.videoPlatform) {
                            LinkVideoPlatform.YOUTUBE -> "YouTube"
                            LinkVideoPlatform.TIKTOK -> "TikTok"
                            LinkVideoPlatform.VIMEO -> "Vimeo"
                            LinkVideoPlatform.INSTAGRAM -> "Instagram"
                            else -> "Video"
                        }
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = LNTheme.shapes.pill,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = (preview.siteName ?: preview.domain).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOutgoing) Color.White.copy(alpha = 0.78f) else colors.primaryEnd,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = preview.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isOutgoing) Color.White else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (preview.description.isNotBlank() && preview.description != preview.url) {
                    Text(
                        text = preview.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOutgoing) Color.White.copy(alpha = 0.8f) else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VideoLinkPlayerDialog(
    preview: LinkPreviewData,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LinkPreviewEntryPoint::class.java
        )
    }

    val targetUrl = preview.playableUrl ?: preview.url
    val isDirectStream = preview.videoPlatform == LinkVideoPlatform.DIRECT_VIDEO ||
        LinkPreviewHelper.isDirectVideoUrl(targetUrl)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (isDirectStream) {
                val exoPlayer = remember(targetUrl) {
                    val okFactory = OkHttpDataSource.Factory(entryPoint.okHttpClient())
                    val dsFactory = DefaultDataSource.Factory(context, okFactory)
                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                        .build()
                        .apply {
                            setMediaItem(MediaItem.fromUri(Uri.parse(targetUrl)))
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
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .align(Alignment.Center)
                )
            } else {
                var isLoading by remember { mutableStateOf(true) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                DisposableEffect(Unit) {
                    onDispose {
                        webViewRef?.apply {
                            stopLoading()
                            loadUrl("about:blank")
                            destroy()
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase()
                                    return scheme != "http" && scheme != "https"
                                }
                            }
                            loadUrl(targetUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 64.dp)
                )

                if (isLoading) {
                    CircularProgressIndicator(
                        color = LNTheme.colors.primaryEnd,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Top header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("video_link_player_close")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Tutup pemutar", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preview.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = preview.siteName ?: preview.domain,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(preview.url)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.testTag("video_link_open_external")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Buka di aplikasi asli",
                        tint = Color.White
                    )
                }
            }
        }
    }
}


@Composable
private fun InlineVideoControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Pemutar video yang tertanam langsung di dalam kartu/bubble (tanpa dialog). */
@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InlineVideoPlayer(
    preview: LinkPreviewData,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LinkPreviewEntryPoint::class.java
        )
    }
    val targetUrl = preview.playableUrl ?: preview.url
    val isDirectStream = preview.videoPlatform == LinkVideoPlatform.DIRECT_VIDEO ||
        LinkPreviewHelper.isDirectVideoUrl(targetUrl)

    Box(modifier = modifier.background(Color.Black)) {
        if (isDirectStream) {
            val exoPlayer = remember(targetUrl) {
                val okFactory = OkHttpDataSource.Factory(entryPoint.okHttpClient())
                val dsFactory = DefaultDataSource.Factory(context, okFactory)
                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                    .build()
                    .apply {
                        setMediaItem(MediaItem.fromUri(Uri.parse(targetUrl)))
                        prepare()
                        playWhenReady = true
                    }
            }
            DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }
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
        } else {
            var isLoading by remember(targetUrl) { mutableStateOf(true) }
            var webViewRef by remember { mutableStateOf<WebView?>(null) }
            DisposableEffect(targetUrl) {
                onDispose {
                    webViewRef?.apply {
                        stopLoading()
                        loadUrl("about:blank")
                        destroy()
                    }
                    webViewRef = null
                }
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase()
                                return scheme != "http" && scheme != "https"
                            }
                        }
                        loadUrl(targetUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (isLoading) {
                CircularProgressIndicator(
                    color = LNTheme.colors.primaryEnd,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

/**
 * Pratinjau tautan yang muncul DI ATAS kolom ketik sebelum pesan dikirim (seperti WhatsApp).
 * Muncul setelah pengguna berhenti mengetik sebentar, bisa ditutup, dan video bisa diputar dari sini.
 */
@Composable
fun ComposerLinkPreview(
    url: String,
    onDismiss: () -> Unit,
    onPlay: (LinkPreviewData) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LNTheme.colors
    val helper = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            LinkPreviewEntryPoint::class.java
        ).linkPreviewHelper()
    }
    val preview by produceState<LinkPreviewData?>(initialValue = helper.getCached(url), key1 = url) {
        if (value == null) {
            delay(600) // tunggu pengguna berhenti mengetik
            value = helper.fetchPreview(url)
        }
    }
    val data = preview ?: return

    Surface(
        color = colors.surface.copy(alpha = 0.95f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(0.8.dp, colors.outline),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("composer_link_preview")
    ) {
        Row(
            modifier = Modifier
                .clickable(enabled = data.isPlayableVideo) { onPlay(data) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF071B17)),
                contentAlignment = Alignment.Center
            ) {
                if (!data.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = data.imageUrl,
                        contentDescription = data.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Rounded.Language, null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                if (data.isPlayableVideo) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, "Putar", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = (data.siteName ?: data.domain).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primaryEnd,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (data.isPlayableVideo) {
                    Text(
                        text = "Ketuk untuk memutar",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.testTag("composer_link_preview_close")) {
                Icon(Icons.Rounded.Close, "Tutup pratinjau", tint = colors.textSecondary)
            }
        }
    }
}
