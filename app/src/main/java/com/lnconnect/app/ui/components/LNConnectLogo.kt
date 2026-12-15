package com.lnconnect.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.theme.LNTheme

@Composable
fun LNConnectLogo(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    drawProgress: Float = 1f,
    fillAlpha: Float = 1f,
    glowAlpha: Float = 0.45f,
    contentDescriptionText: String = "Logo LNConnect"
) {
    val colors = LNTheme.colors

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = contentDescriptionText }
    ) {
        val w = this.size.width
        val h = this.size.height
        val strokeWidth = w * 0.068f

        // Subtle ambient glow behind logo
        if (glowAlpha > 0.01f) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.primaryStart.copy(alpha = glowAlpha * 0.55f),
                        colors.primaryEnd.copy(alpha = glowAlpha * 0.25f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(w * 0.5f, h * 0.5f)
            )
        }

        // Chat bubble outer path with crisp notch on right and tail on bottom-left
        val bubblePath = Path().apply {
            moveTo(w * 0.16f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.47f)
            moveTo(w * 0.84f, h * 0.56f)
            lineTo(w * 0.84f, h * 0.74f)
            lineTo(w * 0.44f, h * 0.74f)
            lineTo(w * 0.24f, h * 0.88f)
            lineTo(w * 0.24f, h * 0.74f)
            lineTo(w * 0.16f, h * 0.74f)
            close()
        }

        // Soundwave pulse inside bubble
        val wavePath = Path().apply {
            moveTo(w * 0.16f, h * 0.49f)
            lineTo(w * 0.30f, h * 0.49f)
            lineTo(w * 0.37f, h * 0.35f)
            lineTo(w * 0.47f, h * 0.64f)
            lineTo(w * 0.57f, h * 0.33f)
            lineTo(w * 0.65f, h * 0.52f)
            lineTo(w * 0.84f, h * 0.52f)
        }

        val gradientBrush = Brush.linearGradient(
            colors = listOf(colors.primaryStart, colors.primaryEnd),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )

        // Subtle inner translucent fill once drawn
        if (fillAlpha > 0.01f) {
            val fillPath = Path().apply {
                moveTo(w * 0.16f, h * 0.22f)
                lineTo(w * 0.84f, h * 0.22f)
                lineTo(w * 0.84f, h * 0.74f)
                lineTo(w * 0.44f, h * 0.74f)
                lineTo(w * 0.24f, h * 0.88f)
                lineTo(w * 0.24f, h * 0.74f)
                lineTo(w * 0.16f, h * 0.74f)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        colors.primaryStart.copy(alpha = 0.14f * fillAlpha),
                        colors.primaryEnd.copy(alpha = 0.10f * fillAlpha)
                    )
                )
            )
        }

        val clampedProgress = drawProgress.coerceIn(0f, 1f)
        if (clampedProgress >= 0.999f) {
            drawPath(
                path = bubblePath,
                brush = gradientBrush,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = wavePath,
                brush = gradientBrush,
                style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else if (clampedProgress > 0f) {
            val bubbleMeasure = PathMeasure().apply { setPath(bubblePath, false) }
            val trimmedBubble = Path()
            bubbleMeasure.getSegment(0f, bubbleMeasure.length * clampedProgress, trimmedBubble, true)
            drawPath(
                path = trimmedBubble,
                brush = gradientBrush,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            val waveProgress = ((clampedProgress - 0.25f) / 0.75f).coerceIn(0f, 1f)
            if (waveProgress > 0f) {
                val waveMeasure = PathMeasure().apply { setPath(wavePath, false) }
                val trimmedWave = Path()
                waveMeasure.getSegment(0f, waveMeasure.length * waveProgress, trimmedWave, true)
                drawPath(
                    path = trimmedWave,
                    brush = gradientBrush,
                    style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        // Signature magenta dot
        if (fillAlpha > 0.05f) {
            drawCircle(
                color = colors.accent.copy(alpha = fillAlpha),
                radius = w * 0.044f,
                center = Offset(w * 0.68f, h * 0.63f)
            )
        }
    }
}
