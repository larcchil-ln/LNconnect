package com.lnconnect.app.ui.screens.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.lnconnect.app.R
import com.lnconnect.app.ui.components.AuroraBackground
import com.lnconnect.app.ui.components.GradientPillButton
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private data class OnboardingPage(
    val titleRes: Int,
    val descRes: Int,
    val kind: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val colors = LNTheme.colors
    val spacing = LNTheme.spacing
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val pages = remember {
        listOf(
            OnboardingPage(R.string.onboarding_title_1, R.string.onboarding_desc_1, 0),
            OnboardingPage(R.string.onboarding_title_2, R.string.onboarding_desc_2, 1),
            OnboardingPage(R.string.onboarding_title_3, R.string.onboarding_desc_3, 2)
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    var showNotifSheet by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        showNotifSheet = false
        viewModel.completeOnboarding(onFinished)
    }

    fun finishFlow() {
        val needsRuntimePerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

        if (needsRuntimePerm) {
            showNotifSheet = true
        } else {
            viewModel.completeOnboarding(onFinished)
        }
    }

    AuroraBackground(enableParticles = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = spacing.xl, vertical = spacing.base),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        finishFlow()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_skip),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { pageIndex ->
                val pageOffset = (pagerState.currentPage - pageIndex) +
                    pagerState.currentPageOffsetFraction
                val page = pages[pageIndex]

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    OnboardingIllustration(
                        kind = page.kind,
                        parallaxOffset = pageOffset,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                    )

                    Spacer(Modifier.height(spacing.xxl))

                    Text(
                        text = stringResource(page.titleRes),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(spacing.md))

                    Text(
                        text = stringResource(page.descRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = spacing.sm)
                    )
                }
            }

            // Elongating dot indicators
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = spacing.lg)
            ) {
                repeat(pages.size) { index ->
                    val selected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (selected) 28.dp else 8.dp,
                        animationSpec = AppMotion.standardSpring(),
                        label = "dot_width"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(
                                brush = if (selected) {
                                    colors.primaryBrush
                                } else {
                                    Brush.linearGradient(listOf(colors.outlineStrong, colors.outlineStrong))
                                }
                            )
                            .then(Modifier.size(width = dotWidth, height = 8.dp))
                    )
                }
            }

            // Next with circular progress ring OR final "Mulai" CTA
            val isLastPage = pagerState.currentPage == pages.lastIndex
            val ringProgress by animateFloatAsState(
                targetValue = (pagerState.currentPage + 1) / pages.size.toFloat(),
                animationSpec = AppMotion.standardSpring(),
                label = "progress_ring"
            )

            if (isLastPage) {
                GradientPillButton(
                    text = stringResource(R.string.onboarding_start),
                    onClick = { finishFlow() },
                    modifier = Modifier
                        .widthIn(max = 380.dp)
                        .testTag("onboarding_start_button")
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} dari ${pages.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textMuted
                    )

                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("onboarding_next_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 3.dp.toPx()
                            drawArc(
                                color = colors.outline,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke)
                            )
                            drawArc(
                                brush = colors.primaryBrush,
                                startAngle = -90f,
                                sweepAngle = 360f * ringProgress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(colors.primaryBrush)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.onboarding_next),
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(spacing.base))
        }
    }

    if (showNotifSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showNotifSheet = false
                viewModel.completeOnboarding(onFinished)
            },
            sheetState = sheetState,
            containerColor = colors.surface,
            shape = LNTheme.shapes.sheet
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = spacing.xl, vertical = spacing.base),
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
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(Modifier.height(spacing.base))

                Text(
                    text = stringResource(R.string.notif_perm_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(spacing.sm))

                Text(
                    text = stringResource(R.string.notif_perm_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(spacing.xl))

                GradientPillButton(
                    text = stringResource(R.string.notif_perm_allow),
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            showNotifSheet = false
                            viewModel.completeOnboarding(onFinished)
                        }
                    },
                    modifier = Modifier.testTag("notif_allow_button")
                )

                Spacer(Modifier.height(spacing.sm))

                OutlinedButton(
                    onClick = {
                        showNotifSheet = false
                        viewModel.completeOnboarding(onFinished)
                    },
                    shape = LNTheme.shapes.input,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("notif_later_button")
                ) {
                    Text(
                        text = stringResource(R.string.notif_perm_later),
                        color = colors.textSecondary
                    )
                }

                Spacer(Modifier.height(spacing.base))
            }
        }
    }
}

@Composable
private fun OnboardingIllustration(
    kind: Int,
    parallaxOffset: Float,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "onboarding_art")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "art_pulse"
    )
    val t = if (reducedMotion) 0.5f else pulse

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val shift = parallaxOffset * 48f

        // Ambient circle behind art
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colors.primaryStart.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(cx + shift * 0.4f, cy),
                radius = h * 0.48f
            ),
            radius = h * 0.48f,
            center = Offset(cx + shift * 0.4f, cy)
        )

        when (kind) {
            0 -> {
                // Fast & secure chat bubbles + shield glow
                val floatY = sin(t) * 6.dp.toPx()
                drawRoundRect(
                    color = colors.surface,
                    topLeft = Offset(cx - 115.dp.toPx() + shift * 0.6f, cy - 58.dp.toPx() - floatY),
                    size = Size(165.dp.toPx(), 64.dp.toPx()),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
                drawRoundRect(
                    color = colors.outlineStrong,
                    topLeft = Offset(cx - 115.dp.toPx() + shift * 0.6f, cy - 58.dp.toPx() - floatY),
                    size = Size(165.dp.toPx(), 64.dp.toPx()),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawRoundRect(
                    brush = colors.primaryBrush,
                    topLeft = Offset(cx - 30.dp.toPx() + shift * 1.1f, cy + 4.dp.toPx() + floatY),
                    size = Size(155.dp.toPx(), 62.dp.toPx()),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
                // Message lines inside bubbles
                drawLine(
                    color = colors.textSecondary.copy(alpha = 0.6f),
                    start = Offset(cx - 95.dp.toPx() + shift * 0.6f, cy - 32.dp.toPx() - floatY),
                    end = Offset(cx + 15.dp.toPx() + shift * 0.6f, cy - 32.dp.toPx() - floatY),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.9f),
                    start = Offset(cx - 10.dp.toPx() + shift * 1.1f, cy + 32.dp.toPx() + floatY),
                    end = Offset(cx + 95.dp.toPx() + shift * 1.1f, cy + 32.dp.toPx() + floatY),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // Online dot
                drawCircle(
                    color = colors.online,
                    radius = 9.dp.toPx(),
                    center = Offset(cx + 112.dp.toPx() + shift * 0.9f, cy - 42.dp.toPx())
                )
            }
            1 -> {
                // Voice & video call rings + camera frame
                val rScale = 1f + 0.08f * sin(t)
                drawCircle(
                    color = colors.primaryEnd.copy(alpha = 0.20f),
                    radius = 92.dp.toPx() * rScale,
                    center = Offset(cx + shift * 0.5f, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = colors.primaryStart.copy(alpha = 0.35f),
                    radius = 68.dp.toPx() * rScale,
                    center = Offset(cx + shift * 0.7f, cy),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawRoundRect(
                    brush = colors.primaryBrush,
                    topLeft = Offset(cx - 56.dp.toPx() + shift, cy - 44.dp.toPx()),
                    size = Size(112.dp.toPx(), 88.dp.toPx()),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
                // Audio wave inside call card
                val wave = Path().apply {
                    moveTo(cx - 32.dp.toPx() + shift, cy)
                    lineTo(cx - 16.dp.toPx() + shift, cy - 14.dp.toPx())
                    lineTo(cx + shift, cy + 18.dp.toPx())
                    lineTo(cx + 16.dp.toPx() + shift, cy - 16.dp.toPx())
                    lineTo(cx + 32.dp.toPx() + shift, cy)
                }
                drawPath(
                    path = wave,
                    color = Color.White,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            else -> {
                // Media card + interactive voice waveform bars
                drawRoundRect(
                    color = colors.surface,
                    topLeft = Offset(cx - 105.dp.toPx() + shift * 0.6f, cy - 70.dp.toPx()),
                    size = Size(130.dp.toPx(), 96.dp.toPx()),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
                )
                drawRoundRect(
                    color = colors.outlineStrong,
                    topLeft = Offset(cx - 105.dp.toPx() + shift * 0.6f, cy - 70.dp.toPx()),
                    size = Size(130.dp.toPx(), 96.dp.toPx()),
                    cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = colors.accent,
                    radius = 14.dp.toPx(),
                    center = Offset(cx - 64.dp.toPx() + shift * 0.6f, cy - 38.dp.toPx())
                )
                drawRoundRect(
                    brush = colors.primaryBrush,
                    topLeft = Offset(cx - 55.dp.toPx() + shift * 1.1f, cy + 10.dp.toPx()),
                    size = Size(165.dp.toPx(), 54.dp.toPx()),
                    cornerRadius = CornerRadius(27.dp.toPx(), 27.dp.toPx())
                )
                val barHeights = listOf(14f, 26f, 18f, 32f, 22f, 16f, 28f, 14f)
                barHeights.forEachIndexed { idx, baseH ->
                    val animH = baseH + sin(t + idx * 0.7f) * 6f
                    val x = cx - 25.dp.toPx() + idx * 14.dp.toPx() + shift * 1.1f
                    drawLine(
                        color = Color.White,
                        start = Offset(x, cy + 37.dp.toPx() - animH / 2f),
                        end = Offset(x, cy + 37.dp.toPx() + animH / 2f),
                        strokeWidth = 4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
