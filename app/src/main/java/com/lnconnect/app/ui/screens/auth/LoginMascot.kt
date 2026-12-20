package com.lnconnect.app.ui.screens.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lnconnect.app.R
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val OwlLid = Color(0xFF050A08)
private val OwlGlow = Color(0xFF4ADE80)

// Posisi mata pada gambar (pecahan dari lebar): x, y, jari-jari.
private val OwlEyes = listOf(
    Triple(0.372f, 0.317f, 0.077f),
    Triple(0.614f, 0.293f, 0.066f)
)

/**
 * Burung hantu LN di layar masuk (desain sama dengan maskot LN AI).
 *
 * Interaktif:
 *  - Mata menyala berdenyut dan berkedip sendiri; sesekali mengepak kecil.
 *  - Ketuk: melompat senang + percikan kilau.
 *  - Geser horizontal: kepalanya ikut menoleh/condong ke arah jari.
 *  - Condong ke arah ketikan saat mengisi nama, menutup mata saat password
 *    (mengintip bila password terlihat), dan murung saat gagal.
 *  - [flying] = true (login berhasil): jongkok sebentar, mengepak, lalu terbang ke atas layar.
 */
@Composable
fun LoginMascot(
    typedLength: Int,
    watching: Boolean,
    secret: Boolean,
    peek: Boolean,
    sad: Boolean,
    flying: Boolean = false
) {
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    // ---- Keadaan dari form ----
    val typedLook by animateFloatAsState(
        if (watching) (typedLength / 24f).coerceIn(0f, 1f) * 2f - 1f else 0f, spring(), label = "look"
    )
    val down by animateFloatAsState(if (watching) 1f else 0f, spring(), label = "down")
    val cover by animateFloatAsState(
        if (!secret) 0f else if (peek) 0.45f else 1f,
        spring(dampingRatio = 0.65f, stiffness = 300f), label = "cover"
    )
    val droop by animateFloatAsState(if (sad) 1f else 0f, spring(), label = "droop")

    // ---- Geser jari: burung menoleh ----
    var dragging by remember { mutableStateOf(false) }
    var dragTarget by remember { mutableFloatStateOf(0f) }
    val dragLook by animateFloatAsState(
        if (dragging) dragTarget else 0f,
        spring(dampingRatio = 0.55f, stiffness = 260f), label = "drag_look"
    )
    val look = if (dragging || dragLook != 0f) dragLook else typedLook

    // ---- Animasi idle ----
    val inf = rememberInfiniteTransition(label = "owl_idle")
    val float by inf.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "owl_float_y"
    )
    val glowPulse by inf.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eye_glow"
    )

    // Kedip acak
    val blink = remember { Animatable(0f) }
    LaunchedEffect(flying, reduced) {
        if (flying || reduced) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(2200, 5200))
            blink.animateTo(1f, tween(70))
            blink.animateTo(0f, tween(120))
            // kadang kedip dua kali
            if (Random.nextInt(4) == 0) {
                delay(90)
                blink.animateTo(1f, tween(70))
                blink.animateTo(0f, tween(120))
            }
        }
    }

    // Kepak kecil sesekali (idle flutter)
    val flutter = remember { Animatable(0f) }
    LaunchedEffect(flying, reduced) {
        if (flying || reduced) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(6000, 11000))
            flutter.snapTo(0f)
            flutter.animateTo(1f, tween(700, easing = LinearEasing))
        }
    }

    // ---- Ketuk: lompat + kilau ----
    val hop = remember { Animatable(0f) }
    var sparkleSeed by remember { mutableStateOf(0) }
    val sparkle = remember { Animatable(1f) }
    fun onTapOwl() {
        if (flying) return
        sparkleSeed = Random.nextInt()
        scope.launch { hop.snapTo(0f); hop.animateTo(1f, tween(620, easing = LinearEasing)) }
        scope.launch { sparkle.snapTo(0f); sparkle.animateTo(1f, tween(900, easing = LinearEasing)) }
    }

    // ---- Terbang saat login berhasil ----
    val flight = remember { Animatable(0f) }
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val screenHPx = with(LocalDensity.current) { screenH.toPx() }
    LaunchedEffect(flying) {
        if (flying) {
            if (reduced) flight.animateTo(1f, tween(350)) else flight.animateTo(1f, tween(1150, easing = LinearEasing))
        } else {
            flight.snapTo(0f)
        }
    }

    val sizeDp = 170.dp
    val sizePx = with(LocalDensity.current) { sizeDp.toPx() }

    // Hitung transformasi terbang
    val t = flight.value
    val crouchEnd = 0.2f
    val crouch = if (t < crouchEnd) t / crouchEnd else 1f
    val u = if (t < crouchEnd) 0f else ((t - crouchEnd) / (1f - crouchEnd)).coerceIn(0f, 1f)
    val flap = if (flying && !reduced && t > 0.05f) sin(t * 2f * PI.toFloat() * 8f) else 0f
    val hopY = sin(hop.value * PI.toFloat())
    val wiggle = sin(hop.value * 3f * 2f * PI.toFloat()) * (1f - hop.value)
    val flutterWiggle = sin(flutter.value * 5f * 2f * PI.toFloat()) * (1f - flutter.value)

    Box(
        Modifier
            .size(sizeDp)
            .pointerInput(Unit) { detectTapGestures(onTap = { onTapOwl() }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { dragging = false; dragTarget = 0f },
                    onDragCancel = { dragging = false; dragTarget = 0f },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        dragTarget = (dragTarget + amount / (size.width * 0.5f)).coerceIn(-1f, 1f)
                    }
                )
            }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.95f)
                val fly = if (reduced) 0f else u * u
                translationY = float * sizePx * 0.018f + down * sizePx * 0.015f + droop * sizePx * 0.02f -
                    hopY * sizePx * 0.14f +
                    crouch * (1f - u) * sizePx * 0.03f -
                    fly * (screenHPx * 1.15f)
                translationX = look * sizePx * 0.03f + (if (flying) sin(u * 9f) * sizePx * 0.05f * u else 0f)
                rotationZ = look * 5f + droop * -3f + wiggle * 6f + flutterWiggle * 2.5f +
                    (if (flying) sin(u * 7f) * 7f * u else 0f)
                val s = 1f - u * 0.4f
                scaleX = s * (1f + flap * 0.09f + flutterWiggle * 0.03f)
                scaleY = s * (1f - crouch * (1f - u) * 0.12f - flap * 0.05f + hopY * 0.04f)
                alpha = if (reduced) 1f - t else 1f - ((u - 0.72f) / 0.28f).coerceIn(0f, 1f)
            }
    ) {
        Image(
            painter = painterResource(R.drawable.ln_ai_owl),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width

            // Cahaya mata berdenyut (lebih terang saat memperhatikan / mau terbang).
            val boost = 0.55f + 0.45f * glowPulse + (if (watching) 0.25f else 0f) + crouch * 0.3f
            val eyeOpen = 1f - maxOf(cover, droop * 0.4f, blink.value)
            if (eyeOpen > 0.05f) {
                OwlEyes.forEach { (fx, fy, fr) ->
                    val c = Offset(w * fx, w * fy)
                    val rad = w * fr * 2.1f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(OwlGlow.copy(alpha = 0.32f * boost * eyeOpen), Color.Transparent),
                            center = c, radius = rad
                        ),
                        radius = rad, center = c, blendMode = BlendMode.Plus
                    )
                }
            }

            // Kelopak: tertutup penuh saat password, setengah terkulai saat sedih, kedip sesaat.
            val closed = maxOf(cover, droop * 0.4f, blink.value)
            if (closed > 0.01f) {
                OwlEyes.forEach { (fx, fy, fr) ->
                    val cx = w * fx
                    val cy = w * fy
                    val r = w * fr * 1.06f
                    val circle = Path().apply { addOval(Rect(Offset(cx, cy), r)) }
                    clipPath(circle) {
                        drawRect(
                            color = OwlLid,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2f, r * 2f * closed)
                        )
                    }
                    if (cover > 0.9f) {
                        drawLine(
                            color = OwlGlow.copy(alpha = 0.8f),
                            start = Offset(cx - r * 0.55f, cy),
                            end = Offset(cx + r * 0.55f, cy),
                            strokeWidth = w * 0.008f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Percikan kilau saat diketuk.
            if (sparkle.value < 1f) drawSparkles(sparkleSeed, sparkle.value)

            // Jejak cahaya saat terbang.
            if (flying && !reduced && u > 0f) drawFlightTrail(u, flap)
        }
    }
}

private fun DrawScope.drawSparkles(seed: Int, p: Float) {
    val rnd = Random(seed)
    val w = size.width
    val origin = Offset(w * 0.5f, w * 0.3f)
    repeat(9) { i ->
        val angle = (-PI.toFloat() * 0.95f) + rnd.nextFloat() * (PI.toFloat() * 0.9f)
        val dist = w * (0.28f + rnd.nextFloat() * 0.32f) * (0.35f + p * 0.65f)
        val c = origin + Offset(cos(angle) * dist, sin(angle) * dist)
        val a = (1f - p).coerceIn(0f, 1f)
        val r = w * (0.025f + rnd.nextFloat() * 0.025f) * (1f - p * 0.4f)
        drawStar(c, r, OwlGlow.copy(alpha = a), if (i % 2 == 0) 0f else 0.4f)
    }
}

private fun DrawScope.drawStar(c: Offset, r: Float, color: Color, rot: Float) {
    val path = Path()
    for (k in 0 until 8) {
        val ang = rot + k * (PI.toFloat() / 4f)
        val rad = if (k % 2 == 0) r else r * 0.32f
        val x = c.x + cos(ang) * rad
        val y = c.y + sin(ang) * rad
        if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

private fun DrawScope.drawFlightTrail(u: Float, flap: Float) {
    val w = size.width
    val fade = (1f - u * 0.6f).coerceIn(0f, 1f)
    repeat(10) { i ->
        val k = i / 9f
        val spread = sin(i * 2.3f + u * 12f) * w * 0.16f * (0.4f + k)
        val c = Offset(w * 0.5f + spread, w * (0.88f + k * 0.9f * (0.4f + u)))
        val r = w * (0.06f - k * 0.04f).coerceAtLeast(0.01f)
        drawCircle(
            color = OwlGlow.copy(alpha = (0.55f - k * 0.5f).coerceAtLeast(0f) * fade),
            radius = r, center = c, blendMode = BlendMode.Plus
        )
    }
    // Kilau angin di sisi kiri-kanan, ikut irama kepakan.
    val side = w * (0.42f + 0.04f * flap)
    drawStar(Offset(w * 0.5f - side, w * 0.55f), w * 0.03f, OwlGlow.copy(alpha = 0.7f * fade), 0.2f)
    drawStar(Offset(w * 0.5f + side, w * 0.6f), w * 0.025f, OwlGlow.copy(alpha = 0.6f * fade), 0.5f)
}
