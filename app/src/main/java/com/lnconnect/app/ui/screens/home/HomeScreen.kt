package com.lnconnect.app.ui.screens.home

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.GlassCard
import com.lnconnect.app.ui.components.LNConnectLogo
import com.lnconnect.app.ui.components.PillSnackbarHost
import com.lnconnect.app.ui.screens.chatlist.ChatListPane
import com.lnconnect.app.ui.screens.chatlist.ChatListViewModel
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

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

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    val tabs = listOf(
        HomeNavTab(R.string.nav_chat, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_chat"),
        HomeNavTab(R.string.nav_status, Icons.Rounded.DonutLarge, Icons.Outlined.DonutLarge, "nav_status"),
        HomeNavTab(R.string.nav_calls, Icons.Rounded.Call, Icons.Outlined.Call, "nav_calls"),
        HomeNavTab(R.string.nav_profile, Icons.Rounded.Person, Icons.Outlined.PersonOutline, "nav_profile")
    )

    AuroraBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { PillSnackbarHost(snackbarHostState) },
            floatingActionButton = {
                AnimatedVisibility(visible = selectedTab == 0) {
                    FloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            chatListViewModel.openNewChatSheet(true)
                        },
                        containerColor = colors.primaryStart,
                        contentColor = Color.White,
                        shape = CircleShape,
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = spacing.base, vertical = spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        with(sharedTransitionScope) {
                            LNConnectLogo(
                                size = 36.dp,
                                glowAlpha = 0.25f,
                                modifier = Modifier.sharedElement(
                                    state = rememberSharedContentState(key = "ln_brand_logo"),
                                    animatedVisibilityScope = animatedVisibilityScope
                                ),
                                contentDescriptionText = stringResource(R.string.cd_app_logo)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(tabs[selectedTab].labelRes),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            uiState.user?.let { user ->
                                Text(
                                    text = "@${user.username}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.primaryEnd
                                )
                            }
                        }
                    }

                    Surface(
                        shape = LNTheme.shapes.pill,
                        color = colors.elevated.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(colors.online)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Sesi Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            },
            bottomBar = {
                FloatingPillBottomBar(
                    tabs = tabs,
                    selectedIndex = selectedTab,
                    chatUnread = uiState.totalUnread,
                    onSelect = { idx ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedTab = idx
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> ChatListPane(
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                        onOpenChat = onOpenChat,
                        onShowSnackbar = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        },
                        viewModel = chatListViewModel
                    )
                    1 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.base)
                    ) {
                        PhasePlaceholderCard(
                            title = "Status (Stories) — Fase 4",
                            subtitle = "Bagikan foto, video, dan teks berwarna berdurasi 24 jam ke kontakmu.",
                            primaryLabel = "Kembali ke Chat",
                            onPrimaryClick = { selectedTab = 0 }
                        )
                    }
                    2 -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = spacing.base)
                    ) {
                        PhasePlaceholderCard(
                            title = "Voice & Video Call — Fase 5",
                            subtitle = "Panggilan WebRTC HD dengan Cloudflare TURN, Picture-in-Picture, dan layar panggilan masuk penuh.",
                            primaryLabel = "Kembali ke Chat",
                            onPrimaryClick = { selectedTab = 0 }
                        )
                    }
                    else -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = spacing.base, vertical = spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ProfileFoundationContent(
                            uiState = uiState,
                            onSelectTheme = viewModel::setThemeMode,
                            onSelectAccent = viewModel::setAccentPreset,
                            onToggleDynamicColor = viewModel::setDynamicColor,
                            onLogout = { viewModel.logout(onLoggedOut) }
                        )
                        Spacer(Modifier.height(spacing.xxl))
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingPillBottomBar(
    tabs: List<HomeNavTab>,
    selectedIndex: Int,
    chatUnread: Int,
    onSelect: (Int) -> Unit
) {
    val colors = LNTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .border(1.dp, colors.glassBorderBrush, LNTheme.shapes.pill),
            shape = LNTheme.shapes.pill,
            color = colors.glassBackground,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = AppMotion.standardSpring(),
                    label = "pill_nav_offset"
                )

                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .size(width = tabWidth, height = 50.dp)
                        .clip(LNTheme.shapes.pill)
                        .background(colors.primaryBrush)
                )

                Row(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = index == selectedIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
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
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                        tint = if (selected) Color.White else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    if (index == 0 && chatUnread > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 8.dp, y = (-4).dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(colors.accent),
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
                                    color = if (selected) Color.White else colors.textSecondary,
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

@Composable
private fun PhasePlaceholderCard(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 540.dp)
            .padding(top = spacing.lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primaryBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.height(spacing.base))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(spacing.sm))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(spacing.lg))
            OutlinedButton(
                onClick = onPrimaryClick,
                shape = LNTheme.shapes.pill,
                modifier = Modifier.height(48.dp)
            ) {
                Text(primaryLabel, color = colors.primaryEnd)
            }
        }
    }
}

@Composable
private fun ProfileFoundationContent(
    uiState: HomeUiState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectAccent: (AccentPreset) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onLogout: () -> Unit
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val user = uiState.user

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 540.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.base)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(colors.primaryBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (user?.displayName?.firstOrNull() ?: 'L').uppercaseChar().toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
                Spacer(Modifier.width(spacing.base))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user?.displayName ?: "Pengguna LNConnect",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "@${user?.username ?: "unknown"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primaryEnd
                    )
                    if (uiState.serverBaseUrl.isNotBlank()) {
                        Text(
                            text = uiState.serverBaseUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text(
                    text = "Tampilan & Tema",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ThemeMode.DARK to "Gelap",
                        ThemeMode.LIGHT to "Terang",
                        ThemeMode.SYSTEM to "Sistem"
                    ).forEach { (mode, label) ->
                        val selected = uiState.themeMode == mode
                        Surface(
                            onClick = { onSelectTheme(mode) },
                            shape = LNTheme.shapes.small,
                            color = if (selected) colors.primaryStart.copy(alpha = 0.22f) else colors.elevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.primaryEnd else colors.outline
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.textPrimary else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Warna Aksen",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = uiState.accentPreset == preset
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(preset.start, preset.end)))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else colors.outline,
                                    shape = CircleShape
                                )
                                .clickable { onSelectAccent(preset) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = preset.label,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dynamic Color (Material You)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Ikuti warna wallpaper sistem Android",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                        Switch(
                            checked = uiState.dynamicColor,
                            onCheckedChange = onToggleDynamicColor
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onLogout,
            shape = LNTheme.shapes.input,
            border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("logout_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                tint = colors.danger
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Keluar dari Akun",
                style = MaterialTheme.typography.labelLarge,
                color = colors.danger
            )
        }
    }
}
