package com.lnconnect.app.ui.screens.status

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.screens.media.MediaViewerEntryPoint
import com.lnconnect.app.ui.theme.LNTheme
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusViewerScreen(
    initialUserId: String,
    onBack: () -> Unit,
    viewModel: StatusViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, MediaViewerEntryPoint::class.java)
    }

    val groups = uiState.allGroups
    var currentGroupIndex by remember(initialUserId, groups.size) {
        val idx = groups.indexOfFirst { it.userId == initialUserId }.takeIf { it >= 0 } ?: 0
        mutableIntStateOf(idx)
    }
    var currentItemIndex by remember(currentGroupIndex) { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isHoldingPause by remember { mutableStateOf(false) }
    var isReplyFocused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }

    val currentGroup = groups.getOrNull(currentGroupIndex)
    val items = currentGroup?.items.orEmpty()
    val currentItem = items.getOrNull(currentItemIndex)
    val isPaused = isHoldingPause ||
        isReplyFocused ||
        replyText.isNotEmpty() ||
        uiState.viewersForStatusId != null ||
        confirmDeleteId != null

    fun goNext() {
        if (currentItemIndex + 1 < items.size) {
            currentItemIndex += 1
            progress = 0f
        } else if (currentGroupIndex + 1 < groups.size && currentGroup?.isMine != true) {
            currentGroupIndex += 1
            currentItemIndex = 0
            progress = 0f
        } else {
            onBack()
        }
    }

    fun goPrev() {
        if (currentItemIndex > 0) {
            currentItemIndex -= 1
            progress = 0f
        } else if (currentGroupIndex > 0 && currentGroup?.isMine != true) {
            currentGroupIndex -= 1
            val prevItems = groups.getOrNull(currentGroupIndex)?.items.orEmpty()
            currentItemIndex = (prevItems.size - 1).coerceAtLeast(0)
            progress = 0f
        } else {
            progress = 0f
        }
    }

    BackHandler {
        onBack()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    LaunchedEffect(currentItem?.id) {
        val item = currentItem ?: return@LaunchedEffect
        progress = 0f
        if (!item.viewedByMe && currentGroup?.isMine == false) {
            viewModel.markViewed(item.id)
        }
    }

    // Auto-advance timer for text and image statuses
    LaunchedEffect(currentItem?.id, isPaused) {
        val item = currentItem ?: return@LaunchedEffect
        if (item.type == "video") return@LaunchedEffect
        val totalMs = 5_000L
        val tickMs = 32L
        while (progress < 1f) {
            if (!isPaused) {
                progress = (progress + tickMs.toFloat() / totalMs).coerceAtMost(1f)
            }
            delay(tickMs)
        }
        goNext()
    }

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { PillSnackbarHost(snackbarHostState) }
    ) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount > 36f) {
                            onBack()
                        }
                    }
                }
        ) {
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)

            if (uiState.isLoading && currentItem == null) {
                CircularProgressIndicator(
                    color = colors.primaryEnd,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (currentGroup != null && currentItem != null) {
                // Media / Text Canvas
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(currentItem.id, currentGroupIndex, currentItemIndex) {
                            detectTapGestures(
                                onPress = {
                                    isHoldingPause = true
                                    tryAwaitRelease()
                                    isHoldingPause = false
                                },
                                onTap = { offset ->
                                    if (offset.x < widthPx * 0.32f) {
                                        goPrev()
                                    } else {
                                        goNext()
                                    }
                                }
                            )
                        }
                ) {
                    AnimatedContent(
                        targetState = currentItem,
                        contentKey = { it.id },
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(150))
                        },
                        label = "status_slide_transition"
                    ) { slideItem ->
                        when (slideItem.type) {
                            "text" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(statusBrushForKey(slideItem.bg))
                                        .padding(horizontal = 28.dp, vertical = 80.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = slideItem.text.orEmpty(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            "video" -> {
                                val mediaKey = slideItem.mediaKey.orEmpty()
                                val exoPlayer = remember(slideItem.id, mediaKey) {
                                    val okFactory = OkHttpDataSource.Factory(entryPoint.okHttpClient())
                                    val dsFactory = DefaultDataSource.Factory(context, okFactory)
                                    val uri = Uri.parse(MediaHelper.buildMediaRequestUrl(mediaKey))
                                    ExoPlayer.Builder(context)
                                        .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                                        .build()
                                        .apply {
                                            setMediaItem(MediaItem.fromUri(uri))
                                            prepare()
                                            playWhenReady = true
                                        }
                                }

                                LaunchedEffect(exoPlayer, isPaused) {
                                    exoPlayer.playWhenReady = !isPaused
                                }

                                DisposableEffect(exoPlayer) {
                                    val listener = object : Player.Listener {
                                        override fun onPlaybackStateChanged(playbackState: Int) {
                                            if (playbackState == Player.STATE_ENDED) {
                                                goNext()
                                            }
                                        }
                                    }
                                    exoPlayer.addListener(listener)
                                    onDispose {
                                        exoPlayer.removeListener(listener)
                                        exoPlayer.release()
                                    }
                                }

                                LaunchedEffect(exoPlayer, slideItem.id) {
                                    while (true) {
                                        val dur = exoPlayer.duration
                                        if (dur > 0) {
                                            progress = (exoPlayer.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
                                        }
                                        delay(50)
                                    }
                                }

                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = exoPlayer
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                            layoutParams = FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                AsyncImage(
                                    model = MediaHelper.buildMediaRequestUrl(slideItem.mediaKey.orEmpty()),
                                    contentDescription = "Foto status",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // Caption overlay for media statuses
                    if (currentItem.type != "text" && !currentItem.text.isNullOrBlank()) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.56f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 20.dp, vertical = 92.dp)
                        ) {
                            Text(
                                text = currentItem.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Top Scrim + Progress Segments + Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items.forEachIndexed { idx, _ ->
                            val segProgress = when {
                                idx < currentItemIndex -> 1f
                                idx == currentItemIndex -> progress
                                else -> 0f
                            }
                            LinearProgressIndicator(
                                progress = { segProgress },
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            name = currentGroup.displayName,
                            avatarKey = currentGroup.avatarKey,
                            size = 40.dp,
                            showOnlineDot = false
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (currentGroup.isMine) "Status Saya" else currentGroup.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                            Text(
                                text = TimeFormatters.formatBubbleTime(currentItem.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }

                        if (currentGroup.isMine) {
                            IconButton(
                                onClick = { confirmDeleteId = currentItem.id },
                                modifier = Modifier.testTag("delete_status_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Hapus status",
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("close_status_viewer")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Bottom Bar: Viewers count (mine) OR Quick Reply (others)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                            )
                        )
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    if (currentGroup.isMine) {
                        Surface(
                            onClick = { viewModel.openViewers(currentItem.id) },
                            shape = LNTheme.shapes.pill,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .testTag("status_viewers_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Visibility,
                                    contentDescription = "Penonton",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Dilihat oleh ${currentItem.viewsCount} orang",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { replyText = it },
                                placeholder = {
                                    Text("Balas status ${currentGroup.displayName}...", color = Color.White.copy(alpha = 0.7f))
                                },
                                singleLine = true,
                                shape = LNTheme.shapes.pill,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White.copy(alpha = 0.14f),
                                    unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                                    focusedBorderColor = Color.White.copy(alpha = 0.65f),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { isReplyFocused = it.isFocused }
                                    .testTag("status_reply_input")
                            )

                            IconButton(
                                onClick = {
                                    val text = replyText
                                    replyText = ""
                                    viewModel.replyToStatus(currentGroup.userId, currentItem, text)
                                },
                                enabled = replyText.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (replyText.isNotBlank()) colors.primaryStart else Color.White.copy(alpha = 0.18f)
                                    )
                                    .testTag("status_reply_send")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Kirim balasan",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Status tidak tersedia atau sudah kedaluwarsa",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = onBack) {
                        Text("Kembali", color = colors.primaryEnd)
                    }
                }
            }
        }
    }

    if (uiState.viewersForStatusId != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::closeViewers,
            sheetState = sheetState,
            containerColor = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Dilihat Oleh (${uiState.viewers.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                if (uiState.isLoadingViewers) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.primaryEnd)
                    }
                } else if (uiState.viewers.isEmpty()) {
                    Text(
                        text = "Belum ada yang melihat status ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.45f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(uiState.viewers, key = { it.id }) { viewer ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = viewer.displayName,
                                    avatarKey = viewer.avatarKey,
                                    size = 44.dp,
                                    showOnlineDot = false
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = viewer.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "@${viewer.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                                Text(
                                    text = TimeFormatters.formatBubbleTime(viewer.viewedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    confirmDeleteId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { confirmDeleteId = null },
            containerColor = colors.elevated,
            title = { Text("Hapus Status?", color = colors.textPrimary) },
            text = {
                Text(
                    "Status ini akan dihapus secara permanen untuk semua kontakmu.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteId = null
                        viewModel.deleteStatus(targetId, onDeletedAll = onBack)
                    }
                ) {
                    Text("Hapus", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteId = null }) {
                    Text("Batal", color = colors.textSecondary)
                }
            }
        )
    }
}
