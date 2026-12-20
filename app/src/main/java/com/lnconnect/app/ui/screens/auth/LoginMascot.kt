package com.lnconnect.app.ui.screens.auth

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lnconnect.app.R

private val OwlLid = Color(0xFF050A08)
private val OwlGlow = Color(0xFF4ADE80)

/**
 * Burung hantu LN di layar masuk: desainnya sama dengan maskot LN AI (gambar ln_ai_owl).
 * Condong ke arah ketikan saat mengisi nama, menutup mata saat password (mengintip bila password terlihat),
 * dan murung saat gagal.
 */
@Composable
fun LoginMascot(typedLength: Int, watching: Boolean, secret: Boolean, peek: Boolean, sad: Boolean) {
    val look by animateFloatAsState(
        if (watching) (typedLength / 24f).coerceIn(0f, 1f) * 2f - 1f else 0f, spring(), label = "look"
    )
    val down by animateFloatAsState(if (watching) 1f else 0f, spring(), label = "down")
    val cover by animateFloatAsState(
        if (!secret) 0f else if (peek) 0.45f else 1f,
        spring(dampingRatio = 0.65f, stiffness = 300f), label = "cover"
    )
    val droop by animateFloatAsState(if (sad) 1f else 0f, spring(), label = "droop")
    val float by rememberInfiniteTransition(label = "owl_float").animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "owl_float_y"
    )
    val sizeDp = 170.dp
    val sizePx = with(LocalDensity.current) { sizeDp.toPx() }

    Box(
        Modifier
            .size(sizeDp)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.95f)
                translationY = float * sizePx * 0.018f + down * sizePx * 0.015f + droop * sizePx * 0.02f
                translationX = look * sizePx * 0.025f
                rotationZ = look * 4f + droop * -3f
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
            // Kelopak: tertutup penuh saat password, setengah terkulai saat sedih.
            val closed = maxOf(cover, droop * 0.4f)
            if (closed > 0.01f) {
                val eyes = listOf(
                    Triple(0.375f, 0.330f, 0.078f),
                    Triple(0.618f, 0.288f, 0.066f)
                )
                eyes.forEach { (fx, fy, fr) ->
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
        }
    }
}
