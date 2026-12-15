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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.lnconnect.app.ui.screens.auth.AuthScreen
import com.lnconnect.app.ui.screens.chatroom.ChatRoomScreen
import com.lnconnect.app.ui.screens.home.HomeScreen
import com.lnconnect.app.ui.screens.onboarding.OnboardingScreen
import com.lnconnect.app.ui.screens.splash.SplashDestination
import com.lnconnect.app.ui.screens.splash.SplashScreen
import kotlinx.serialization.Serializable

sealed interface LNRoute {
    @Serializable
    data object Splash : LNRoute

    @Serializable
    data object Onboarding : LNRoute

    @Serializable
    data object Auth : LNRoute

    @Serializable
    data object Home : LNRoute

    @Serializable
    data class ChatRoom(val chatId: String) : LNRoute
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LNConnectNavHost() {
    val navController = rememberNavController()

    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = LNRoute.Splash,
            enterTransition = {
                slideInHorizontally(tween(260)) { it / 8 } +
                    fadeIn(tween(240)) +
                    scaleIn(tween(260), initialScale = 0.97f)
            },
            exitTransition = {
                slideOutHorizontally(tween(220)) { -it / 10 } +
                    fadeOut(tween(200)) +
                    scaleOut(tween(220), targetScale = 0.98f)
            },
            popEnterTransition = {
                slideInHorizontally(tween(240)) { -it / 8 } +
                    fadeIn(tween(220))
            },
            popExitTransition = {
                slideOutHorizontally(tween(220)) { it / 8 } +
                    fadeOut(tween(200))
            }
        ) {
            composable<LNRoute.Splash> {
                SplashScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    onNavigate = { dest ->
                        val target = when (dest) {
                            SplashDestination.Home -> LNRoute.Home
                            SplashDestination.Onboarding -> LNRoute.Onboarding
                            SplashDestination.Auth,
                            SplashDestination.Loading -> LNRoute.Auth
                        }
                        navController.navigate(target) {
                            popUpTo(LNRoute.Splash) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Onboarding> {
                OnboardingScreen(
                    onFinished = {
                        navController.navigate(LNRoute.Auth) {
                            popUpTo(LNRoute.Onboarding) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Auth> {
                AuthScreen(
                    onAuthenticated = {
                        navController.navigate(LNRoute.Home) {
                            popUpTo(LNRoute.Auth) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.Home> {
                HomeScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    onOpenChat = { chatId ->
                        navController.navigate(LNRoute.ChatRoom(chatId)) {
                            launchSingleTop = true
                        }
                    },
                    onLoggedOut = {
                        navController.navigate(LNRoute.Auth) {
                            popUpTo(LNRoute.Home) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable<LNRoute.ChatRoom> {
                ChatRoomScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
