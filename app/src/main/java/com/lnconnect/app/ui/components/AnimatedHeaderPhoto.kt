package com.lnconnect.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.lnconnect.app.ui.theme.rememberReducedMotion
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Foto header beranimasi. [scrim] menjaga teks di atasnya tetap terbaca. */
@Composable
fun AnimatedHeaderPhoto(path: String, effect: String, scrim: Color, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion() || effect == "Diam"
    val phase: State<Float> = if (still) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "header").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing)),
            label = "header_phase"
        )
    }
    Box(modifier.clipToBounds()) {
        AsyncImage(
            model = File(path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                if (!still && effect == "Sinematik") {
                    val a = phase.value * 2f * PI.toFloat()
                    val zoom = 1.08f + 0.07f * sin(a)
                    scaleX = zoom
                    scaleY = zoom
                    translationX = size.width * 0.025f * cos(a)
                }
            }
        )
        Box(Modifier.fillMaxSize().background(scrim))
        if (!still) Canvas(Modifier.fillMaxSize()) {
            val t = phase.value
            val a = t * 2f * PI.toFloat()
            when (effect) {
                "Kilau" -> {
                    // Dua sapuan cahaya per siklus
                    val x = ((t * 2f) % 1f) * size.width * 2f - size.width * 0.5f
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.28f), Color.Transparent),
                            start = Offset(x - size.width * 0.2f, 0f),
                            end = Offset(x + size.width * 0.2f, size.height)
                        )
                    )
                }
                "Partikel" -> repeat(18) { i ->
                    val rise = 1f - ((t * (1 + i % 3) + i * 0.137f) % 1f)
                    val x = ((i * 0.618f) % 1f) * size.width + sin(a * 2f + i) * 6f * density
                    drawCircle(
                        Color.White.copy(alpha = 0.55f * sin(rise * PI.toFloat()).coerceAtLeast(0f)),
                        radius = (1.2f + i % 3) * density,
                        center = Offset(x, rise * size.height)
                    )
                }
                "Aurora" -> listOf(Color(0xFF2EF2A6), Color(0xFF7B61FF)).forEachIndexed { i, tint ->
                    val center = Offset(
                        size.width * (0.5f + 0.4f * cos(a + i * PI.toFloat())),
                        size.height * (0.5f + 0.35f * sin(a * 2f + i))
                    )
                    val radius = size.width * 0.45f
                    drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.35f), Color.Transparent), center, radius), radius, center)
                }
            }
        }
    }
}
