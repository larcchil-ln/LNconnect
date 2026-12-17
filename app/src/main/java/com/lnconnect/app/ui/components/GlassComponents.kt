package com.lnconnect.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.theme.AppMotion
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class ButtonMorphState { Idle, Loading, Success }

/** Garis tepi kaca yang dipakai layar login dan ruang chat, supaya senada. */
@Composable
fun glassStrokeBrush(): Brush {
    val colors = LNTheme.colors
    return if (colors.isDark) colors.glassHighlightBrush
    else Brush.linearGradient(listOf(colors.outline, colors.outline))
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = LNTheme.shapes.card,
    contentPadding: Dp = LNTheme.spacing.xl,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LNTheme.colors
    Surface(
        modifier = modifier
            .border(
                width = 1.dp,
                brush = glassStrokeBrush(),
                shape = shape
            ),
        shape = shape,
        color = colors.glassBackground,
        tonalElevation = if (colors.isDark) 4.dp else 0.dp,
        shadowElevation = if (colors.isDark) 14.dp else 3.dp
    ) {
        Box(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun GradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    morphState: ButtonMorphState = ButtonMorphState.Idle,
    leadingIcon: @Composable (() -> Unit)? = null
) {
    val colors = LNTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reducedMotion = rememberReducedMotion()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && morphState == ButtonMorphState.Idle) 0.97f else 1f,
        animationSpec = AppMotion.snappySpring(),
        label = "btn_scale"
    )

    val buttonHeight = 54.dp
    val isCompact = morphState != ButtonMorphState.Idle

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val targetWidthFraction by animateFloatAsState(
            targetValue = if (isCompact) 0.18f else 1f,
            animationSpec = AppMotion.standardSpring(),
            label = "btn_morph_width"
        )
        val cornerRadius by animateDpAsState(
            targetValue = if (isCompact) 27.dp else 18.dp,
            animationSpec = AppMotion.standardSpring(),
            label = "btn_morph_radius"
        )

        val bgBrush = if (enabled) {
            colors.primaryBrush
        } else {
            Brush.linearGradient(
                listOf(
                    colors.elevated,
                    colors.elevated
                )
            )
        }

        Box(
            modifier = Modifier
                .then(
                    if (isCompact) {
                        Modifier.size(buttonHeight)
                    } else {
                        Modifier
                            .fillMaxWidth(targetWidthFraction.coerceAtLeast(0.2f))
                            .height(buttonHeight)
                    }
                )
                .scale(if (reducedMotion) 1f else pressScale)
                .clip(RoundedCornerShape(cornerRadius))
                .background(brush = bgBrush)
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(color = Color.White),
                    enabled = enabled && morphState == ButtonMorphState.Idle,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = morphState,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "btn_morph_content"
            ) { state ->
                when (state) {
                    ButtonMorphState.Idle -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            if (leadingIcon != null) {
                                leadingIcon()
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (enabled) Color.White else colors.textMuted
                            )
                        }
                    }

                    ButtonMorphState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp
                        )
                    }

                    ButtonMorphState.Success -> {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Berhasil",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LNTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    isFocused: Boolean = false,
    onFocusChange: (Boolean) -> Unit = {},
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    supportingText: String? = null
) {
    val colors = LNTheme.colors
    val reducedMotion = rememberReducedMotion()
    var shakeOffset by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank() && !reducedMotion) {
            val offsets = listOf(-12f, 12f, -8f, 8f, -4f, 4f, 0f)
            offsets.forEach { target ->
                shakeOffset = target
                delay(32)
            }
        } else {
            shakeOffset = 0f
        }
    }

    val animatedBorderAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = tween(AppMotion.FastMs),
        label = "focus_glow"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(shakeOffset.roundToInt(), 0) }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LNTheme.shapes.input)
                .then(
                    if (animatedBorderAlpha > 0.01f && errorMessage == null) {
                        Modifier.border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    colors.primaryStart.copy(alpha = animatedBorderAlpha),
                                    colors.primaryEnd.copy(alpha = animatedBorderAlpha)
                                )
                            ),
                            shape = LNTheme.shapes.input
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                label = { Text(label) },
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                isError = !errorMessage.isNullOrBlank(),
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                shape = LNTheme.shapes.input,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (colors.isDark) colors.elevated.copy(alpha = 0.72f) else colors.surface,
                    unfocusedContainerColor = colors.elevated.copy(alpha = if (colors.isDark) 0.45f else 0.65f),
                    errorContainerColor = colors.danger.copy(alpha = 0.08f),
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = colors.outline,
                    errorBorderColor = colors.danger.copy(alpha = 0.85f),
                    focusedLabelColor = colors.primaryEnd,
                    unfocusedLabelColor = colors.textSecondary,
                    errorLabelColor = colors.danger,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.primaryEnd
                )
            )
        }

        AnimatedVisibility(
            visible = !errorMessage.isNullOrBlank() || !supportingText.isNullOrBlank(),
            enter = fadeIn(AppMotion.standardTween(160)) + expandVertically(),
            exit = fadeOut(AppMotion.standardTween(140)) + shrinkVertically()
        ) {
            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
            } else if (!supportingText.isNullOrBlank()) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                )
            }
        }
    }
}

@Composable
fun PasswordStrengthMeter(
    password: String,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    val score = remember(password) {
        if (password.isEmpty()) 0
        else {
            var s = 0
            if (password.length >= 8) s++
            if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) s++
            if (password.any { it.isDigit() }) s++
            if (password.any { !it.isLetterOrDigit() } || password.length >= 12) s++
            s.coerceAtLeast(1)
        }
    }

    val (label, barColor) = when (score) {
        0 -> "" to colors.outline
        1 -> "Lemah" to colors.danger
        2 -> "Cukup" to colors.warning
        3 -> "Kuat" to colors.primaryEnd
        else -> "Sangat Kuat" to colors.online
    }

    val animatedColor by animateColorAsState(
        targetValue = barColor,
        animationSpec = tween(220),
        label = "strength_color"
    )

    if (password.isNotEmpty()) {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (i in 1..4) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (i <= score) animatedColor else colors.outline
                            )
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Kekuatan sandi: $label",
                style = MaterialTheme.typography.labelSmall,
                color = animatedColor
            )
        }
    }
}

@Composable
fun SkeletonShimmer(
    modifier: Modifier = Modifier,
    shape: Shape = LNTheme.shapes.medium
) {
    val colors = LNTheme.colors
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(colors.shimmerBase, colors.shimmerHighlight, colors.shimmerBase),
                    start = Offset(translate, 0f),
                    end = Offset(translate + 260f, 180f)
                )
            )
    )
}

@Composable
fun PillSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val colors = LNTheme.colors
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp)
    ) { data: SnackbarData ->
        Snackbar(
            shape = LNTheme.shapes.pill,
            containerColor = if (colors.isDark) colors.elevated else Color(0xFF0A2E23),
            contentColor = if (colors.isDark) colors.textPrimary else Color.White,
            actionColor = if (colors.isDark) colors.primaryEnd else Color(0xFF6EE7B7),
            snackbarData = data
        )
    }
}

@Composable
fun ChatBubbleContainer(
    isOutgoing: Boolean,
    modifier: Modifier = Modifier,
    showTail: Boolean = true,
    isGroupedTop: Boolean = false,
    isGroupedBottom: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LNTheme.colors
    val brush = if (isOutgoing) {
        colors.outgoingBubbleBrush
    } else {
        Brush.linearGradient(listOf(colors.incomingBubble, colors.incomingBubble))
    }
    val borderStrokeColor = if (isOutgoing) {
        Color.White.copy(alpha = 0.16f)
    } else {
        colors.incomingBubbleBorder
    }

    Box(
        modifier = modifier
            .drawWithContent {
                // Dibatasi setengah tinggi agar bubble pendek tidak terlipat
                val r = minOf(22.dp.toPx(), size.height / 2f)
                val tightR = 8.dp.toPx()
                val tailW = 8.dp.toPx()
                val w = size.width
                val h = size.height

                val topInR = if (isGroupedTop) tightR else r
                val bottomInR = if (isGroupedBottom && !showTail) tightR else r

                val path = Path().apply {
                    if (isOutgoing) {
                        val bodyRight = w - tailW
                        moveTo(r, 0f)
                        lineTo(bodyRight - topInR, 0f)
                        quadraticTo(bodyRight, 0f, bodyRight, topInR)
                        if (showTail) {
                            lineTo(bodyRight, h - 10.dp.toPx())
                            quadraticTo(bodyRight, h, w, h)
                            lineTo(r, h)
                        } else {
                            lineTo(bodyRight, h - bottomInR)
                            quadraticTo(bodyRight, h, bodyRight - bottomInR, h)
                            lineTo(r, h)
                        }
                        quadraticTo(0f, h, 0f, h - r)
                        lineTo(0f, r)
                        quadraticTo(0f, 0f, r, 0f)
                        close()
                    } else {
                        val bodyLeft = tailW
                        moveTo(bodyLeft + topInR, 0f)
                        lineTo(w - r, 0f)
                        quadraticTo(w, 0f, w, r)
                        lineTo(w, h - r)
                        quadraticTo(w, h, w - r, h)
                        if (showTail) {
                            lineTo(0f, h)
                            quadraticTo(bodyLeft, h, bodyLeft, h - 10.dp.toPx())
                        } else {
                            lineTo(bodyLeft + bottomInR, h)
                            quadraticTo(bodyLeft, h, bodyLeft, h - bottomInR)
                        }
                        lineTo(bodyLeft, topInR)
                        quadraticTo(bodyLeft, 0f, bodyLeft + topInR, 0f)
                        close()
                    }
                }
                drawPath(path = path, brush = brush)
                drawPath(
                    path = path,
                    color = borderStrokeColor,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                )
                drawContent()
            }
            .padding(
                start = if (isOutgoing) 14.dp else 20.dp,
                end = if (isOutgoing) 20.dp else 14.dp,
                top = 9.dp,
                bottom = 9.dp
            ),
        content = content
    )
}
