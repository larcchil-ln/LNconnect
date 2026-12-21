package com.lnconnect.app.ui.screens.home

import androidx.compose.runtime.collectAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.ui.graphics.drawscope.rotate

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloat

import com.lnconnect.app.ui.components.AvatarCropDialog
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.platform.LocalLayoutDirection
import com.lnconnect.app.ui.components.UserAvatar
import com.lnconnect.app.ui.theme.LocalBottomBarInset
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lnconnect.app.ui.components.HeaderStyle
import com.lnconnect.app.ui.screens.call.HeaderCallPill
import com.lnconnect.app.ui.screens.call.rememberHeaderCallVisible
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.LNConnectLogo
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.screens.calls.CallsPane
import com.lnconnect.app.ui.screens.chatlist.ChatListPane
import com.lnconnect.app.ui.screens.chatlist.ChatListViewModel
import com.lnconnect.app.ui.screens.settings.ProfileSettingsPane
import com.lnconnect.app.ui.screens.status.StatusPane
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private data class HomeNavTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenChat: (String) -> Unit,
    onOpenChatInfo: (String) -> Unit,
    onOpenStatusViewer: (String) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenAi: () -> Unit,
    onLoggedOut: () -> Unit,
    /** Layout tablet dua panel: paksa NavigationRail walau panel daftar chat sempit. */
    forceRail: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel(),
    chatListViewModel: ChatListViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val tabs = remember {
        listOf(
            HomeNavTab(R.string.nav_chat, LnNavIcons.ChatActive, LnNavIcons.Chat, "nav_chat"),
            HomeNavTab(R.string.nav_status, LnNavIcons.StatusActive, LnNavIcons.Status, "nav_status"),
            HomeNavTab(R.string.nav_calls, LnNavIcons.CallsActive, LnNavIcons.Calls, "nav_calls")
        )
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val selectedTab = pagerState.currentPage

    var showProfile by rememberSaveable { mutableStateOf(false) }
    // Titik jangkar robot LN AI: tepat di atas tombol chat baru (diukur dari layar).
    var robotAnchor by remember { mutableStateOf<Offset?>(null) }
    val hazeState = remember { HazeState() }

    val context = LocalContext.current
    var cropUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (com.lnconnect.app.data.media.rawAvatarType(context, uri) != null) viewModel.uploadAvatar(uri)
            else cropUri = uri
        }
    }
    var showAvatarSource by remember { mutableStateOf(false) }
    if (showAvatarSource) {
        val builtIn by viewModel.builtInStickers.collectAsState()
        val custom by viewModel.customStickers.collectAsState()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAvatarSource = false },
            title = { androidx.compose.material3.Text("Foto profil") },
            text = {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                    modifier = androidx.compose.ui.Modifier.height(280.dp)
                ) {
                    val stickers = custom + builtIn
                    items(stickers.size) { index ->
                        coil.compose.AsyncImage(
                            model = stickers[index].file,
                            contentDescription = stickers[index].label,
                            modifier = androidx.compose.ui.Modifier.size(64.dp).clickable {
                                showAvatarSource = false
                                viewModel.uploadAvatar(android.net.Uri.fromFile(stickers[index].file))
                            }
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showAvatarSource = false
                    avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                }) { androidx.compose.material3.Text("Galeri / GIF") }
            }
        )
    }
    cropUri?.let { source ->
        AvatarCropDialog(source, onDismiss = { cropUri = null }) {
            cropUri = null
            viewModel.uploadAvatar(it)
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = selectedTab != 0) {
        scope.launch {
            pagerState.animateScrollToPage(
                0,
                animationSpec = AppMotion.standardSpring()
            )
        }
    }

    val selectTab: (Int) -> Unit = { idx ->
        if (idx != pagerState.currentPage) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            scope.launch {
                pagerState.animateScrollToPage(
                    idx,
                    animationSpec = AppMotion.standardSpring()
                )
            }
        }
    }

    AuroraBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = forceRail || maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = colors.surface.copy(alpha = 0.88f),
                        contentColor = colors.textPrimary,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Spacer(Modifier.height(16.dp))
                        tabs.forEachIndexed { index, tab ->
                            val selected = index == selectedTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(index) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = colors.iconPrimary,
                                    indicatorColor = colors.primaryStart,
                                    unselectedIconColor = colors.textSecondary,
                                    unselectedTextColor = colors.textSecondary
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    snackbarHost = { PillSnackbarHost(snackbarHostState) },
                    floatingActionButton = {
                        Column(horizontalAlignment = Alignment.End) {
                        // Penanda posisi bawaan robot LN AI (robot aslinya digambar di lapisan atas layar).
                        Box(
                            Modifier
                                .padding(end = 4.dp)
                                .size(48.dp)
                                .onGloballyPositioned { robotAnchor = it.positionInRoot() }
                        )
                        if (selectedTab == 0) Spacer(Modifier.height(12.dp))
                        AnimatedVisibility(
                            visible = selectedTab == 0,
                            enter = scaleIn(
                                initialScale = 0.72f,
                                animationSpec = AppMotion.snappySpring()
                            ) + fadeIn(tween(180)),
                            exit = scaleOut(
                                targetScale = 0.72f,
                                animationSpec = tween(150)
                            ) + fadeOut(tween(140))
                        ) {
                            FloatingActionButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    chatListViewModel.openNewChatSheet(true)
                                },
                                containerColor = colors.accent,
                                contentColor = if (colors.isDark) Color.Black else Color.White,
                                shape = RoundedCornerShape(22.dp),
                                elevation = FloatingActionButtonDefaults.elevation(
                                    defaultElevation = 8.dp,
                                    pressedElevation = 12.dp
                                ),
                                modifier = Modifier.testTag("fab_new_chat")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddComment,
                                    contentDescription = "Chat Baru"
                                )
                            }
                        }
                        }
                    },
                    topBar = {
                        PremiumHeader(
                            sharedTransitionScope = sharedTransitionScope,
                            animatedVisibilityScope = animatedVisibilityScope,
                            tabLabel = stringResource(tabs[selectedTab].labelRes),
                            displayName = uiState.user?.displayName,
                            username = uiState.user?.username,
                            socketState = uiState.socketState,
                            avatarKey = uiState.user?.avatarKey,
                            onOpenProfile = { showProfile = true },
                            onOpenAi = onOpenAi,
                            callPillEnabled = !showProfile
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            FloatingPillBottomBar(
                                hazeState = hazeState,
                                tabs = tabs,
                                currentPage = pagerState.currentPage,
                                pageOffsetFraction = pagerState.currentPageOffsetFraction,
                                chatUnread = uiState.totalUnread,
                                onSelect = selectTab
                            )
                        }
                    }
                ) { innerPadding ->
                    val direction = LocalLayoutDirection.current
                    CompositionLocalProvider(LocalBottomBarInset provides innerPadding.calculateBottomPadding()) {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 2,
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(hazeState)
                                .padding(
                                    start = innerPadding.calculateStartPadding(direction),
                                    top = innerPadding.calculateTopPadding(),
                                    end = innerPadding.calculateEndPadding(direction)
                                )
                        ) { page ->
                        when (page) {
                            0 -> ChatListPane(
                                sharedTransitionScope = sharedTransitionScope,
                                animatedVisibilityScope = animatedVisibilityScope,
                                onOpenChat = onOpenChat,
                                onOpenChatInfo = onOpenChatInfo,
                                onShowSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                viewModel = chatListViewModel
                            )
                            1 -> StatusPane(
                                onOpenStatusViewer = onOpenStatusViewer,
                                onShowSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                            else -> CallsPane(
                                onShowSnackbar = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                        }
                    }
                }
            }

            DraggableLnAiRobot(
                anchor = robotAnchor,
                screenWidthPx = constraints.maxWidth,
                screenHeightPx = constraints.maxHeight,
                onOpenAi = onOpenAi
            )

            AnimatedVisibility(
                visible = showProfile,
                enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(180))
            ) {
                BackHandler { showProfile = false }
                Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
                    AuroraBackground {
                        Box(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { showProfile = false }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali", tint = colors.textPrimary)
                                    }
                                    Text(
                                        text = stringResource(R.string.nav_profile),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = colors.textPrimary
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = spacing.base, vertical = spacing.sm),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                ProfileSettingsPane(
                                    uiState = uiState,
                                    onChangeAvatar = {
                                        showAvatarSource = true
                                    },
                                    onSelectTheme = viewModel::setThemeMode,
                                    onSelectAccent = viewModel::setAccentPreset,
                                    onToggleDynamicColor = viewModel::setDynamicColor,
                                    onOpenPrivacy = onOpenPrivacy,
                                    onOpenBlockedUsers = onOpenBlockedUsers,
                                    onOpenSessions = onOpenSessions,
                                    onShowSnackbar = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                    onLogout = { viewModel.logout(onLoggedOut) }
                                )
                                    Spacer(Modifier.height(spacing.xxl))
                                }
                            }
                            PillSnackbarHost(
                                snackbarHostState,
                                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun currentHour(): Int =
    java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

private fun greetingForHour(hour: Int): String = when (hour) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..17 -> "Selamat sore"
    else -> "Selamat malam"
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PremiumHeader(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    tabLabel: String,
    displayName: String?,
    username: String?,
    socketState: SocketState,
    avatarKey: String?,
    onOpenProfile: () -> Unit,
    onOpenAi: () -> Unit,
    callPillEnabled: Boolean
) {
    val colors = LNTheme.colors
    val context = LocalContext.current
    remember { HeaderStyle.load(context) }
    val style = HeaderStyle.value
    val photo = style.removePrefix("photo:").takeIf { style.startsWith("photo:") }
    val gradient = HeaderStyle.presets.firstOrNull { it.first == style }?.second
        ?: listOf(colors.primaryStart, colors.primaryEnd)

    var hour by remember { mutableStateOf(currentHour()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            hour = currentHour()
        }
    }
    val greeting = greetingForHour(hour)
    val firstName = displayName
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.firstOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: username?.takeIf { it.isNotBlank() }
        ?: "Teman"

    val callVisible = rememberHeaderCallVisible(callPillEnabled)
    val headerShape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
    var headerSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .background(Brush.linearGradient(gradient))
            .onSizeChanged { headerSize = it }
    ) {
    if (photo != null) {
        com.lnconnect.app.ui.components.AnimatedHeaderPhoto(
            photo, HeaderStyle.effect, Color.Black.copy(alpha = 0.42f), Modifier.matchParentSize()
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.92f, 0f),
                        radius = size.width * 0.85f
                    )
                )
            }
            .statusBarsPadding()
            .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                with(sharedTransitionScope) {
                    LNConnectLogo(
                        size = 34.dp,
                        glowAlpha = 0.18f,
                        modifier = Modifier.sharedElement(
                            state = rememberSharedContentState(key = "ln_brand_logo"),
                            animatedVisibilityScope = animatedVisibilityScope
                        ),
                        contentDescriptionText = stringResource(R.string.cd_app_logo)
                    )
                }
                HeaderCallPill(enabled = callPillEnabled, modifier = Modifier.weight(1f, fill = false))
            }
            val profileLabel = stringResource(R.string.nav_profile)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            AskLnAiButton(onClick = onOpenAi, compact = callVisible)
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    .clickable(onClickLabel = profileLabel) { onOpenProfile() }
                    .testTag("nav_profile"),
                contentAlignment = Alignment.Center
            ) {
                UserAvatar(
                    name = displayName ?: username ?: profileLabel,
                    avatarKey = avatarKey,
                    size = 44.dp,
                    showOnlineDot = false
                )
            }
            }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = greeting,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = com.lnconnect.app.ui.theme.PoppinsFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp
            ),
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1
        )
        Text(
            text = "Hai, $firstName",
            style = MaterialTheme.typography.displayMedium.copy(
                fontFamily = com.lnconnect.app.ui.theme.PoppinsFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 28.sp,
                lineHeight = 36.sp,
                letterSpacing = 0.sp
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
        Surface(
            shape = LNTheme.shapes.pill,
            color = Color.White.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.online)
                )
                Spacer(Modifier.width(8.dp))
                AnimatedContent(
                    targetState = tabLabel,
                    transitionSpec = {
                        (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 3 })
                            .togetherWith(fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 3 })
                    },
                    label = "header_tab_label"
                ) { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }
        ConnectionStatusPill(socketState = socketState)
        }
    }
    }
}

/** Tombol "Tanya LN AI": border hijau berputar, kilau menyapu, ikon kilat berdenyut. */
@Composable
private fun AskLnAiButton(onClick: () -> Unit, compact: Boolean = false) {
    val reduced = com.lnconnect.app.ui.theme.rememberReducedMotion()
    val pill = LNTheme.shapes.pill
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "ask_ai")
    val spin by inf.animateFloat(
        0f, 360f,
        androidx.compose.animation.core.infiniteRepeatable(
            tween(3600, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "ask_ai_spin"
    )
    val shimmer by inf.animateFloat(
        -0.3f, 1.3f,
        androidx.compose.animation.core.infiniteRepeatable(
            tween(2600, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "ask_ai_shimmer"
    )
    val pulse by inf.animateFloat(
        0.85f, 1.25f,
        androidx.compose.animation.core.infiniteRepeatable(
            tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "ask_ai_pulse"
    )
    val tilt by inf.animateFloat(
        -14f, 14f,
        androidx.compose.animation.core.infiniteRepeatable(
            tween(1500, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "ask_ai_tilt"
    )
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.94f else 1f, tween(110), label = "ask_ai_press")

    val spinV = if (reduced) 0f else spin
    val shimmerV = if (reduced) -1f else shimmer
    val pulseV = if (reduced) 1f else pulse
    val tiltV = if (reduced) 0f else tilt
    val sweep = Brush.sweepGradient(
        listOf(
            Color(0xFF22C55E), Color(0xFFB7F7CF), Color(0xFF14B8A6),
            Color(0xFF0E5A38), Color(0xFF22C55E)
        )
    )

    Box(
        modifier = Modifier
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(pill)
            .drawBehind {
                rotate(spinV) {
                    drawCircle(brush = sweep, radius = kotlin.math.max(size.width, size.height))
                }
            }
            .padding(1.5.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .testTag("nav_ln_ai")
    ) {
        Row(
            modifier = Modifier
                .clip(pill)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF062A1B), Color(0xFF0B4A2E))
                    )
                )
                .drawWithContent {
                    drawContent()
                    val x = size.width * shimmerV
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.30f), Color.Transparent),
                            startX = x - size.width * 0.22f,
                            endX = x + size.width * 0.22f
                        )
                    )
                }
                .padding(
                    start = 11.dp,
                    end = if (compact) 11.dp else 14.dp,
                    top = 9.dp, bottom = 9.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFF86EFAC),
                modifier = Modifier
                    .size(17.dp)
                    .graphicsLayer { scaleX = pulseV; scaleY = pulseV; rotationZ = tiltV }
            )
            androidx.compose.animation.AnimatedVisibility(
                visible = !compact,
                enter = androidx.compose.animation.expandHorizontally() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkHorizontally() + androidx.compose.animation.fadeOut()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "Tanya LN AI",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = com.lnconnect.app.ui.theme.PoppinsFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            letterSpacing = 0.1.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Maskot robot LN AI: melayang di seluruh layar Beranda, bisa digeser bebas (posisi diingat),
 * ketuk untuk membuka LN AI. Posisi awalnya tepat di atas tombol chat baru.
 */
@Composable
private fun DraggableLnAiRobot(
    anchor: Offset?,
    screenWidthPx: Int,
    screenHeightPx: Int,
    onOpenAi: () -> Unit
) {
    if (anchor == null || screenWidthPx <= 0 || screenHeightPx <= 0) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val prefs = remember { context.getSharedPreferences("ln_ai_robot", android.content.Context.MODE_PRIVATE) }
    val robotSize = 48.dp
    val sizePx = with(density) { robotSize.toPx() }
    val maxX = (screenWidthPx - sizePx).coerceAtLeast(0f)
    val maxY = (screenHeightPx - sizePx).coerceAtLeast(0f)

    // Posisi = titik jangkar (di atas tombol chat baru) + geseran pengguna.
    val animAnchor by animateOffsetAsState(
        targetValue = anchor,
        animationSpec = tween(260),
        label = "robot_anchor"
    )
    val anchorNow by androidx.compose.runtime.rememberUpdatedState(animAnchor)
    var dx by remember { mutableStateOf(prefs.getFloat("dx", 0f)) }
    var dy by remember { mutableStateOf(prefs.getFloat("dy", 0f)) }
    var dragging by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (dragging) 1.14f else 1f, tween(140), label = "robot_drag_scale")

    val x = (animAnchor.x + dx).coerceIn(0f, maxX)
    val y = (animAnchor.y + dy).coerceIn(0f, maxY)

    Box(
        modifier = Modifier
            .offset { IntOffset(kotlin.math.round(x).toInt(), kotlin.math.round(y).toInt()) }
            .size(robotSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            .pointerInput(Unit) { detectTapGestures(onTap = { onOpenAi() }) }
            .pointerInput(maxX, maxY) {
                detectDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        prefs.edit().putFloat("dx", dx).putFloat("dy", dy).apply()
                    },
                    onDragCancel = { dragging = false }
                ) { change, drag ->
                    change.consume()
                    val a = anchorNow
                    dx = (a.x + dx + drag.x).coerceIn(0f, maxX) - a.x
                    dy = (a.y + dy + drag.y).coerceIn(0f, maxY) - a.y
                }
            }
            .testTag("ln_ai_robot"),
        contentAlignment = Alignment.Center
    ) {
        LnAiRobot(size = robotSize)
    }
}

/** Robot kecil LN AI: kepala terang, layar gelap, mata hijau yang berkedip, antena berdenyut. */
@Composable
private fun LnAiRobot(size: androidx.compose.ui.unit.Dp) {
    val reduced = com.lnconnect.app.ui.theme.rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "ln_ai_robot")
    val blinkAnim by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = androidx.compose.animation.core.keyframes {
                durationMillis = 4200
                1f at 0
                1f at 3900
                0.08f at 4010
                1f at 4120
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "robot_blink"
    )
    val pulseAnim by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot_pulse"
    )
    val blink = if (reduced) 1f else blinkAnim
    val pulse = if (reduced) 1f else pulseAnim

    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
    ) {
        val u = this.size.width / 100f
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun sz(w: Float, h: Float) = androidx.compose.ui.geometry.Size(w * u, h * u)
        fun r(v: Float) = androidx.compose.ui.geometry.CornerRadius(v * u, v * u)
        val green = Color(0xFF4ADE80)

        // Antena
        drawLine(
            color = Color(0xFF86EFAC),
            start = o(50f, 30f),
            end = o(50f, 18f),
            strokeWidth = 4f * u,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawCircle(green.copy(alpha = 0.25f * pulse), radius = 10f * u, center = o(50f, 15f))
        drawCircle(green.copy(alpha = pulse), radius = 5f * u, center = o(50f, 15f))

        // Telinga
        drawRoundRect(green, o(10f, 52f), sz(7f, 18f), r(3.5f))
        drawRoundRect(green, o(83f, 52f), sz(7f, 18f), r(3.5f))

        // Kepala
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFF0FFF6), Color(0xFF86EFAC))),
            topLeft = o(16f, 30f),
            size = sz(68f, 52f),
            cornerRadius = r(20f)
        )
        // Layar wajah
        drawRoundRect(Color(0xFF06281A), o(24f, 39f), sz(52f, 34f), r(13f))

        // Mata (berkedip)
        val eyeH = 13f * blink
        val eyeTop = 56f - eyeH / 2f
        drawRoundRect(green.copy(alpha = 0.30f), o(32f, eyeTop - 2f), sz(13f, eyeH + 4f), r(6.5f))
        drawRoundRect(green.copy(alpha = 0.30f), o(55f, eyeTop - 2f), sz(13f, eyeH + 4f), r(6.5f))
        drawRoundRect(green, o(35f, eyeTop), sz(7f, eyeH), r(3.5f))
        drawRoundRect(green, o(58f, eyeTop), sz(7f, eyeH), r(3.5f))
    }
}

@Composable
private fun ConnectionStatusPill(socketState: SocketState) {
    val colors = LNTheme.colors
    val targetDotColor = when (socketState) {
        SocketState.Connected -> colors.online
        SocketState.Connecting -> colors.warning
        SocketState.Disconnected -> colors.textMuted
    }
    val dotColor by animateColorAsState(
        targetValue = targetDotColor,
        animationSpec = tween(250),
        label = "conn_dot_color"
    )
    val label = when (socketState) {
        SocketState.Connected -> "Terhubung"
        SocketState.Connecting -> "Menyambungkan"
        SocketState.Disconnected -> "Siaga"
    }

    val pulseAlpha = if (socketState == SocketState.Connecting) {
        val transition = rememberInfiniteTransition(label = "conn_pulse")
        transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "conn_pulse_alpha"
        ).value
    } else {
        1f
    }

    Surface(
        shape = LNTheme.shapes.pill,
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(6.dp))
            AnimatedContent(
                targetState = label,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "conn_label"
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    hazeState: HazeState,
    tabs: List<HomeNavTab>,
    currentPage: Int,
    pageOffsetFraction: Float,
    chatUnread: Int,
    onSelect: (Int) -> Unit
) {
    val colors = LNTheme.colors
    val density = LocalDensity.current
    val continuousPosition = (currentPage + pageOffsetFraction).coerceIn(0f, (tabs.size - 1).toFloat())

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(LNTheme.shapes.pill)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = colors.background,
                        tints = listOf(HazeTint(colors.glassBackground.copy(alpha = if (colors.isDark) 0.48f else 0.62f))),
                        blurRadius = 28.dp,
                        noiseFactor = 0.06f,
                        fallbackTint = HazeTint(colors.glassBackground)
                    )
                )
                .border(1.dp, colors.glassBorderBrush, LNTheme.shapes.pill)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val tabWidthPx = with(density) { tabWidth.toPx() }

                Box(
                    modifier = Modifier
                        .offset { IntOffset((tabWidthPx * continuousPosition).roundToInt(), 0) }
                        .size(width = tabWidth, height = 48.dp)
                        .clip(LNTheme.shapes.pill)
                        .background(colors.primaryBrush)
                )

                Row(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, tab ->
                        val selectionFraction = (1f - abs(continuousPosition - index)).coerceIn(0f, 1f)
                        val selected = index == currentPage
                        val contentColor = lerp(colors.textSecondary, Color.White, selectionFraction)
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 1f,
                            animationSpec = AppMotion.snappySpring(),
                            label = "nav_icon_scale_$index"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(LNTheme.shapes.pill)
                                .clickable { onSelect(index) }
                                .minimumInteractiveComponentSize()
                                .testTag(tab.tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box {
                                    Icon(
                                        imageVector = if (selectionFraction > 0.5f) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = contentColor,
                                        modifier = Modifier
                                            .size(22.dp)
                                            .scale(iconScale)
                                    )
                                    if (index == 0 && chatUnread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 8.dp, y = (-4).dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent)
                                                .border(1.5.dp, colors.surface, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (chatUnread > 9) "9+" else chatUnread.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(tab.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
