package com.lnconnect.app.ui.screens.ai

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val OrbGreen = Color(0xFF4ADE80)
private val OrbCyan = Color(0xFF22D3EE)
private val OrbMint = Color(0xFFB9F6D5)
private val OrbGold = Color(0xFFFBBF24)
private val OrbRed = Color(0xFFF87171)
private val OrbDim = Color(0xFF6EE7B7)

private const val TWO_PI = (2.0 * PI).toFloat()
private const val DEG_TO_RAD = (PI / 180.0).toFloat()

/**
 * Orb Nana: inti bercahaya, cincin berputar, dan batang spektrum melingkar yang bereaksi pada [level]
 * (suara mikrofon saat mendengar, suara AI saat bicara). Warna berganti sesuai [phase].
 */
@Composable
fun LnAiVoiceOrb(phase: VoicePhase, level: Float, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")
    val spin by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing)), label = "spin"
    )
    val spinFast by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "spinFast"
    )
    val clock by transition.animateFloat(
        initialValue = 0f, targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "clock"
    )
    val lv by animateFloatAsState(
        targetValue = level.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "level"
    )
    val accent by animateColorAsState(
        targetValue = when (phase) {
            VoicePhase.Listening -> OrbGreen
            VoicePhase.Thinking -> OrbCyan
            VoicePhase.Speaking -> OrbMint
            VoicePhase.Error -> OrbRed
            else -> OrbDim
        },
        animationSpec = tween(450), label = "accent"
    )
    val intensity by animateFloatAsState(
        targetValue = when (phase) {
            VoicePhase.Listening, VoicePhase.Speaking -> 1f
            VoicePhase.Thinking -> 0.85f
            VoicePhase.Error -> 0.7f
            else -> 0.45f
        },
        animationSpec = tween(500), label = "intensity"
    )

    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val c = center
        val r = size.minDimension / 2f
        val breathe = 0.5f + 0.5f * sin(clock)
        val listening = phase == VoicePhase.Listening
        val speaking = phase == VoicePhase.Speaking
        val thinking = phase == VoicePhase.Thinking
        val drive = when {
            listening || speaking -> lv
            thinking -> 0.18f + 0.12f * breathe
            else -> 0.05f * breathe
        }

        // 1) Cahaya luar
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to accent.copy(alpha = ((0.22f + 0.38f * drive) * intensity).coerceIn(0f, 1f)),
                0.55f to accent.copy(alpha = (0.08f * intensity).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = c, radius = r
            ),
            radius = r, center = c
        )

        // 2) Batang spektrum melingkar
        val bars = 72
        val inner = r * 0.60f
        for (i in 0 until bars) {
            val a = i.toFloat() / bars * TWO_PI + spin * DEG_TO_RAD
            val wave = abs(sin(a * 3f + clock * 2f) * cos(a * 5f - clock))
            val amp = when {
                listening || speaking -> drive * (0.30f + 0.70f * wave)
                thinking -> 0.10f + 0.14f * abs(sin(a * 4f + clock * 3f))
                else -> 0.03f
            }
            val len = r * (0.025f + 0.24f * amp)
            val dx = cos(a)
            val dy = sin(a)
            drawLine(
                color = accent.copy(alpha = ((0.35f + 0.65f * amp) * intensity).coerceIn(0f, 1f)),
                start = Offset(c.x + dx * inner, c.y + dy * inner),
                end = Offset(c.x + dx * (inner + len), c.y + dy * (inner + len)),
                strokeWidth = r * 0.014f,
                cap = StrokeCap.Round
            )
        }

        // 3) Cincin HUD berputar
        val r1 = r * 0.90f
        rotate(degrees = spin, pivot = c) {
            for (k in 0 until 3) {
                drawArc(
                    color = accent.copy(alpha = (0.55f * intensity).coerceIn(0f, 1f)),
                    startAngle = k * 120f + 8f, sweepAngle = 70f, useCenter = false,
                    topLeft = Offset(c.x - r1, c.y - r1), size = Size(r1 * 2f, r1 * 2f),
                    style = Stroke(width = r * 0.012f, cap = StrokeCap.Round)
                )
            }
        }
        val r2 = r * 0.80f
        rotate(degrees = -spinFast, pivot = c) {
            for (k in 0 until 6) {
                drawArc(
                    color = accent.copy(alpha = (0.35f * intensity).coerceIn(0f, 1f)),
                    startAngle = k * 60f, sweepAngle = 18f, useCenter = false,
                    topLeft = Offset(c.x - r2, c.y - r2), size = Size(r2 * 2f, r2 * 2f),
                    style = Stroke(width = r * 0.008f, cap = StrokeCap.Round)
                )
            }
        }
        drawCircle(
            color = accent.copy(alpha = (0.18f * intensity).coerceIn(0f, 1f)),
            radius = r * 0.55f, center = c, style = Stroke(width = r * 0.004f)
        )

        // Aksen emas tipis saat AI bicara
        if (speaking) {
            val rg = r * 0.95f
            rotate(degrees = spinFast, pivot = c) {
                drawArc(
                    color = OrbGold.copy(alpha = (0.35f + 0.5f * lv).coerceIn(0f, 1f)),
                    startAngle = 0f, sweepAngle = 24f, useCenter = false,
                    topLeft = Offset(c.x - rg, c.y - rg), size = Size(rg * 2f, rg * 2f),
                    style = Stroke(width = r * 0.016f, cap = StrokeCap.Round)
                )
            }
        }

        // Komet berputar saat berpikir
        if (thinking) {
            val rc = r * 0.72f
            rotate(degrees = clock / TWO_PI * 360f, pivot = c) {
                for (k in 0 until 8) {
                    drawArc(
                        color = accent.copy(alpha = (0.85f - k * 0.10f).coerceAtLeast(0f)),
                        startAngle = -k * 9f, sweepAngle = 9f, useCenter = false,
                        topLeft = Offset(c.x - rc, c.y - rc), size = Size(rc * 2f, rc * 2f),
                        style = Stroke(width = r * 0.02f)
                    )
                }
            }
        }

        // 4) Inti
        val coreR = r * (0.30f + 0.04f * breathe + 0.12f * drive)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to accent.copy(alpha = (0.55f * intensity).coerceIn(0f, 1f)),
                1.0f to Color.Transparent,
                center = c, radius = coreR * 2.1f
            ),
            radius = coreR * 2.1f, center = c
        )
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to Color.White.copy(alpha = 0.95f),
                0.45f to accent,
                1.0f to accent.copy(alpha = 0.25f),
                center = c, radius = coreR
            ),
            radius = coreR, center = c
        )
    }
}

@Composable
private fun VoiceRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    container: Color,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(size).clip(CircleShape).background(container).clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size * 0.45f))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
    }
}

/** Layar penuh mode suara. Orb diketuk untuk menyela AI atau melanjutkan mendengar. */
@Composable
fun LnAiVoiceModeScreen(
    controller: LnAiVoiceMode,
    languageLabel: String,
    onClose: () -> Unit,
    /** True bila panggilan "Hei Nana" aktif: ditampilkan sebagai petunjuk saat mode suara dijeda. */
    wakeHint: Boolean = false
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val level by controller.level.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(onBack = onClose)

    val status = when (state.phase) {
        VoicePhase.Listening -> "Mendengarkan…"
        VoicePhase.Thinking -> "Berpikir…"
        VoicePhase.Speaking -> "Berbicara · ketuk orb untuk menyela"
        VoicePhase.Paused ->
            if (wakeHint) "Dijeda · ucapkan \"Hei Nana\" atau ketuk orb" else "Dijeda · ketuk orb untuk bicara"
        VoicePhase.Idle -> "Ketuk orb untuk mulai"
        VoicePhase.Error -> state.message ?: "Terjadi kesalahan. Ketuk orb untuk mencoba lagi."
    }
    val captionText = when (state.phase) {
        VoicePhase.Listening, VoicePhase.Thinking -> state.userText
        VoicePhase.Speaking -> state.aiText
        else -> ""
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF010806), Color(0xFF03150F), Color(0xFF064E33))))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Nana", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(languageLabel, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.size(300.dp).clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controller.onOrbTap() },
                contentAlignment = Alignment.Center
            ) {
                LnAiVoiceOrb(phase = state.phase, level = level, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(20.dp))
            Text(
                status,
                color = if (state.phase == VoicePhase.Error) OrbRed else OrbMint,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    captionText,
                    color = Color.White.copy(alpha = if (state.phase == VoicePhase.Speaking) 0.95f else 0.65f),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.weight(1f))
            state.voiceNote?.let { note ->
                Text(
                    note,
                    color = OrbGold.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.Top) {
                val micOn = state.phase == VoicePhase.Listening
                VoiceRoundButton(
                    icon = if (micOn) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    label = if (micOn) "Jeda" else "Bicara",
                    container = Color.White.copy(alpha = 0.14f),
                    size = 60.dp,
                    onClick = { controller.toggleMic() }
                )
                VoiceRoundButton(
                    icon = Icons.Rounded.Close,
                    label = "Akhiri",
                    container = Color(0xFFE11D48),
                    size = 60.dp,
                    onClick = onClose
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
