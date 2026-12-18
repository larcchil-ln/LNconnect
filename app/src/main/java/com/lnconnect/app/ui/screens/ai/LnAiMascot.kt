package com.lnconnect.app.ui.screens.ai

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lnconnect.app.R

private val Mint = Color(0xFFB9F6D5)
private val Leaf = Color(0xFF22C55E)
private val Deep = Color(0xFF0B7A4B)
private val Visor = Color(0xFF06241A)

/** Maskot robot LN AI, digambar dengan Canvas (tanpa aset gambar tambahan). */
@Composable
fun LnAiMascot(
    modifier: Modifier = Modifier,
    size: Dp = 210.dp,
    animated: Boolean = true,
    showOrbit: Boolean = true
) {
    val px = androidx.compose.ui.platform.LocalDensity.current.run { size.toPx() }
    val float = if (animated) {
        val t = rememberInfiniteTransition(label = "mascot_float")
        t.animateFloat(
            initialValue = -1f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "mascot_float_y"
        ).value
    } else 0f
    val twinkle = if (animated) {
        val t = rememberInfiniteTransition(label = "mascot_twinkle")
        t.animateFloat(
            initialValue = 0.35f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
            label = "mascot_twinkle_a"
        ).value
    } else 1f

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.width
            // Glow di belakang
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Mint.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(w * 0.5f, w * 0.52f), radius = w * 0.55f
                ),
                radius = w * 0.55f, center = Offset(w * 0.5f, w * 0.52f)
            )
            if (showOrbit) orbit(w, front = false)
        }
        Box(Modifier.size(size).graphicsLayer { translationY = float * px * 0.018f }) {
            Canvas(Modifier.size(size)) { robot(this.size.width) }
            Image(
                painter = painterResource(R.drawable.lnconnect_app_icon),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.105f)
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        translationX = px * 0.447f
                        translationY = px * 0.69f
                    }
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.026f))
            )
        }
        Canvas(Modifier.size(size)) {
            val w = this.size.width
            if (showOrbit) orbit(w, front = true)
            val a = twinkle
            sparkle(Offset(w * 0.20f, w * 0.30f), w * 0.045f, Mint.copy(alpha = a))
            sparkle(Offset(w * 0.80f, w * 0.16f), w * 0.03f, Mint.copy(alpha = 1.35f - a))
            sparkle(Offset(w * 0.86f, w * 0.78f), w * 0.04f, Mint.copy(alpha = a))
            sparkle(Offset(w * 0.12f, w * 0.72f), w * 0.026f, Mint.copy(alpha = 1.35f - a))
        }
    }
}

private fun DrawScope.orbit(w: Float, front: Boolean) {
    rotate(-9f, pivot = Offset(w * 0.5f, w * 0.62f)) {
        val ringBrush = Brush.horizontalGradient(
            listOf(Mint.copy(alpha = 0.10f), Mint.copy(alpha = 0.85f), Mint.copy(alpha = 0.10f))
        )
        drawArc(
            brush = ringBrush,
            startAngle = if (front) 0f else 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.04f, w * 0.50f),
            size = Size(w * 0.92f, w * 0.24f),
            style = Stroke(width = w * 0.008f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x, c.y - r)
        quadraticBezierTo(c.x, c.y, c.x + r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y + r)
        quadraticBezierTo(c.x, c.y, c.x - r, c.y)
        quadraticBezierTo(c.x, c.y, c.x, c.y - r)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.robot(w: Float) {
    val shell = Brush.verticalGradient(listOf(Color.White, Color(0xFFD9F5E6)))
    val cup = Brush.verticalGradient(listOf(Leaf, Deep))

    // Lengan
    drawRoundRect(shell, Offset(w * 0.255f, w * 0.64f), Size(w * 0.09f, w * 0.19f), CornerRadius(w * 0.045f))
    drawRoundRect(shell, Offset(w * 0.655f, w * 0.64f), Size(w * 0.09f, w * 0.19f), CornerRadius(w * 0.045f))
    // Badan
    drawRoundRect(shell, Offset(w * 0.33f, w * 0.60f), Size(w * 0.34f, w * 0.30f), CornerRadius(w * 0.15f))
    drawRoundRect(
        Color(0xFF7BD9A8).copy(alpha = 0.35f), Offset(w * 0.33f, w * 0.80f),
        Size(w * 0.34f, w * 0.10f), CornerRadius(w * 0.05f)
    )
    // Headband
    drawArc(
        Color(0xFFE8FBF1), 195f, 150f, false,
        Offset(w * 0.215f, w * 0.085f), Size(w * 0.57f, w * 0.46f),
        style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
    )
    // Ear cups
    drawRoundRect(cup, Offset(w * 0.17f, w * 0.30f), Size(w * 0.10f, w * 0.17f), CornerRadius(w * 0.05f))
    drawRoundRect(cup, Offset(w * 0.73f, w * 0.30f), Size(w * 0.10f, w * 0.17f), CornerRadius(w * 0.05f))
    // Kepala
    drawRoundRect(shell, Offset(w * 0.24f, w * 0.18f), Size(w * 0.52f, w * 0.40f), CornerRadius(w * 0.19f))
    // Visor gelap
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF0B3B29), Visor)),
        Offset(w * 0.285f, w * 0.235f), Size(w * 0.43f, w * 0.28f), CornerRadius(w * 0.13f)
    )
    // Pipi
    drawCircle(Color(0xFF34D399).copy(alpha = 0.30f), w * 0.022f, Offset(w * 0.345f, w * 0.445f))
    drawCircle(Color(0xFF34D399).copy(alpha = 0.30f), w * 0.022f, Offset(w * 0.655f, w * 0.445f))
    // Mata tersenyum ^ ^
    val eye = Stroke(width = w * 0.026f, cap = StrokeCap.Round)
    drawArc(Mint, 200f, 140f, false, Offset(w * 0.355f, w * 0.335f), Size(w * 0.10f, w * 0.085f), style = eye)
    drawArc(Mint, 200f, 140f, false, Offset(w * 0.545f, w * 0.335f), Size(w * 0.10f, w * 0.085f), style = eye)
    // Kilau di kepala
    drawArc(
        Color.White.copy(alpha = 0.7f), 205f, 40f, false,
        Offset(w * 0.27f, w * 0.20f), Size(w * 0.20f, w * 0.20f),
        style = Stroke(width = w * 0.012f, cap = StrokeCap.Round)
    )
}
