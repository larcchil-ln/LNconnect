package com.lnconnect.app.ui.navigation

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.lnconnect.app.ui.screens.auth.AuthScreen
import com.lnconnect.app.ui.screens.chatroom.ChatRoomScreen
import com.lnconnect.app.ui.screens.home.HomeScreen
import com.lnconnect.app.ui.screens.ai.LnAiScreen
import com.lnconnect.app.ui.screens.media.CameraCaptureScreen
import com.lnconnect.app.ui.screens.media.MediaViewerScreen
import com.lnconnect.app.ui.screens.settings.ActiveSessionsScreen
import com.lnconnect.app.ui.screens.settings.BlockedUsersScreen
import com.lnconnect.app.ui.screens.settings.PrivacySettingsScreen
import com.lnconnect.app.ui.screens.splash.SplashDestination
import com.lnconnect.app.ui.screens.splash.SplashScreen
import com.lnconnect.app.ui.screens.status.StatusViewerScreen
import com.lnconnect.app.ui.screens.welcome.WelcomeScreen
import com.lnconnect.app.ui.theme.AppMotion
import kotlinx.serialization.Serializable

sealed interface LNRoute {
    @Serializable
    data object Splash : LNRoute

    @Serializable
    data object Welcome : LNRoute

    @Serializable
    data class Auth(val startRegister: Boolean = false) : LNRoute

    @Serializable
    data object Home : LNRoute

    @Serializable
    data object LnAi : LNRoute

    @Serializable
    data class ChatRoom(val chatId: String, val openInfo: Boolean = false) : LNRoute

    @Serializable
    data class CameraCapture(val startVideoNote: Boolean = false) : LNRoute

    @Serializable
    data class MediaViewer(
        val messageId: String,
        val type: String,
        val mediaKeyOrPath: String,
        val senderName: String,
        val caption: String = "",
        val isViewOnce: Boolean = false,
        val isIncoming: Boolean = false,
        val isVideoNote: Boolean = false,
        /** Jika diisi, penampil menjadi galeri geser untuk semua foto/video di chat ini. */
        val chatId: String = ""
    ) : LNRoute

    @Serializable
    data class StatusViewer(
        val userId: String
    ) : LNRoute

    @Serializable
    data object PrivacySettings : LNRoute

    @Serializable
    data object BlockedUsers : LNRoute

    @Serializable
    data object ActiveSessions : LNRoute
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LNConnectNavHost(
    pendingOpenChatId: String? = null,
    onConsumeOpenChatId: () -> Unit = {},
    pendingOpenLnAi: Boolean = false,
    onConsumeOpenLnAi: () -> Unit = {}
) {
    val navController = rememberNavController()

    // Ketuk notifikasi "LN AI sudah menjawab" -> buka layar LN AI.
    LaunchedEffect(pendingOpenLnAi) {
        if (pendingOpenLnAi) {
            onConsumeOpenLnAi()
            val dest = navController.currentDestination
            if (dest != null && !dest.hasRoute<LNRoute.LnAi>() && !dest.hasRoute<LNRoute.Splash>()) {
                navController.navigate(LNRoute.LnAi) { launchSingleTop = true }
            }
        }
    }
    val safePopBack: () -> Unit = {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = LNRoute.Splash,
            // Geser penuh tanpa fade/scale: layar selalu solid, tidak ada yang tembus.
            enterTransition = {
                slideInHorizontally(tween(AppMotion.NormalMs, easing = AppMotion.EmphasizedDecelerate)) { it }
            },
            exitTransition = {
                slideOutHorizontally(tween(AppMotion.NormalMs, easing = AppMotion.EmphasizedDecelerate)) { -it / 5 }
            },
            popEnterTransition = {
                slideInHorizontally(tween(AppMotion.NormalMs, easing = AppMotion.EmphasizedDecelerate)) { -it / 5 }
            },
            popExitTransition = {
                slideOutHorizontally(tween(AppMotion.NormalMs, easing = AppMotion.EmphasizedDecelerate)) { it }
            }
        ) {
            composable<LNRoute.Splash>(
                exitTransition = { fadeOut(tween(240)) }
            ) {
                SplashScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    onNavigate = { dest ->
                        val target = when (dest) {
                            SplashDestination.Home -> LNRoute.Home
                            SplashDestination.Auth,
                            SplashDestination.Loading -> LNRoute.Welcome
                        }
                        navController.navigate(target) {
                            popUpTo(LNRoute.Splash) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Welcome> {
                WelcomeScreen(
                    onLogin = {
                        navController.navigate(LNRoute.Auth(startRegister = false)) {
                            launchSingleTop = true
                        }
                    },
                    onRegister = {
                        navController.navigate(LNRoute.Auth(startRegister = true)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Auth> { backStackEntry ->
                val authArgs = backStackEntry.toRoute<LNRoute.Auth>()
                AuthScreen(
                    startInRegisterMode = authArgs.startRegister,
                    onAuthenticated = {
                        navController.navigate(LNRoute.Home) {
                            popUpTo(LNRoute.Welcome) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Home> { homeEntry ->
                // Tablet / layar lebar: dua panel (daftar chat + ruang chat). HP tetap seperti biasa.
                if (LocalConfiguration.current.screenWidthDp >= TabletTwoPaneMinWidthDp) {
                    TabletHome(
                        navController = navController,
                        homeEntry = homeEntry,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = this,
                        pendingOpenChatId = pendingOpenChatId,
                        onConsumeOpenChatId = onConsumeOpenChatId
                    )
                } else {
                LaunchedEffect(pendingOpenChatId) {
                    if (!pendingOpenChatId.isNullOrBlank()) {
                        val target = pendingOpenChatId
                        onConsumeOpenChatId()
                        navController.navigate(LNRoute.ChatRoom(target)) {
                            launchSingleTop = true
                        }
                    }
                }

                HomeScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    onOpenChat = { chatId ->
                        navController.navigate(LNRoute.ChatRoom(chatId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenChatInfo = { chatId ->
                        navController.navigate(LNRoute.ChatRoom(chatId, openInfo = true)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenStatusViewer = { userId ->
                        navController.navigate(LNRoute.StatusViewer(userId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPrivacy = {
                        navController.navigate(LNRoute.PrivacySettings) {
                            launchSingleTop = true
                        }
                    },
                    onOpenBlockedUsers = {
                        navController.navigate(LNRoute.BlockedUsers) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSessions = {
                        navController.navigate(LNRoute.ActiveSessions) {
                            launchSingleTop = true
                        }
                    },
                    onOpenAi = {
                        navController.navigate(LNRoute.LnAi) { launchSingleTop = true }
                    },
                    onLoggedOut = {
                        navController.navigate(LNRoute.Welcome) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
                }
            }

            composable<LNRoute.LnAi> {
                LnAiScreen(onBack = safePopBack)
            }

            composable<LNRoute.ChatRoom> { backStackEntry ->
                LaunchedEffect(pendingOpenChatId) {
                    if (!pendingOpenChatId.isNullOrBlank()) {
                        val target = pendingOpenChatId
                        onConsumeOpenChatId()
                        navController.navigate(LNRoute.ChatRoom(target)) {
                            launchSingleTop = true
                        }
                    }
                }

                val camPath by backStackEntry.savedStateHandle
                    .getStateFlow<String?>("camera_result_path", null)
                    .collectAsStateWithLifecycle()
                val camIsVideo by backStackEntry.savedStateHandle
                    .getStateFlow("camera_result_video", false)
                    .collectAsStateWithLifecycle()
                val camIsVideoNote by backStackEntry.savedStateHandle
                    .getStateFlow("camera_result_video_note", false)
                    .collectAsStateWithLifecycle()

                ChatRoomScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    cameraResultPath = camPath,
                    cameraResultIsVideo = camIsVideo,
                    cameraResultIsVideoNote = camIsVideoNote,
                    onConsumeCameraResult = {
                        backStackEntry.savedStateHandle["camera_result_path"] = null
                        backStackEntry.savedStateHandle["camera_result_video"] = false
                        backStackEntry.savedStateHandle["camera_result_video_note"] = false
                    },
                    onOpenCamera = { startVideoNote ->
                        navController.navigate(LNRoute.CameraCapture(startVideoNote = startVideoNote)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenMediaViewer = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    },
                    onBack = safePopBack,
                    initialShowInfo = backStackEntry.toRoute<LNRoute.ChatRoom>().openInfo,
                    onOpenChat = { chatId ->
                        navController.navigate(LNRoute.ChatRoom(chatId)) {
                            popUpTo(LNRoute.Home)
                        }
                    }
                )
            }

            composable<LNRoute.CameraCapture>(
                enterTransition = {
                    scaleIn(tween(240, easing = AppMotion.EmphasizedDecelerate), initialScale = 0.94f) +
                        fadeIn(tween(200))
                },
                popExitTransition = {
                    scaleOut(tween(200, easing = AppMotion.SmoothEaseOut), targetScale = 0.94f) +
                        fadeOut(tween(180))
                }
            ) { backStackEntry ->
                val args = backStackEntry.toRoute<LNRoute.CameraCapture>()
                CameraCaptureScreen(
                    startVideoNote = args.startVideoNote,
                    onCaptured = { path, isVideo, isVideoNote ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "camera_result_path",
                            path
                        )
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "camera_result_video",
                            isVideo
                        )
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            "camera_result_video_note",
                            isVideoNote
                        )
                        safePopBack()
                    },
                    onClose = safePopBack
                )
            }

            composable<LNRoute.MediaViewer>(
                enterTransition = {
                    scaleIn(tween(240, easing = AppMotion.EmphasizedDecelerate), initialScale = 0.90f) +
                        fadeIn(tween(200))
                },
                popExitTransition = {
                    scaleOut(tween(200, easing = AppMotion.SmoothEaseOut), targetScale = 0.92f) +
                        fadeOut(tween(180))
                }
            ) { backStackEntry ->
                val args = backStackEntry.toRoute<LNRoute.MediaViewer>()
                MediaViewerScreen(
                    messageId = args.messageId,
                    type = args.type,
                    mediaKeyOrPath = args.mediaKeyOrPath,
                    senderName = args.senderName,
                    caption = args.caption,
                    isViewOnce = args.isViewOnce,
                    isIncoming = args.isIncoming,
                    isVideoNote = args.isVideoNote,
                    chatId = args.chatId,
                    onBack = safePopBack
                )
            }

            composable<LNRoute.StatusViewer>(
                enterTransition = {
                    scaleIn(tween(240, easing = AppMotion.EmphasizedDecelerate), initialScale = 0.92f) +
                        fadeIn(tween(200))
                },
                popExitTransition = {
                    scaleOut(tween(200, easing = AppMotion.SmoothEaseOut), targetScale = 0.92f) +
                        fadeOut(tween(180))
                }
            ) { backStackEntry ->
                val args = backStackEntry.toRoute<LNRoute.StatusViewer>()
                StatusViewerScreen(
                    initialUserId = args.userId,
                    onBack = safePopBack
                )
            }

            composable<LNRoute.PrivacySettings> {
                PrivacySettingsScreen(
                    onBack = safePopBack,
                    onAccountDeleted = {
                        navController.navigate(LNRoute.Welcome) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.BlockedUsers> {
                BlockedUsersScreen(
                    onBack = safePopBack
                )
            }

            composable<LNRoute.ActiveSessions> {
                ActiveSessionsScreen(
                    onBack = safePopBack,
                    onCurrentSessionRevoked = {
                        navController.navigate(LNRoute.Welcome) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}
