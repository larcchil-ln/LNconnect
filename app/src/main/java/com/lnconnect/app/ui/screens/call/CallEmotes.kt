package com.lnconnect.app.ui.screens.call

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.lnconnect.app.call.CallReactionEvent
import kotlinx.coroutines.flow.Flow
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class Layer(val d: String, val fill: Long = 0, val stroke: Long = 0, val width: Float = 1.8f)

private fun art(name: String, vararg layers: Layer): ImageVector {
    val b = ImageVector.Builder(name, 48.dp, 48.dp, 48f, 48f)
    layers.forEach {
        b.addPath(
            PathParser().parsePathString(it.d).toNodes(),
            fill = if (it.fill != 0L) SolidColor(Color(it.fill)) else null,
            stroke = if (it.stroke != 0L) SolidColor(Color(it.stroke)) else null,
            strokeLineWidth = it.width,
            strokeLineCap = StrokeCap.Round
        )
    }
    return b.build()
}

private const val FACE = "M3 24a21 21 0 1 0 42 0a21 21 0 1 0 -42 0"
private const val INK = 0xFF4A2A0AL
private fun face() = Layer(FACE, fill = 0xFFFFCF3F, stroke = 0xFFE8A100, width = 1.5f)
private fun line(d: String, color: Long = INK) = Layer(d, stroke = color, width = 2.6f)

/** Emote vektor buatan sendiri, tampil sama di semua HP. */
val CallEmotes: List<Pair<String, ImageVector>> = listOf(
    "love" to art(
        "love",
        Layer("M24 43C10 34 3 26 3 17C3 10 8 6 14 6C18.500 6 22 8.500 24 12C26 8.500 29.500 6 34 6C40 6 45 10 45 17C45 26 38 34 24 43Z", fill = 0xFFFF3D6E),
        line("M10 16c0 -3 2 -5 5 -5", 0xFFFFC2D2)
    ),
    "ngakak" to art(
        "ngakak", face(),
        line("M11 15l8 4l-8 4 M37 15l-8 4l8 4"),
        Layer("M12 28h24c0 8 -5 13 -12 13s-12 -5 -12 -13z", fill = INK),
        Layer("M17 38c3 -4 11 -4 14 0c-4 3 -10 3 -14 0z", fill = 0xFFFF6B7F),
        Layer("M8 24c-3 4 -6 7 -3 9s6 -2 3 -9z M40 24c3 4 6 7 3 9s-6 -2 -3 -9z", fill = 0xFF4FB8FF)
    ),
    "keren" to art(
        "keren", face(),
        Layer("M7 17h15v4a7 7 0 0 1 -14 0z M26 17h15l-1 4a7 7 0 0 1 -14 0z", fill = 0xFF17202B),
        line("M6 17h36", 0xFF17202B),
        line("M16 33c5 4 12 3 16 -2")
    ),
    "wow" to art(
        "wow", face(),
        Layer("M13 18a3 4 0 1 0 6 0a3 4 0 1 0 -6 0 M29 18a3 4 0 1 0 6 0a3 4 0 1 0 -6 0 M18 33a6 7 0 1 0 12 0a6 7 0 1 0 -12 0", fill = INK)
    ),
    "nangis" to art(
        "nangis", face(),
        line("M12 20c2 -3 6 -3 8 0 M28 20c2 -3 6 -3 8 0 M17 36c4 -5 10 -5 14 0"),
        Layer("M13 23h6v18h-6z M29 23h6v18h-6z", fill = 0xFF4FB8FF)
    ),
    "api" to art(
        "api",
        Layer("M25 3c2 9 15 15 15 27c0 9 -7 15 -16 15S8 39 8 30c0 -7 4 -11 7 -14c0 4 2 7 5 7c-2 -8 0 -15 5 -20z", fill = 0xFFFF6A1F),
        Layer("M24 24c2 6 9 8 9 14c0 4 -4 7 -9 7s-9 -3 -9 -7c0 -6 7 -8 9 -14z", fill = 0xFFFFD23F)
    ),
    "jempol" to art(
        "jempol",
        Layer("M5 21h8v22H5z", fill = 0xFF2F80ED),
        Layer("M15 22l8 -17c4 -1 7 2 6 7l-2 7h12c4 0 6 3 5 7l-4 13c-1 3 -3 4 -6 4H15z", fill = 0xFFFFCF3F, stroke = 0xFFE8A100)
    ),
    "pesta" to art(
        "pesta",
        Layer("M5 43l10 -27l17 17z", fill = 0xFF9B5CFF),
        line("M10 30l8 8", 0xFFFFD23F),
        line("M22 16c0 -6 3 -9 8 -10 M30 24c5 -4 9 -4 13 -1", 0xFF21C7A8),
        Layer("M37 8a3 3 0 1 0 6 0a3 3 0 1 0 -6 0 M40 34a3 3 0 1 0 6 0a3 3 0 1 0 -6 0 M17 6a2.500 2.500 0 1 0 5 0a2.500 2.500 0 1 0 -5 0", fill = 0xFFFF3D6E)
    )
)

private class Particle(val id: String, val icon: ImageVector, val x: Float, val delay: Int, val size: Int)

/** Emote yang melayang naik; milik sendiri di kanan, milik lawan di kiri. */
@Composable
fun FloatingReactions(events: Flow<CallReactionEvent>, modifier: Modifier = Modifier) {
    val particles = remember { mutableStateListOf<Particle>() }
    LaunchedEffect(events) {
        events.collect { e ->
            val icon = CallEmotes.firstOrNull { it.first == e.key }?.second ?: return@collect
            val base = if (e.fromPeer) 0.06f else 0.60f
            repeat(4) { i ->
                if (particles.size >= 32) particles.removeAt(0)
                particles.add(
                    Particle(
                        "${e.id}-$i", icon, base + Random.nextFloat() * 0.22f,
                        i * 140, if (i == 0) 64 else Random.nextInt(28, 46)
                    )
                )
            }
        }
    }
    BoxWithConstraints(modifier) {
        val w = maxWidth
        val h = maxHeight
        particles.forEach { p ->
            key(p.id) {
                val t = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    t.animateTo(1f, tween(2600, delayMillis = p.delay, easing = LinearEasing))
                    particles.remove(p)
                }
                Image(
                    imageVector = p.icon,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(
                            x = w * p.x + (sin(t.value * 3 * PI) * 14).toFloat().dp,
                            y = h * (0.78f - 0.58f * t.value)
                        )
                        .size(p.size.dp)
                        .graphicsLayer {
                            val pop = (t.value * 8f).coerceAtMost(1f)
                            scaleX = pop
                            scaleY = pop
                            alpha = if (t.value == 0f) 0f else ((1f - t.value) * 3f).coerceAtMost(1f)
                            rotationZ = (sin(t.value * 4 * PI) * 12).toFloat()
                        }
                )
            }
        }
    }
}
