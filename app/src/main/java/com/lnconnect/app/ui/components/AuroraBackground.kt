package com.lnconnect.app.ui.components

import android.app.ActivityManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.lnconnect.app.R
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ParticleSeed(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val depth: Float,
    val phase: Float,
    val alpha: Float
)

@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    enableParticles: Boolean = false,
    enableTiltSensor: Boolean = false,
    intensity: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LNTheme.colors
    val reducedMotion = rememberReducedMotion()
    val context = LocalContext.current

    val isLowRam = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice == true
    }

    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var touchOffsetX by remember { mutableFloatStateOf(0f) }
    var touchOffsetY by remember { mutableFloatStateOf(0f) }

    if (enableTiltSensor && !reducedMotion && !isLowRam) {
        DisposableEffect(context) {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    // Subtle smoothed normalized tilt
                    val nx = (-event.values[0] / 9.81f).coerceIn(-1f, 1f)
                    val ny = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                    tiltX = tiltX * 0.88f + nx * 0.12f
                    tiltY = tiltY * 0.88f + ny * 0.12f
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (sensor != null) {
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
            onDispose {
                sensorManager?.unregisterListener(listener)
            }
        }
    }

    val phaseState = if (reducedMotion) {
        remember { mutableFloatStateOf(0.4f) }
    } else {
        val transition = rememberInfiniteTransition(label = "aurora")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        )
    }

    val particles = remember {
        listOf(
            ParticleSeed(0.14f, 0.18f, 2.2f, 18f, 0.3f, 0.45f),
            ParticleSeed(0.82f, 0.14f, 1.8f, 14f, 1.1f, 0.35f),
            ParticleSeed(0.28f, 0.36f, 1.5f, 24f, 2.2f, 0.30f),
            ParticleSeed(0.71f, 0.31f, 2.5f, 28f, 3.0f, 0.42f),
            ParticleSeed(0.18f, 0.62f, 2.0f, 20f, 4.1f, 0.34f),
            ParticleSeed(0.88f, 0.56f, 1.6f, 15f, 5.0f, 0.28f),
            ParticleSeed(0.45f, 0.11f, 1.9f, 22f, 1.7f, 0.40f),
            ParticleSeed(0.55f, 0.78f, 2.3f, 26f, 2.8f, 0.35f),
            ParticleSeed(0.12f, 0.86f, 1.7f, 16f, 3.7f, 0.32f),
            ParticleSeed(0.78f, 0.84f, 2.1f, 22f, 4.8f, 0.38f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .then(
                if (enableParticles && !reducedMotion) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                touchOffsetX = 0f
                                touchOffsetY = 0f
                            },
                            onDragCancel = {
                                touchOffsetX = 0f
                                touchOffsetY = 0f
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            touchOffsetX = (touchOffsetX + dragAmount.x * 0.15f).coerceIn(-36f, 36f)
                            touchOffsetY = (touchOffsetY + dragAmount.y * 0.15f).coerceIn(-36f, 36f)
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (colors.useOceanMistBackdrop) {
            Image(
                painter = painterResource(id = R.drawable.lnconnect_ocean_mist_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (colors.isDark) 0.34f else 0.26f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background.copy(alpha = if (colors.isDark) 0.55f else 0.50f))
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val activePhase = phaseState.value
            val w = size.width
            val h = size.height
            val blobAlpha = (if (colors.isDark) 0.22f else 0.08f) * intensity

            // Blob 1: Primary start top-left drifting
            val c1 = Offset(
                x = w * (0.22f + 0.12f * cos(activePhase)),
                y = h * (0.18f + 0.08f * sin(activePhase * 0.9f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primaryStart.copy(alpha = blobAlpha), Color.Transparent),
                    center = c1,
                    radius = w * 0.75f
                ),
                radius = w * 0.75f,
                center = c1
            )

            // Blob 2: Primary end top-right / mid drifting
            val c2 = Offset(
                x = w * (0.82f + 0.10f * sin(activePhase * 1.1f)),
                y = h * (0.34f + 0.10f * cos(activePhase * 0.8f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primaryEnd.copy(alpha = blobAlpha * 0.9f), Color.Transparent),
                    center = c2,
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = c2
            )

            // Blob 3: Accent bottom
            val c3 = Offset(
                x = w * (0.48f + 0.14f * sin(activePhase * 0.7f)),
                y = h * (0.82f + 0.07f * cos(activePhase))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.accent.copy(alpha = blobAlpha * 0.7f), Color.Transparent),
                    center = c3,
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = c3
            )

            if (enableParticles && !isLowRam) {
                val shiftX = tiltX * 26f + touchOffsetX
                val shiftY = tiltY * 26f + touchOffsetY
                particles.forEach { p ->
                    val driftX = if (reducedMotion) 0f else sin(activePhase + p.phase) * 8f
                    val driftY = if (reducedMotion) 0f else cos(activePhase * 0.8f + p.phase) * 8f
                    val px = (w * p.xFraction) + (shiftX * (p.depth / 24f)) + driftX
                    val py = (h * p.yFraction) + (shiftY * (p.depth / 24f)) + driftY
                    val tint = if (p.phase > 2.5f) colors.primaryEnd else colors.primaryStart
                    drawCircle(
                        color = tint.copy(alpha = if (colors.isDark) p.alpha else p.alpha * 0.6f),
                        radius = p.radiusDp * density,
                        center = Offset(px, py)
                    )
                }
            }
        }
        content()
    }
}
