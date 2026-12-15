package com.lnconnect.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object AppMotion {
    const val FastMs = 180
    const val NormalMs = 260
    const val SlowMs = 320

    fun <T> standardSpring() = spring<T>(
        dampingRatio = 0.8f,
        stiffness = 380f
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 460f
    )

    fun <T> standardTween(durationMs: Int = NormalMs) = tween<T>(durationMillis = durationMs)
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
