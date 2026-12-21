package com.lnconnect.app.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.lnconnect.app.ui.screens.chatroom.ChatRoomScreen
import com.lnconnect.app.ui.screens.home.HomeScreen
import com.lnconnect.app.ui.theme.LNTheme
import kotlinx.serialization.Serializable

/** Lebar layar (dp) mulai dari mana layout dua panel dipakai: tablet / lipat terbuka / landscape lebar. */
const val TabletTwoPaneMinWidthDp = 720

/** Lebar panel kiri (rail + daftar chat). */
private val LeftPaneWidth = 440.dp

/** Tujuan kosong di panel kanan saat belum ada chat yang dibuka. */
@Serializable
internal data object TabletPaneEmpty

/**
 * Beranda untuk tablet: panel kiri = HomeScreen (rail + daftar chat/status/panggilan),
 * panel kanan = ruang chat yang dibuka. Navigasi panel kanan memakai NavHost sendiri supaya
 * ChatRoomViewModel tetap mendapat `chatId` dari argumen rute seperti di HP.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun TabletHome(
    navController: NavController,
    homeEntry: NavBackStackEntry,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    pendingOpenChatId: String?,
    onConsumeOpenChatId: () -> Unit
) {
    val colors = LNTheme.colors
    val paneNav = rememberNavController()
    val paneEntry by paneNav.currentBackStackEntryAsState()
    val openChatId: String? = paneEntry
        ?.takeIf { it.destination.hasRoute<LNRoute.ChatRoom>() }
        ?.toRoute<LNRoute.ChatRoom>()?.chatId

    val openChat: (String, Boolean) -> Unit = { chatId, showInfo ->
        if (chatId != openChatId || showInfo) {
            paneNav.navigate(LNRoute.ChatRoom(chatId, openInfo = showInfo)) {
                popUpTo(TabletPaneEmpty)
                launchSingleTop = true
            }
        }
    }

    // Ketuk notifikasi pesan -> buka chat di panel kanan.
    LaunchedEffect(pendingOpenChatId) {
        if (!pendingOpenChatId.isNullOrBlank()) {
            val target = pendingOpenChatId
            onConsumeOpenChatId()
            openChat(target, false)
        }
    }

    // Hasil kamera dikirim ke Home (entri sebelum CameraCapture), lalu diteruskan ke ruang chat.
    val camPath by homeEntry.savedStateHandle
        .getStateFlow<String?>("camera_result_path", null)
        .collectAsStateWithLifecycle()
    val camIsVideo by homeEntry.savedStateHandle
        .getStateFlow("camera_result_video", false)
        .collectAsStateWithLifecycle()
    val camIsVideoNote by homeEntry.savedStateHandle
        .getStateFlow("camera_result_video_note", false)
        .collectAsStateWithLifecycle()

    Row(Modifier.fillMaxSize()) {
        // ---- Panel kiri: daftar chat ----
        Box(Modifier.width(LeftPaneWidth).fillMaxHeight()) {
            HomeScreen(
                sharedTransitionScope = sharedTransitionScope,
                animatedVisibilityScope = animatedVisibilityScope,
                onOpenChat = { chatId -> openChat(chatId, false) },
                onOpenChatInfo = { chatId -> openChat(chatId, true) },
                onOpenStatusViewer = { userId ->
                    navController.navigate(LNRoute.StatusViewer(userId)) { launchSingleTop = true }
                },
                onOpenPrivacy = {
                    navController.navigate(LNRoute.PrivacySettings) { launchSingleTop = true }
                },
                onOpenBlockedUsers = {
                    navController.navigate(LNRoute.BlockedUsers) { launchSingleTop = true }
                },
                onOpenSessions = {
                    navController.navigate(LNRoute.ActiveSessions) { launchSingleTop = true }
                },
                onOpenAi = {
                    navController.navigate(LNRoute.LnAi) { launchSingleTop = true }
                },
                onLoggedOut = {
                    navController.navigate(LNRoute.Welcome) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                forceRail = true
            )
        }

        // Garis pemisah tipis antar panel.
        Box(Modifier.width(1.dp).fillMaxHeight().background(colors.textSecondary.copy(alpha = 0.15f)))

        // ---- Panel kanan: ruang chat ----
        // SharedTransitionLayout sendiri agar animasi avatar tidak bentrok dengan daftar chat di kiri.
        SharedTransitionLayout(Modifier.weight(1f).fillMaxHeight().background(colors.background)) {
            NavHost(
                navController = paneNav,
                startDestination = TabletPaneEmpty,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
                popEnterTransition = { fadeIn() },
                popExitTransition = { fadeOut() }
            ) {
                composable<TabletPaneEmpty> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Pilih chat untuk mulai ngobrol",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                composable<LNRoute.ChatRoom> { backStackEntry ->
                    ChatRoomScreen(
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this,
                        cameraResultPath = camPath,
                        cameraResultIsVideo = camIsVideo,
                        cameraResultIsVideoNote = camIsVideoNote,
                        onConsumeCameraResult = {
                            homeEntry.savedStateHandle["camera_result_path"] = null
                            homeEntry.savedStateHandle["camera_result_video"] = false
                            homeEntry.savedStateHandle["camera_result_video_note"] = false
                        },
                        onOpenCamera = { startVideoNote ->
                            navController.navigate(LNRoute.CameraCapture(startVideoNote = startVideoNote)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenMediaViewer = { route ->
                            navController.navigate(route) { launchSingleTop = true }
                        },
                        onBack = {
                            if (paneNav.previousBackStackEntry != null) paneNav.popBackStack()
                        },
                        initialShowInfo = backStackEntry.toRoute<LNRoute.ChatRoom>().openInfo,
                        onOpenChat = { chatId -> openChat(chatId, false) }
                    )
                }
            }
        }
    }
}
