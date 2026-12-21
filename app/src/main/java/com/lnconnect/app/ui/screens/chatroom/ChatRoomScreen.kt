package com.lnconnect.app.ui.screens.chatroom

import com.lnconnect.app.ui.components.glassStrokeBrush
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ListItem
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.delay
import com.lnconnect.app.ui.components.rememberDeviceAuth
import com.lnconnect.app.push.PushNotificationHelper
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.data.api.PeerUserDto
import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lnconnect.app.ui.components.AnimatedHeaderPhoto
import com.lnconnect.app.ui.components.HeaderStyle
import com.lnconnect.app.ui.components.StatusBarIconsForTheme
import com.lnconnect.app.ui.components.PersonalWallpaper
import androidx.compose.material.icons.rounded.Wallpaper
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.basicMarquee
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.data.media.LinkPreviewData
import com.lnconnect.app.data.media.LinkPreviewHelper
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.VoiceRecordState
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.components.TimeFormatters
import com.lnconnect.app.ui.components.TypingDotsIndicator
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.navigation.LNRoute
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    cameraResultPath: String? = null,
    cameraResultIsVideo: Boolean = false,
    cameraResultIsVideoNote: Boolean = false,
    onConsumeCameraResult: () -> Unit = {},
    onOpenCamera: (startVideoNote: Boolean) -> Unit = {},
    onOpenMediaViewer: (LNRoute.MediaViewer) -> Unit = {},
    onBack: () -> Unit,
    initialShowInfo: Boolean = false,
    onOpenChat: (String) -> Unit = {},
    viewModel: ChatRoomViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val builtInStickers by viewModel.builtInStickers.collectAsStateWithLifecycle()
    val customStickers by viewModel.customStickers.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showEmojiDrawer by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showWallpaperSheet by rememberSaveable { mutableStateOf(false) }
    remember { HeaderStyle.load(context); PersonalWallpaper.load(context) }
    // Header chat terang/gelap mengikuti tema: pastikan jam, sinyal, baterai tetap terbaca.
    StatusBarIconsForTheme()
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(initialShowInfo) }
    var showNewGroup by remember { mutableStateOf(false) }
    val lockedChats by ChatLockStore.locked.collectAsStateWithLifecycle()
    val unlockedChats by ChatLockStore.unlocked.collectAsStateWithLifecycle()
    val deviceAuth = rememberDeviceAuth()
    var stickerPreview by remember { mutableStateOf<Any?>(null) }
    val toastContext = androidx.compose.ui.platform.LocalContext.current
    var showStickerMakerSheet by remember { mutableStateOf(false) }
    var activeVideoLinkPreview by remember { mutableStateOf<LinkPreviewData?>(null) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.activity.compose.BackHandler(enabled = uiState.showInChatSearch) { viewModel.toggleInChatSearch(false) }
    androidx.activity.compose.BackHandler(enabled = showEmojiDrawer) { showEmojiDrawer = false }
    androidx.activity.compose.BackHandler(enabled = showInfo) { showInfo = false }
    androidx.activity.compose.BackHandler(enabled = activeVideoLinkPreview != null) { activeVideoLinkPreview = null }
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.onVisualMediaPicked(uri)
    }

    val groupAvatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.updateGroupAvatar(uri)
    }

    val stickerImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importStickerImage(uri)
    }

    val stickerZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importStickerZip(uri)
    }

    val stickerFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importStickerFiles(uris)
    }

    val stickerFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.importStickerFolder(uri)
    }

    val docLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            RecentFiles.remember(context, uri)
            viewModel.onDocumentPicked(uri)
        }
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            RecentFiles.remember(context, uri)
            viewModel.onAudioPicked(uri)
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.startVoiceRecording(locked = true)
        } else {
            scope.launch { snackbarHostState.showSnackbar("Izin mikrofon diperlukan untuk pesan suara.") }
        }
    }

    var pendingCallIsVideo by remember { mutableStateOf<Boolean?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val isVideo = pendingCallIsVideo ?: return@rememberLauncherForActivityResult
        pendingCallIsVideo = null
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val camOk = !isVideo || grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            viewModel.startPeerCall(isVideo)
        } else {
            viewModel.showInfoMessage(
                if (isVideo) "Izin mikrofon & kamera diperlukan untuk video call."
                else "Izin mikrofon diperlukan untuk panggilan suara."
            )
        }
    }

    val launchPeerCall: (Boolean) -> Unit = { isVideo ->
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (isVideo &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            viewModel.startPeerCall(isVideo)
        } else {
            pendingCallIsVideo = isVideo
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(cameraResultPath) {
        if (!cameraResultPath.isNullOrBlank()) {
            viewModel.onCameraCaptured(
                path = cameraResultPath,
                isVideo = cameraResultIsVideo,
                isVideoNote = cameraResultIsVideoNote
            )
            onConsumeCameraResult()
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onResumeRoom()
                Lifecycle.Event.ON_PAUSE -> viewModel.onPauseRoom()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onPauseRoom()
        }
    }

    val showScrollToBottom by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 2 }
    }

    val shouldLoadOlder by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            uiState.messages.isNotEmpty() && lastVisible >= uiState.messages.size - 5
        }
    }
    LaunchedEffect(shouldLoadOlder) {
        if (shouldLoadOlder && uiState.hasMoreOlder && !uiState.isLoadingOlder) {
            viewModel.loadOlderMessages()
        }
    }

    LaunchedEffect(uiState.messages.firstOrNull()?.id) {
        if (listState.firstVisibleItemIndex <= 2 && uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    val jumpToMessage: (String) -> Unit = { targetId ->
        val idx = uiState.messages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            scope.launch {
                listState.animateScrollToItem(idx)
                viewModel.highlightMessageTemporarily(targetId)
            }
        }
    }

    val chat = uiState.chat
    val isGroup = chat?.type == "group"

    if (uiState.chatId in lockedChats && uiState.chatId !in unlockedChats) {
        LockedChatGate(
            title = chat?.title.orEmpty(),
            onUnlock = {
                deviceAuth("Buka obrolan terkunci") {
                    ChatLockStore.unlock(uiState.chatId)
                    viewModel.onResumeRoom()
                }
            },
            onBack = onBack
        )
        return
    }

    // Cahaya latar diredam agar pesan lebih mudah dibaca
    AuroraBackground(intensity = 0.35f) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Wallpaper pribadi (hanya di HP ini) menimpa wallpaper berdua.
            val personalWallpaper = PersonalWallpaper.paths[uiState.chatId]
            val wallpaperModel: Any? = personalWallpaper?.let { java.io.File(it) }
                ?: chat?.wallpaperKey?.takeIf { it.isNotBlank() }?.let { MediaHelper.buildMediaRequestUrl(it) }
            wallpaperModel?.let { model ->
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(model)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = { PillSnackbarHost(snackbarHostState) },
                topBar = {
                    val picked = uiState.messages.filter { it.id in selected }.sortedBy { it.createdAt }
                    val one = picked.singleOrNull()
                    if (selected.isNotEmpty()) SelectionTopBar(
                        count = selected.size,
                        onClose = { selected = emptySet() },
                        onDelete = { showDeleteSelected = true },
                        onForward = {
                            viewModel.openForwardSelection(picked.filter { it.deletedAt == null && !it.viewOnce && it.type != "call" })
                            selected = emptySet()
                        },
                        onReply = one?.let { m -> { viewModel.setReplyTo(m); selected = emptySet() } },
                        onStar = one?.let { m -> { viewModel.toggleStarMessage(m); selected = emptySet() } },
                        onCopy = one?.takeIf { it.body.isNotBlank() && !it.viewOnce }?.let { m -> {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("LNConnect", m.body))
                            selected = emptySet()
                            scope.launch { snackbarHostState.showSnackbar("Pesan disalin") }
                            Unit
                        } },
                        onMore = one?.let { m -> { viewModel.openMessageActions(m); selected = emptySet() } },
                        onShare = picked.takeIf { list ->
                            list.isNotEmpty() && list.all {
                                it.deletedAt == null && !it.viewOnce &&
                                    it.type in setOf("image", "video", "audio", "file")
                            }
                        }?.let { list -> { viewModel.shareMessages(list); selected = emptySet() } }
                    ) else Surface(
                        // Header selebar layar yang menyatu dengan status bar (gaya aplikasi chat umum),
                        // tetap memakai kaca, foto header, dan efek animasi khas LNConnect.
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.ui.graphics.RectangleShape,
                        color = colors.glassBackground,
                        shadowElevation = if (colors.isDark) 6.dp else 2.dp
                    ) {
                        Box {
                        HeaderStyle.chatPhotos[uiState.chatId]?.let { path ->
                            AnimatedHeaderPhoto(path, HeaderStyle.effect, colors.background.copy(alpha = 0.45f), Modifier.matchParentSize())
                        }
                        Column(Modifier.statusBarsPadding()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier.testTag("chatroom_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = colors.textPrimary
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(LNTheme.shapes.small)
                                        .clickable(enabled = chat != null) { showInfo = true }
                                        .testTag("chatroom_profile_header")
                                        .padding(vertical = 2.dp)
                                ) {
                                    with(sharedTransitionScope) {
                                        UserAvatar(
                                            name = chat?.title ?: "Chat",
                                            avatarKey = chat?.peerAvatarKey,
                                            size = 40.dp,
                                            isOnline = !isGroup && chat?.peerOnline == true,
                                            showOnlineDot = !isGroup,
                                            modifier = Modifier.sharedElement(
                                                state = rememberSharedContentState(key = "avatar_${uiState.chatId}"),
                                                animatedVisibilityScope = animatedVisibilityScope
                                            )
                                        )
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                text = chat?.title ?: "Memuat...",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = com.lnconnect.app.ui.theme.PoppinsFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 16.sp,
                                                    lineHeight = 22.sp
                                                ),
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if ((chat?.disappearingSec ?: 0) > 0) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Timer,
                                                    contentDescription = "Pesan sementara aktif",
                                                    tint = colors.iconSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                        if (chat?.typingLabel != null) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TypingDotsIndicator(dotColor = colors.primaryEnd)
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = chat.typingLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.primaryEnd
                                                )
                                            }
                                        } else {
                                            val subtitle = when {
                                                chat == null -> ""
                                                isGroup -> "${chat.memberCount} anggota"
                                                else -> TimeFormatters.formatLastSeen(chat.peerOnline, chat.peerLastSeen)
                                            }
                                            Text(
                                                text = subtitle,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (!isGroup && chat?.peerOnline == true) colors.online else colors.textSecondary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Clip,
                                                // Jika teks terpotong (tertutup ikon telepon/video), gulir otomatis dengan halus.
                                                modifier = Modifier.basicMarquee(
                                                    iterations = Int.MAX_VALUE,
                                                    initialDelayMillis = 1200,
                                                    repeatDelayMillis = 1500,
                                                    velocity = 28.dp
                                                )
                                            )
                                        }
                                    }
                                }

                                if (!isGroup && chat?.peerUserId != null) {
                                    IconButton(
                                        onClick = { launchPeerCall(true) },
                                        modifier = Modifier.testTag("chatroom_video_call_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Videocam,
                                            contentDescription = "Panggilan video",
                                            tint = colors.iconSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { launchPeerCall(false) },
                                        modifier = Modifier.testTag("chatroom_voice_call_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Call,
                                            contentDescription = "Panggilan suara",
                                            tint = colors.iconPrimary
                                        )
                                    }
                                }

                                Box {
                                    IconButton(
                                        onClick = { showOverflowMenu = true },
                                        modifier = Modifier.testTag("chatroom_more_button")
                                    ) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu lainnya", tint = colors.iconSecondary)
                                    }
                                    DropdownMenu(
                                        expanded = showOverflowMenu,
                                        onDismissRequest = { showOverflowMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Cari") },
                                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.toggleInChatSearch(true)
                                            },
                                            modifier = Modifier.testTag("chatroom_search_button")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Bersihkan Chat") },
                                            leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showClearConfirm = true
                                            }
                                        )
                                        if (isGroup) {
                                            DropdownMenuItem(
                                                text = { Text("Info Grup") },
                                                leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    viewModel.openGroupInfo()
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Pesan Sementara") },
                                            leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.setShowDisappearingSheet(true)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                val badge = if (uiState.scheduledMessages.isNotEmpty()) " (${uiState.scheduledMessages.size})" else ""
                                                Text("Jadwalkan Pesan$badge")
                                            },
                                            leadingIcon = { Icon(Icons.Rounded.ScheduleSend, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.setShowScheduleSheet(true)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Wallpaper") },
                                            leadingIcon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showWallpaperSheet = true
                                            }
                                        )
                                        if (!isGroup && chat?.peerUserId != null) {
                                            DropdownMenuItem(
                                                text = { Text("Blokir Pengguna", color = colors.danger) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Rounded.Block,
                                                        contentDescription = null,
                                                        tint = colors.danger
                                                    )
                                                },
                                                onClick = {
                                                    showOverflowMenu = false
                                                    showBlockConfirm = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = uiState.showInChatSearch) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = uiState.inChatSearchQuery,
                                        onValueChange = viewModel::onInChatSearchQueryChange,
                                        placeholder = { Text("Cari di chat ini...", color = colors.textMuted) },
                                        singleLine = true,
                                        shape = LNTheme.shapes.pill,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = colors.elevated,
                                            unfocusedContainerColor = colors.elevated,
                                            focusedBorderColor = colors.primaryEnd,
                                            unfocusedBorderColor = colors.outline,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (uiState.inChatSearchHitIds.isNotEmpty()) {
                                        Text(
                                            text = "${uiState.activeSearchHitIndex + 1}/${uiState.inChatSearchHitIds.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.primaryEnd
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.stepSearchHit(1)?.let(jumpToMessage) },
                                        enabled = uiState.inChatSearchHitIds.isNotEmpty()
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Hasil sebelumnya", tint = colors.textPrimary)
                                    }
                                    IconButton(
                                        onClick = { viewModel.stepSearchHit(-1)?.let(jumpToMessage) },
                                        enabled = uiState.inChatSearchHitIds.isNotEmpty()
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Hasil berikutnya", tint = colors.textPrimary)
                                    }
                                    IconButton(onClick = { viewModel.toggleInChatSearch(false) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Tutup pencarian", tint = colors.textSecondary)
                                    }
                                }
                            }

                            if (!chat?.pinnedMessageId.isNullOrBlank()) {
                                Surface(
                                    onClick = { chat?.pinnedMessageId?.let(jumpToMessage) },
                                    color = colors.elevated.copy(alpha = 0.92f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.PushPin, contentDescription = null, tint = colors.iconPrimary, modifier = Modifier.size(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Pesan Disematkan", style = MaterialTheme.typography.labelSmall, color = colors.iconPrimary, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = chat?.pinnedMessageBody.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            AnimatedVisibility(visible = !uiState.isNetworkAvailable || uiState.socketState != SocketState.Connected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(colors.elevated)
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (!uiState.isNetworkAvailable) {
                                            "Offline — pesan yang dikirim akan masuk antrean otomatis"
                                        } else {
                                            "Menyinkronkan koneksi realtime..."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.warning
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (uiState.messages.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(spacing.xl),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = colors.glassBackground,
                                    shape = LNTheme.shapes.card,
                                    border = BorderStroke(1.dp, colors.glassBorderBrush)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(spacing.xl),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Belum ada pesan",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Kirim teks, foto, video, atau pesan suara pertamamu!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            val zone = remember { ZoneId.systemDefault() }
                            val messagesById = remember(uiState.messages) { uiState.messages.associateBy { it.id } }
                            LazyColumn(
                                state = listState,
                                reverseLayout = true,
                                // Ketuk area chat menutup panel emoji (tanpa menelan ketukan).
                                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        if (waitForUpOrCancellation(PointerEventPass.Initial) != null) showEmojiDrawer = false
                                    }
                                },
                                // Ekor bubble memakai ~8dp di dalam; 12dp di luar memberi napas ke tepi layar (badan bubble ~20dp dari tepi).
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                itemsIndexed(
                                    items = uiState.messages,
                                    key = { _, msg -> msg.id }
                                ) { index, msg ->
                                    val isOutgoing = msg.senderId == uiState.currentUserId
                                    val msgDate = Instant.ofEpochMilli(msg.createdAt).atZone(zone).toLocalDate()
                                    val olderMsg = uiState.messages.getOrNull(index + 1)
                                    val olderDate = olderMsg?.let {
                                        Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
                                    }
                                    val newerMsg = if (index > 0) uiState.messages.getOrNull(index - 1) else null
                                    val newerDate = newerMsg?.let {
                                        Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
                                    }
                                    val showDateHeader = olderMsg == null || msgDate != olderDate
                                    val sameSenderAbove = !showDateHeader &&
                                        olderMsg != null &&
                                        olderMsg.senderId == msg.senderId &&
                                        (msg.createdAt - olderMsg.createdAt) < 300_000L
                                    val sameSenderBelow = newerMsg != null &&
                                        newerDate == msgDate &&
                                        newerMsg.senderId == msg.senderId &&
                                        (newerMsg.createdAt - msg.createdAt) < 300_000L

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = tween(180),
                                                placementSpec = AppMotion.standardSpring()
                                            )
                                            .padding(
                                                top = if (sameSenderAbove) 0.dp else 5.dp,
                                                bottom = if (sameSenderBelow) 0.dp else 2.dp
                                            )
                                    ) {
                                        if (showDateHeader) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    color = colors.elevated.copy(alpha = 0.85f),
                                                    shape = LNTheme.shapes.pill,
                                                    border = BorderStroke(1.dp, colors.outline)
                                                ) {
                                                    Text(
                                                        text = TimeFormatters.formatDateSeparator(msg.createdAt),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textSecondary,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (msg.deletedAt != null) {
                                            RevokedMessageBubble(
                                                text = if (isOutgoing) "Pesan telah ditarik" else "${msg.senderName} menarik pesan",
                                                isOutgoing = isOutgoing,
                                                onDeleteForMe = { viewModel.deleteMessage(msg, forEveryone = false) }
                                            )
                                        } else {
                                        val replyTarget = msg.replyToId?.let { messagesById[it] }

                                        if (selected.size == 1 && msg.id in selected && msg.deletedAt == null) {
                                            Box(Modifier.fillMaxWidth().padding(bottom = 4.dp), Alignment.Center) {
                                                QuickReactionBar(
                                                    onReact = { viewModel.reactToMessage(msg.id, it); selected = emptySet() },
                                                    onMore = { viewModel.openMessageActions(msg); selected = emptySet() }
                                                )
                                            }
                                        }

                                        Box {
                                        SwipeToReplyBubble(
                                            message = msg,
                                            isGroupChat = isGroup,
                                            meta = viewModel.parseMediaMeta(msg.mediaMetaJson),
                                            replyTarget = replyTarget,
                                            replyTargetMeta = viewModel.parseMediaMeta(replyTarget?.mediaMetaJson),
                                            reactions = viewModel.parseReactions(msg.reactionsJson),
                                            playbackState = uiState.voicePlaybackState,
                                            isOutgoing = isOutgoing,
                                            isHighlighted = uiState.highlightedMessageId == msg.id,
                                            showTail = !sameSenderBelow,
                                            isGroupedTop = sameSenderAbove,
                                            isGroupedBottom = sameSenderBelow,
                                            onSwipeReply = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                viewModel.setReplyTo(msg)
                                            },
                                            onStickerClick = {
                                                stickerPreview = msg.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
                                                    ?: msg.mediaKey?.let { MediaHelper.buildMediaRequestUrl(it) }
                                            },
                                            onLongPress = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selected = setOf(msg.id)
                                            },
                                            onReactEmoji = { emoji ->
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.reactToMessage(msg.id, emoji)
                                            },
                                            onClickReplyQuote = jumpToMessage,
                                            onRetryFailed = { viewModel.retryMessage(msg.id) },
                                            onOpenMedia = { target ->
                                                val pathOrKey = target.localMediaPath
                                                    ?.takeIf { File(it).exists() }
                                                    ?: target.mediaKey
                                                    ?: return@SwipeToReplyBubble
                                                onOpenMediaViewer(
                                                    LNRoute.MediaViewer(
                                                        messageId = target.id,
                                                        type = target.type,
                                                        mediaKeyOrPath = pathOrKey,
                                                        senderName = target.senderName,
                                                        caption = target.body,
                                                        isViewOnce = target.viewOnce,
                                                        isIncoming = target.senderId != uiState.currentUserId,
                                                        isVideoNote = target.type == "video" &&
                                                            viewModel.parseMediaMeta(target.mediaMetaJson)?.isVideoNote == true,
                                                        chatId = uiState.chatId
                                                    )
                                                )
                                            },
                                            onToggleVoice = viewModel::togglePlayVoiceNote,
                                            onSeekVoice = viewModel::seekVoiceNote,
                                            onCycleSpeed = viewModel::cycleVoiceSpeed,
                                            onOpenDocument = viewModel::openDocumentMessage,
                                            onDownloadDocument = viewModel::downloadDocumentMessage,
                                            onOpenWebLink = { url ->
                                                // Android otomatis membuka aplikasi yang menangani link ini
                                                // (YouTube, TikTok, Instagram, Vimeo). Jika tidak ada aplikasinya,
                                                // link dibuka di browser.
                                                val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                runCatching { context.startActivity(viewIntent) }
                                                    .onFailure {
                                                        runCatching {
                                                            context.startActivity(
                                                                Intent.createChooser(viewIntent, "Buka dengan").apply {
                                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                }
                                                            )
                                                        }
                                                    }
                                            },
                                            onPlayVideoLink = { preview ->
                                                activeVideoLinkPreview = preview
                                            }
                                        )
                                        if (selected.isNotEmpty()) {
                                            val toggle = { selected = if (msg.id in selected) selected - msg.id else selected + msg.id }
                                            Box(
                                                Modifier
                                                    .matchParentSize()
                                                    .background(if (msg.id in selected) colors.primaryEnd.copy(alpha = 0.18f) else Color.Transparent)
                                                    .combinedClickable(onClick = toggle, onLongClick = toggle)
                                            )
                                        }
                                        }
                                        }
                                    }
                                }

                                if (uiState.isLoadingOlder) {
                                    item(key = "loading_older") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = colors.primaryEnd,
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.isPreparingMedia) {
                            Surface(
                                color = colors.elevated.copy(alpha = 0.94f),
                                shape = LNTheme.shapes.pill,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(color = colors.primaryEnd, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Text("Memproses media...", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = scaleIn(initialScale = 0.78f, animationSpec = AppMotion.snappySpring()) + fadeIn(tween(180)),
                            exit = scaleOut(targetScale = 0.78f, animationSpec = tween(140)) + fadeOut(tween(140)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 12.dp)
                        ) {
                            SmallFloatingActionButton(
                                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                                containerColor = colors.elevated,
                                contentColor = colors.iconPrimary,
                                shape = CircleShape
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Ke bawah")
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = uiState.replyTo != null || uiState.editingMessage != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val reply = uiState.replyTo
                        val editing = uiState.editingMessage
                        if (reply != null || editing != null) {
                            Surface(
                                color = colors.elevated,
                                border = BorderStroke(1.dp, colors.glassBorderBrush),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                shape = LNTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (editing != null) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, tint = colors.iconPrimary, modifier = Modifier.size(18.dp))
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(32.dp)
                                                .background(colors.primaryBrush, CircleShape)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (editing != null) "Mengedit pesan" else "Membalas ${reply?.senderName.orEmpty()}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.iconPrimary
                                        )
                                        Text(
                                            text = editing?.body
                                                ?: replyPreviewText(reply, viewModel.parseMediaMeta(reply?.mediaMetaJson), null),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (editing == null) {
                                        ReplyThumbnail(reply, viewModel.parseMediaMeta(reply?.mediaMetaJson))
                                    }
                                    IconButton(
                                        onClick = {
                                            if (editing != null) viewModel.cancelEditMessage()
                                            else viewModel.setReplyTo(null)
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Batal", tint = colors.textSecondary)
                                    }
                                }
                            }
                        }
                    }

                    val draftUrl = remember(uiState.inputText) {
                        LinkPreviewHelper.extractFirstUrl(uiState.inputText)
                            ?.takeIf { it.substringAfter("://").substringBefore('/').contains('.') }
                    }
                    var dismissedDraftUrl by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(uiState.inputText.isBlank()) {
                        if (uiState.inputText.isBlank()) dismissedDraftUrl = null
                    }
                    AnimatedVisibility(
                        visible = draftUrl != null && draftUrl != dismissedDraftUrl &&
                            !uiState.voiceRecordState.isRecording
                    ) {
                        draftUrl?.let { link ->
                            ComposerLinkPreview(
                                url = link,
                                onDismiss = { dismissedDraftUrl = link },
                                onPlay = { activeVideoLinkPreview = it }
                            )
                        }
                    }

                    if (uiState.voiceRecordState.isRecording) {
                        VoiceRecordingBar(
                            state = uiState.voiceRecordState,
                            onTogglePause = viewModel::togglePauseVoiceRecording,
                            onCancel = viewModel::cancelVoiceRecording,
                            onSend = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.sendVoiceRecording()
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            OutlinedTextField(
                                value = uiState.inputText,
                                onValueChange = viewModel::onInputChange,
                                placeholder = { Text("Tulis pesan...", color = colors.textMuted) },
                                leadingIcon = {
                                    IconButton(onClick = {
                                        if (!showEmojiDrawer) focusManager.clearFocus()
                                        showEmojiDrawer = !showEmojiDrawer
                                    }) {
                                        Icon(
                                            imageVector = if (showEmojiDrawer) Icons.Rounded.Keyboard else Icons.Rounded.EmojiEmotions,
                                            contentDescription = "Emoji",
                                            tint = colors.iconPrimary
                                        )
                                    }
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // Ikon kamera menyempit & memudar ke samping saat mengetik,
                                        // sehingga kolom ketik jadi lebih lebar; muncul lagi saat kosong.
                                        AnimatedVisibility(
                                            visible = uiState.inputText.isEmpty(),
                                            enter = fadeIn(tween(180)) +
                                                expandHorizontally(tween(240), expandFrom = Alignment.End),
                                            exit = fadeOut(tween(140)) +
                                                shrinkHorizontally(tween(240), shrinkTowards = Alignment.End)
                                        ) {
                                            IconButton(
                                                onClick = { onOpenCamera(false) },
                                                modifier = Modifier.testTag("chatroom_camera_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PhotoCamera,
                                                    contentDescription = "Buka kamera (foto, video, catatan video)",
                                                    tint = colors.iconSecondary
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { showAttachSheet = true },
                                            modifier = Modifier.testTag("chatroom_attach_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AttachFile,
                                                contentDescription = "Lampirkan media",
                                                tint = colors.iconSecondary
                                            )
                                        }
                                    }
                                },
                                singleLine = false,
                                maxLines = 5,
                                shape = LNTheme.shapes.card,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Default
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = colors.glassBackground,
                                    unfocusedContainerColor = colors.glassBackground,
                                    focusedBorderColor = colors.primaryEnd.copy(alpha = 0.7f),
                                    unfocusedBorderColor = colors.outline,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) showEmojiDrawer = false }
                                    .testTag("chatroom_message_input")
                            )

                            Spacer(Modifier.width(8.dp))

                            val hasText = uiState.inputText.isNotBlank()
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(colors.primaryBrush)
                                    .combinedClickable(
                                        onClick = {
                                            if (hasText) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.sendMessage()
                                            } else {
                                                val granted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (granted) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    viewModel.startVoiceRecording(locked = true)
                                                } else {
                                                    micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.setShowScheduleSheet(true)
                                        }
                                    )
                                    .testTag(if (hasText) "chatroom_send_button" else "chatroom_mic_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = hasText,
                                    transitionSpec = {
                                        (scaleIn(initialScale = 0.65f, animationSpec = AppMotion.snappySpring()) + fadeIn(tween(140)))
                                            .togetherWith(scaleOut(targetScale = 0.65f, animationSpec = tween(110)) + fadeOut(tween(110)))
                                    },
                                    label = "mic_send_morph"
                                ) { sending ->
                                    Icon(
                                        imageVector = if (sending) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                                        contentDescription = if (sending) "Kirim pesan (tahan untuk jadwalkan)" else "Rekam pesan suara",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showEmojiDrawer) {
                        EmojiStickerPanel(
                            builtInStickers = builtInStickers,
                            customStickers = customStickers,
                            onPickEmoji = viewModel::appendEmoji,
                            onBackspace = viewModel::deleteLastCharacter,
                            onSendSticker = { sticker ->
                                viewModel.sendSticker(sticker)
                            },
                            onOpenStickerMaker = {
                                showStickerMakerSheet = true
                            },
                            onImportStickerImage = {
                                stickerImageLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onImportStickerZip = {
                                stickerZipLauncher.launch(
                                    arrayOf(
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "application/octet-stream",
                                        "*/*"
                                    )
                                )
                            },
                            onImportStickerFiles = {
                                stickerFilesLauncher.launch(arrayOf("image/webp", "image/png", "image/gif"))
                            },
                            onImportStickerFolder = {
                                // Petunjuk awal ke folder stiker WhatsApp; sebagian HP mengabaikannya.
                                stickerFolderLauncher.launch(
                                    android.provider.DocumentsContract.buildDocumentUri(
                                        "com.android.externalstorage.documents",
                                        "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers"
                                    )
                                )
                            },
                            onDeleteCustomSticker = viewModel::deleteCustomSticker
                        )
                    }
                }
            }
        }
    }

    if (showBlockConfirm) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Blokir ${chat?.title ?: "Pengguna"}?") },
            text = {
                Text("Pengguna ini tidak akan bisa mengirim pesan atau menelepon Anda. Anda dapat membuka blokir kapan saja di Pengaturan.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockConfirm = false
                        viewModel.blockPeerUser(onBlocked = onBack)
                    }
                ) {
                    Text("Blokir", color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showAttachSheet) {
        AttachmentPickerSheet(
            onDismiss = { showAttachSheet = false },
            onPickGallery = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            },
            onOpenCamera = { onOpenCamera(false) },
            onOpenVideoNote = { onOpenCamera(true) },
            onPickDocument = { docLauncher.launch(arrayOf("*/*")) },
            onPickAudio = { audioLauncher.launch(arrayOf("audio/*", "application/ogg", "application/x-flac")) },
            onPickRecent = { recent ->
                if (recent.isAudio) viewModel.onAudioPicked(recent.uri) else viewModel.onDocumentPicked(recent.uri)
            }
        )
    }

    stickerPreview?.let { source ->
        ModalBottomSheet(onDismissRequest = { stickerPreview = null }) {
            val done: (String) -> Unit = { android.widget.Toast.makeText(toastContext, it, android.widget.Toast.LENGTH_SHORT).show() }
            coil.compose.AsyncImage(source, "Stiker", Modifier.size(180.dp).align(Alignment.CenterHorizontally))
            listOf(true to "Tambah ke favorit", false to "Tambah ke koleksi stiker").forEach { (favorite, label) ->
                ListItem(headlineContent = { Text(label) }, modifier = Modifier.clickable {
                    viewModel.saveReceivedSticker(source, favorite, done)
                    stickerPreview = null
                })
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showStickerMakerSheet) {
        StickerMakerSheet(
            onDismiss = { showStickerMakerSheet = false },
            onSaveOnly = { uri, caption, shape, colorArgb ->
                showStickerMakerSheet = false
                viewModel.createCustomSticker(uri, caption, shape, colorArgb, sendImmediately = false)
            },
            onSaveAndSend = { uri, caption, shape, colorArgb ->
                showStickerMakerSheet = false
                viewModel.createCustomSticker(uri, caption, shape, colorArgb, sendImmediately = true)
            }
        )
    }

    activeVideoLinkPreview?.let { preview ->
        VideoLinkPlayerDialog(
            preview = preview,
            onDismiss = { activeVideoLinkPreview = null }
        )
    }

    val draft = uiState.pendingAttachment
    if (draft != null) {
        PendingAttachmentSheet(
            draft = draft,
            onCaptionChange = viewModel::updateAttachmentCaption,
            onToggleViewOnce = viewModel::toggleAttachmentViewOnce,
            onCancel = viewModel::cancelAttachment,
            onSend = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                viewModel.sendPendingAttachment()
            }
        )
    }

    if (showDeleteSelected) {
        val picked = uiState.messages.filter { it.id in selected }
        val canAll = picked.singleOrNull()?.let {
            it.deletedAt == null && (it.senderId == uiState.currentUserId || (isGroup && chat?.myRole == "admin"))
        } == true
        fun remove(forEveryone: Boolean) {
            picked.forEach { viewModel.deleteMessage(it, forEveryone) }
            selected = emptySet()
            showDeleteSelected = false
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteSelected = false },
            title = { Text("Hapus ${picked.size} pesan?") },
            confirmButton = {
                androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.End) {
                    if (canAll) androidx.compose.material3.TextButton({ remove(true) }) { Text("Hapus untuk semua orang") }
                    androidx.compose.material3.TextButton({ remove(false) }) { Text("Hapus untuk saya") }
                    androidx.compose.material3.TextButton({ showDeleteSelected = false }) { Text("Batal") }
                }
            }
        )
    }
    if (showWallpaperSheet) {
        WallpaperSheet(
            chatId = uiState.chatId,
            hasWallpaper = !chat?.wallpaperKey.isNullOrBlank(),
            onSetWallpaper = viewModel::setWallpaper,
            onRemoveWallpaper = viewModel::removeWallpaper,
            onMessage = viewModel::showInfoMessage,
            onDismiss = { showWallpaperSheet = false }
        )
    }

    if (showClearConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Bersihkan chat?") },
            text = { Text("Semua pesan dan media chat ini akan dihapus dari HP kamu.") },
            confirmButton = {
                androidx.compose.material3.TextButton({ viewModel.clearChat(); showClearConfirm = false }) { Text("Bersihkan") }
            },
            dismissButton = { androidx.compose.material3.TextButton({ showClearConfirm = false }) { Text("Batal") } }
        )
    }
    val actionMsg = uiState.selectedActionMessage
    if (actionMsg != null) {
        MessageActionSheet(
            message = actionMsg,
            isOutgoing = actionMsg.senderId == uiState.currentUserId,
            isGroupAdmin = isGroup && chat?.myRole == "admin",
            onDismiss = viewModel::dismissMessageActions,
            onReact = { emoji -> viewModel.reactToMessage(actionMsg.id, emoji) },
            onReply = {
                viewModel.dismissMessageActions()
                viewModel.setReplyTo(actionMsg)
            },
            onCopy = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("LNConnect", actionMsg.body))
                viewModel.dismissMessageActions()
                scope.launch { snackbarHostState.showSnackbar("Teks disalin") }
            },
            onEdit = { viewModel.startEditMessage(actionMsg) },
            onTogglePin = { viewModel.togglePinMessage(actionMsg) },
            onToggleStar = { viewModel.toggleStarMessage(actionMsg) },
            onForward = { viewModel.openForwardPicker(actionMsg) },
            onDeleteForMe = { viewModel.deleteMessage(actionMsg, forEveryone = false) },
            onDeleteForEveryone = { viewModel.deleteMessage(actionMsg, forEveryone = true) },
            onAskAi = { viewModel.openAskAi(actionMsg) }
        )
    }

    val askAiState by viewModel.askAi.collectAsStateWithLifecycle()
    askAiState?.let { ai ->
        AskAiSheet(
            state = ai,
            onDismiss = viewModel::dismissAskAi,
            onModeSelected = viewModel::askAiWithMode,
            onCustomQuestion = viewModel::askAiCustom,
            onRetry = viewModel::retryAskAi,
            onSend = viewModel::sendAskAiAnswer,
            onCopied = { scope.launch { snackbarHostState.showSnackbar("Jawaban disalin") } }
        )
    }

    if (uiState.forwardingMessage != null) {
        ForwardPickerSheet(
            chats = uiState.allChats,
            onDismiss = viewModel::dismissForwardPicker,
            onForward = viewModel::forwardMessageTo
        )
    }

    val infoChat = chat
    if (showInfo && infoChat != null) {
        ChatInfoScreen(
            chat = infoChat,
            messages = uiState.messages,
            isLocked = uiState.chatId in lockedChats,
            snackbarHostState = snackbarHostState,
            onBack = { showInfo = false },
            onCall = launchPeerCall,
            onSearch = {
                showInfo = false
                viewModel.toggleInChatSearch(true)
            },
            onOpenMedia = { target ->
                val pathOrKey = target.localMediaPath?.takeIf { File(it).exists() } ?: target.mediaKey
                if (pathOrKey != null) {
                    onOpenMediaViewer(
                        LNRoute.MediaViewer(
                            messageId = target.id,
                            type = target.type,
                            mediaKeyOrPath = pathOrKey,
                            senderName = target.senderName,
                            caption = target.body,
                            isViewOnce = false,
                            isIncoming = target.senderId != uiState.currentUserId,
                            isVideoNote = target.type == "video" &&
                                viewModel.parseMediaMeta(target.mediaMetaJson)?.isVideoNote == true,
                            chatId = uiState.chatId
                        )
                    )
                }
            },
            onOpenDocument = viewModel::openDocumentMessage,
            parseMeta = viewModel::parseMediaMeta,
            onDisappearing = { viewModel.setShowDisappearingSheet(true) },
            onToggleLock = { enable ->
                val started = deviceAuth(if (enable) "Kunci obrolan ini" else "Buka kunci obrolan") {
                    ChatLockStore.setLocked(uiState.chatId, enable)
                    if (enable) PushNotificationHelper.clearChatNotifications(context, uiState.chatId)
                }
                if (!started) viewModel.showInfoMessage("Aktifkan kunci layar (PIN/sidik jari) di HP dulu.")
            },
            onCreateGroup = { showNewGroup = true },
            onGroupInfo = viewModel::openGroupInfo
        )
    }

    if (showNewGroup && infoChat?.peerUserId != null) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf(emptyList<PeerUserDto>()) }
        var searching by remember { mutableStateOf(false) }
        LaunchedEffect(query) {
            if (query.trim().length < 2) {
                results = emptyList()
                searching = false
            } else {
                searching = true
                delay(300)
                results = viewModel.searchPeers(query.trim())
                searching = false
            }
        }
        CreateGroupSheet(
            searchQuery = query,
            searchResults = results,
            isSearching = searching,
            errorMessage = null,
            onQueryChange = { query = it },
            onDismiss = { showNewGroup = false },
            onCreateGroup = { title, ids ->
                showNewGroup = false
                viewModel.createGroupWith(title, ids, onOpenChat)
            },
            initialMembers = listOf(
                PeerUserDto(
                    id = infoChat.peerUserId,
                    username = infoChat.peerUsername.orEmpty(),
                    displayName = infoChat.peerDisplayName ?: infoChat.title,
                    avatarKey = infoChat.peerAvatarKey
                )
            )
        )
    }

    if (uiState.showDisappearingSheet) {
        DisappearingPickerSheet(
            currentSec = chat?.disappearingSec ?: 0,
            onDismiss = { viewModel.setShowDisappearingSheet(false) },
            onSelect = viewModel::updateDisappearingSec
        )
    }

    if (uiState.showScheduleSheet) {
        ScheduleMessageSheet(
            initialBody = uiState.inputText,
            pendingList = uiState.scheduledMessages,
            onDismiss = { viewModel.setShowScheduleSheet(false) },
            onSchedule = viewModel::scheduleCurrentOrCustomMessage,
            onCancelScheduled = viewModel::cancelScheduledMessage
        )
    }

    if (uiState.showGroupInfoSheet) {
        GroupInfoSheet(
            detail = uiState.groupDetail,
            currentUserId = uiState.currentUserId,
            isBusy = uiState.isGroupBusy,
            memberSearchQuery = uiState.groupMemberSearchQuery,
            memberSearchResults = uiState.groupMemberSearchResults,
            onSearchMemberChange = viewModel::onGroupMemberSearchQueryChange,
            onAddMember = viewModel::addGroupMember,
            onChangeAvatar = {
                groupAvatarLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onSaveTitle = viewModel::updateGroupTitle,
            onOpenDisappearing = {
                viewModel.closeGroupInfo()
                viewModel.setShowDisappearingSheet(true)
            },
            onToggleAdmin = viewModel::toggleMemberRole,
            onKickMember = { mid -> viewModel.removeOrLeaveGroup(mid, isSelf = false, onLeftGroup = onBack) },
            onLeaveGroup = { viewModel.removeOrLeaveGroup(uiState.currentUserId, isSelf = true, onLeftGroup = onBack) },
            onDismiss = viewModel::closeGroupInfo
        )
    }
}

@Composable
private fun VoiceRecordingBar(
    state: VoiceRecordState,
    onTogglePause: () -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val colors = LNTheme.colors
    val recTransition = rememberInfiniteTransition(label = "rec_pulse")
    val recAlpha by recTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_alpha"
    )

    Surface(
        color = colors.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, colors.glassHighlightBrush),
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onCancel, modifier = Modifier.testTag("voice_cancel_button")) {
                Icon(Icons.Rounded.Delete, contentDescription = "Hapus rekaman", tint = colors.danger)
            }

            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(if (state.isPaused) 1f else recAlpha)
                    .clip(CircleShape)
                    .background(if (state.isPaused) colors.warning else colors.danger)
            )
            Text(
                text = MediaHelper.formatDuration(state.elapsedMs),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
            ) {
                val amps = state.amplitudes.ifEmpty { listOf(15, 22, 18, 25) }
                val count = amps.size.coerceAtLeast(1)
                val slot = size.width / count.toFloat()
                val bw = (slot * 0.55f).coerceIn(2f, 6f)
                amps.forEachIndexed { idx, amp ->
                    val h = (size.height * (amp / 100f)).coerceAtLeast(4f)
                    drawRoundRect(
                        color = colors.iconPrimary,
                        topLeft = Offset(idx * slot, (size.height - h) / 2f),
                        size = Size(bw, h),
                        cornerRadius = CornerRadius(bw / 2f, bw / 2f)
                    )
                }
            }

            IconButton(onClick = onTogglePause) {
                Icon(
                    imageVector = if (state.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (state.isPaused) "Lanjutkan rekam" else "Jeda rekam",
                    tint = colors.textPrimary
                )
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.primaryBrush)
                    .clickable { onSend() }
                    .testTag("voice_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Kirim pesan suara", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}
