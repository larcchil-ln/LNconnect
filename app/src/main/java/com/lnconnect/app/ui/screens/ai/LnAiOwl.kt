package com.lnconnect.app.ui.screens.ai

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lnconnect.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val OwlLid = Color(0xFF050A08)
private val OwlGlow = Color(0xFF4ADE80)
private val OwlMint = Color(0xFFB9F6D5)

/**
 * Maskot burung hantu LN AI (gambar desain final) yang hidup:
 * melayang pelan, berkedip, bergoyang sendiri, condong ke arah jari yang menyentuh area robot,
 * dan saat di-tap melompat, tersenyum, serta memercikkan kilau. [onTap] dipanggil setiap tap.
 */
@Composable
fun LnAiOwl(
    modifier: Modifier = Modifier,
    size: Dp = 250.dp,
    onTap: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val sizePx = LocalDensity.current.run { size.toPx() }

    val floatT = rememberInfiniteTransition(label = "owl_float")
    val float by floatT.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "owl_float_y"
    )
    val ringT = rememberInfiniteTransition(label = "owl_ring")
    val ring by ringT.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "owl_ring_p"
    )

    val lookX = remember { Animatable(0f) }
    val lookY = remember { Animatable(0f) }
    val hop = remember { Animatable(0f) }
    val land = remember { Animatable(0f) }
    val wiggle = remember { Animatable(0f) }
    val blink = remember { Animatable(0f) }
    val joy = remember { Animatable(0f) }
    val spark = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2400L, 5200L))
            blink.animateTo(1f, tween(90))
            blink.animateTo(0f, tween(130))
            if (Random.nextFloat() < 0.25f) {
                delay(120)
                blink.animateTo(1f, tween(80))
                blink.animateTo(0f, tween(110))
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(7000L, 12000L))
            wiggle.animateTo(1f, tween(180))
            wiggle.animateTo(-1f, tween(260))
            wiggle.animateTo(0.6f, tween(200))
            wiggle.animateTo(0f, tween(220))
        }
    }

    Box(
        modifier
            .size(size)
            .semantics { contentDescription = "Maskot LN AI, tap untuk menyapa" }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val p = event.changes.firstOrNull() ?: continue
                        if (p.pressed) {
                            val tx = ((p.position.x - this.size.width / 2f) / (this.size.width / 2f)).coerceIn(-1f, 1f)
                            val ty = ((p.position.y - this.size.height * 0.4f) / (this.size.height / 2f)).coerceIn(-1f, 1f)
                            scope.launch { lookX.animateTo(tx, spring(stiffness = Spring.StiffnessMedium)) }
                            scope.launch { lookY.animateTo(ty, spring(stiffness = Spring.StiffnessMedium)) }
                        } else {
                            scope.launch { lookX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                            scope.launch { lookY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = {
                    onTap()
                    scope.launch {
                        hop.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
                        hop.animateTo(0f, tween(240, easing = FastOutLinearInEasing))
                        land.animateTo(1f, tween(60))
                        land.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                    }
                    scope.launch {
                        wiggle.animateTo(1f, tween(120))
                        wiggle.animateTo(-1f, tween(180))
                        wiggle.animateTo(0.5f, tween(150))
                        wiggle.animateTo(0f, tween(180))
                    }
                    scope.launch {
                        spark.snapTo(0f)
                        spark.animateTo(1f, tween(900, easing = LinearOutSlowInEasing))
                    }
                    scope.launch {
                        joy.animateTo(1f, tween(120))
                        delay(850)
                        joy.animateTo(0f, tween(220))
                    }
                })
            }
    ) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.95f)
                    translationY = float * sizePx * 0.018f - hop.value * sizePx * 0.10f
                    translationX = lookX.value * sizePx * 0.025f
                    rotationZ = lookX.value * 4f + wiggle.value * 4f
                    scaleX = 1f - hop.value * 0.03f + land.value * 0.05f
                    scaleY = 1f + hop.value * 0.04f - land.value * 0.06f
                }
        ) {
            Image(
                painter = painterResource(R.drawable.ln_ai_owl),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.radialGradient(
                                0.0f to Color.Black,
                                0.70f to Color.Black,
                                1.0f to Color.Transparent,
                                center = center,
                                radius = this.size.minDimension * 0.625f
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            )
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width
                val closed = maxOf(blink.value, joy.value)

                val bubble = Offset(w * 0.855f, w * 0.20f)
                drawCircle(
                    color = OwlGlow.copy(alpha = (1f - ring) * 0.35f),
                    radius = w * (0.09f + 0.07f * ring),
                    center = bubble,
                    style = Stroke(width = w * 0.006f)
                )

                if (closed > 0.01f) {
                    val eyes = listOf(
                        Triple(0.375f, 0.330f, 0.078f),
                        Triple(0.618f, 0.288f, 0.066f)
                    )
                    eyes.forEach { (fx, fy, fr) ->
                        val cx = w * fx
                        val cy = w * fy
                        val r = w * fr * 1.06f
                        val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r)) }
                        clipPath(circle) {
                            drawRect(
                                color = OwlLid,
                                topLeft = Offset(cx - r, cy - r),
                                size = Size(r * 2f, r * 2f * closed)
                            )
                        }
                        if (joy.value > 0.01f) {
                            drawArc(
                                color = OwlGlow.copy(alpha = joy.value),
                                startAngle = 200f,
                                sweepAngle = 140f,
                                useCenter = false,
                                topLeft = Offset(cx - r * 0.62f, cy - r * 0.45f),
                                size = Size(r * 1.24f, r * 1.1f),
                                style = Stroke(width = w * 0.016f, cap = StrokeCap.Round)
                            )
                        } else if (closed > 0.9f) {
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

                val p = spark.value
                if (p < 0.999f) {
                    val origin = Offset(w * 0.5f, w * 0.22f)
                    for (i in 0 until 10) {
                        val ang = (i * 36f + 12f) * (PI.toFloat() / 180f)
                        val dist = w * (0.20f + 0.09f * (i % 3)) * p
                        val pos = Offset(origin.x + cos(ang) * dist, origin.y + sin(ang) * dist - w * 0.05f * p)
                        val col = when (i % 3) {
                            0 -> OwlGlow
                            1 -> OwlMint
                            else -> Color.White
                        }
                        drawCircle(
                            color = col.copy(alpha = (1f - p).coerceIn(0f, 1f)),
                            radius = w * 0.013f * (1f - p * 0.5f),
                            center = pos
                        )
                    }
                }
            }
        }
    }
}
