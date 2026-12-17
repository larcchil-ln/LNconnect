package com.lnconnect.app.ui.screens.auth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

/** Burung hantu LN: melirik saat mengetik, menutup mata saat password, sedih saat gagal. */
@Composable
fun LoginMascot(typedLength: Int, watching: Boolean, secret: Boolean, peek: Boolean, sad: Boolean) {
    val look by animateFloatAsState(
        if (watching) (typedLength / 24f).coerceIn(0f, 1f) * 2f - 1f else 0f, spring(), label = "look"
    )
    val down by animateFloatAsState(if (watching) 1f else 0f, spring(), label = "down")
    val cover by animateFloatAsState(
        if (!secret) 0f else if (peek) 0.62f else 1f,
        spring(dampingRatio = 0.65f, stiffness = 300f), label = "cover"
    )
    val body = Color(0xFF2F7F8F)
    val wing = Color(0xFF1F5F73)
    val face = Color(0xFFE6F6F4)
    val ink = Color(0xFF12303A)
    val beak = Color(0xFFF4B74A)

    // Kanvas desain 200 x 180
    Canvas(Modifier.size(width = 180.dp, height = 162.dp)) {
        val u = size.width / 200f
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun oval(c: Color, x: Float, y: Float, w: Float, h: Float) =
            drawOval(c, p(x, y), Size(w * u, h * u))
        fun tri(c: Color, a: Offset, b: Offset, d: Offset) = drawPath(Path().apply {
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); close()
        }, c)

        tri(body, p(45f, 60f), p(48f, 8f), p(92f, 34f))
        tri(body, p(155f, 60f), p(152f, 8f), p(108f, 34f))
        oval(body, 35f, 22f, 130f, 156f)
        oval(face, 62f, 112f, 76f, 62f)
        oval(face, 46f, 46f, 60f, 62f)
        oval(face, 94f, 46f, 60f, 62f)
        for (cx in listOf(76f, 124f)) {
            val eye = p(cx + look * 7f, 77f + down * 6f)
            drawCircle(ink, 13f * u, eye)
            drawCircle(Color.White, 4f * u, eye + p(4f, -4f))
            if (sad) {
                val inner = if (cx < 100f) 1f else -1f
                drawLine(ink, p(cx - 14f * inner, 58f), p(cx + 12f * inner, 48f), 5f * u, StrokeCap.Round)
            }
        }
        tri(beak, p(90f, 98f), p(110f, 98f), p(100f, 114f))
        if (sad) {
            drawArc(ink, 200f, 140f, false, p(88f, 119f), Size(24f * u, 16f * u),
                style = Stroke(4f * u, cap = StrokeCap.Round))
        }
        // Sayap: di samping badan, naik menutupi mata
        for (side in listOf(-1f, 1f)) {
            val x = 100f + side * (68f - 44f * cover)
            val y = 130f - 53f * cover
            rotate(side * (-18f + 48f * cover), p(x, y)) {
                oval(wing, x - 23f, y - 38f, 46f, 80f)
            }
        }
    }
}
