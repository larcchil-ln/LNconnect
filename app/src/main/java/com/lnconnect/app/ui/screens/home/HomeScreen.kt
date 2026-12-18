package com.lnconnect.app.ui.screens.home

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
    val hazeState = remember { HazeState() }

    var cropUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cropUri = uri
        }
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
            val useRail = maxWidth >= 600.dp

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
                                        avatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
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

    val headerShape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(headerShape)
            .background(Brush.linearGradient(gradient))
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LnAiHeaderButton(onClick = onOpenAi)
                Box(
                    Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(Color.White.copy(alpha = 0.35f))
                )
                val profileLabel = stringResource(R.string.nav_profile)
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
            style = MaterialTheme.typography.displayMedium,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
        Text(
            text = "Hai, $firstName",
            style = MaterialTheme.typography.displayLarge,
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
        Box(
            modifier = Modifier.weight(1f).height(40.dp).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            HeaderCallPill(enabled = callPillEnabled)
        }
        ConnectionStatusPill(socketState = socketState)
        }
    }
    }
}

@Composable
private fun LnAiHeaderButton(onClick: () -> Unit) {
    Box(modifier = Modifier.padding(top = 6.dp, end = 4.dp)) {
        Surface(
            modifier = Modifier
                .clip(LNTheme.shapes.pill)
                .clickable(onClick = onClick)
                .testTag("nav_ln_ai"),
            shape = LNTheme.shapes.pill,
            color = Color(0xFF0A3D28).copy(alpha = 0.55f),
            border = BorderStroke(1.5.dp, Color(0xFF4ADE80).copy(alpha = 0.85f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
                Text(
                    text = "LN AI",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Surface(
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-9).dp),
            shape = LNTheme.shapes.pill,
            color = Color(0xFF86EFAC)
        ) {
            Text(
                text = "New",
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF052E1A),
                fontWeight = FontWeight.Bold
            )
        }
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
