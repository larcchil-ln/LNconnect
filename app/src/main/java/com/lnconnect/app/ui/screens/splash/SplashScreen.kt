package com.lnconnect.app.ui.screens.splash

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.LNConnectLogo
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SplashScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onNavigate: (SplashDestination) -> Unit,
    viewModel: SplashViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val reducedMotion = rememberReducedMotion()
    val destination by viewModel.destination.collectAsStateWithLifecycle()

    val drawProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val fillAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val logoScale = remember { Animatable(1f) }
    val glowPulse = remember { Animatable(if (reducedMotion) 0.45f else 0.1f) }
    val taglineAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val taglineOffset = remember { Animatable(if (reducedMotion) 0f else 18f) }
    var visibleLetterCount by remember { mutableStateOf(if (reducedMotion) 9 else 0) }
    var animationCompleted by remember { mutableStateOf(false) }

    val appTitle = stringResource(R.string.app_name)

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            delay(350)
            animationCompleted = true
            return@LaunchedEffect
        }

        // 1. Self-drawing vector logo (600ms)
        drawProgress.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        // 2. Gradient fill + scale-pop spring + single glow pulse
        launch { fillAlpha.animateTo(1f, tween(240)) }
        launch {
            logoScale.animateTo(1.12f, tween(140))
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            glowPulse.animateTo(0.85f, tween(260))
            glowPulse.animateTo(0.40f, tween(450))
        }

        // 3. Letter-by-letter stagger (40ms each)
        for (i in 1..appTitle.length) {
            visibleLetterCount = i
            delay(40)
        }

        // 4. Tagline fade-up
        launch { taglineAlpha.animateTo(1f, tween(320)) }
        launch { taglineOffset.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }

        delay(750)
        animationCompleted = true
    }

    LaunchedEffect(animationCompleted, destination) {
        if (animationCompleted && destination != SplashDestination.Loading) {
            onNavigate(destination)
        }
    }

    AuroraBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(LNTheme.spacing.xl),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                with(sharedTransitionScope) {
                    LNConnectLogo(
                        modifier = Modifier
                            .sharedElement(
                                state = rememberSharedContentState(key = "ln_brand_logo"),
                                animatedVisibilityScope = animatedVisibilityScope
                            )
                            .scale(logoScale.value),
                        size = 112.dp,
                        drawProgress = drawProgress.value,
                        fillAlpha = fillAlpha.value,
                        glowAlpha = glowPulse.value,
                        contentDescriptionText = stringResource(R.string.cd_app_logo)
                    )
                }

                Spacer(Modifier.height(24.dp))

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    appTitle.forEachIndexed { index, ch ->
                        val isRevealed = index < visibleLetterCount
                        val charAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
                        val charBlur = remember { Animatable(if (reducedMotion) 0f else 8f) }

                        LaunchedEffect(isRevealed) {
                            if (isRevealed && !reducedMotion) {
                                launch { charAlpha.animateTo(1f, tween(220)) }
                                launch { charBlur.animateTo(0f, tween(240)) }
                            }
                        }

                        Text(
                            text = ch.toString(),
                            style = MaterialTheme.typography.displayLarge.merge(
                                TextStyle(
                                    brush = Brush.linearGradient(
                                        listOf(colors.textPrimary, colors.primaryEnd)
                                    ),
                                    fontWeight = FontWeight.Bold
                                )
                            ),
                            modifier = Modifier
                                .alpha(charAlpha.value)
                                .blur(charBlur.value.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.tagline),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textSecondary,
                    modifier = Modifier
                        .alpha(taglineAlpha.value)
                        .padding(top = taglineOffset.value.dp)
                )
            }
        }
    }
}
