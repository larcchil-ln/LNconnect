package com.lnconnect.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object AppMotion {
    const val FastMs = 180
    const val NormalMs = 280
    const val SlowMs = 360

    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val SmoothEaseOut: Easing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

    fun <T> gentleSpring() = spring<T>(
        dampingRatio = 0.86f,
        stiffness = 320f
    )

    fun <T> standardSpring() = spring<T>(
        dampingRatio = 0.82f,
        stiffness = 380f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 480f
    )

    fun <T> standardTween(
        durationMs: Int = NormalMs,
        easing: Easing = SmoothEaseOut
    ) = tween<T>(durationMillis = durationMs, easing = easing)
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        } catch (_: Exception) {
            false
        }
    }
}
