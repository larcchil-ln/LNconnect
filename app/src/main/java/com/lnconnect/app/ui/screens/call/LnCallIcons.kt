package com.lnconnect.app.ui.screens.call

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Ikon panggilan dari path SVG (viewBox 24x24), garis membulat. */
object LnIcons {
    private fun icon(name: String, stroke: String = "", fill: String = ""): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        if (fill.isNotEmpty()) {
            builder.addPath(PathParser().parsePathString(fill).toNodes(), fill = SolidColor(Color.Black))
        }
        if (stroke.isNotEmpty()) {
            builder.addPath(
                PathParser().parsePathString(stroke).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    private const val CAMERA_BODY =
        "M5 6h8a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3H5a3 3 0 0 1 -3 -3V9a3 3 0 0 1 3 -3z M16 10.5l4.2 -2.6c.8 -.5 1.8 .1 1.8 1v6.2c0 .9 -1 1.5 -1.8 1L16 13.5"
    private const val MIC =
        "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1 -6 0V6a3 3 0 0 1 3 -3z M5.5 11a6.5 6.5 0 0 0 13 0 M12 17.5V21 M9 21h6"
    private const val SLASH = " M4 3.5l16 17"

    val Video = icon("video", CAMERA_BODY)
    val VideoOff = icon("video_off", CAMERA_BODY + SLASH)
    val Mic = icon("mic", MIC)
    val MicOff = icon("mic_off", MIC + SLASH)
    val Phone = icon("phone", "M9 2.5h6a2.5 2.5 0 0 1 2.5 2.5v14a2.5 2.5 0 0 1 -2.5 2.5H9a2.5 2.5 0 0 1 -2.5 -2.5V5A2.5 2.5 0 0 1 9 2.5z M10.5 18.5h3")
    val Speaker = icon("speaker", "M4 9h3l5 -4v14l-5 -4H4z M15.5 9a4 4 0 0 1 0 6 M18 6.5a7.5 7.5 0 0 1 0 11")
    val Bluetooth = icon("bluetooth", "M7 7.5l10 9 -5 4.5V3l5 4.5 -10 9")
    val Call = icon("call", "M6.6 3h2.6l1.6 4.4 -2.1 1.5a12.5 12.5 0 0 0 6.4 6.4l1.5 -2.1 4.4 1.6v2.6a2.6 2.6 0 0 1 -2.8 2.6C10.3 19.4 4.6 13.7 4 5.8A2.6 2.6 0 0 1 6.6 3z")
    val HangUp = icon("hang_up", fill = "M12 9c-4 0 -7.6 1.2 -9.7 3.2 -.7 .7 -.7 1.7 0 2.4l1.5 1.5c.6 .6 1.5 .7 2.2 .2l2.2 -1.5c.5 -.3 .7 -.8 .7 -1.4v-1.9c2 -.6 4.2 -.6 6.2 0v1.9c0 .6 .2 1.1 .7 1.4l2.2 1.5c.7 .5 1.6 .4 2.2 -.2l1.5 -1.5c.7 -.7 .7 -1.7 0 -2.4C19.6 10.2 16 9 12 9z")
    val Flip = icon("flip", "M4 11a8 8 0 0 1 13.7 -5.6L20 7.7 M20 3.5v4.2h-4.2 M20 13a8 8 0 0 1 -13.7 5.6L4 16.3 M4 20.5v-4.2h4.2")
    val Minimize = icon("minimize", "M20 4l-6 6 M14 5v5h5 M4 20l6 -6 M5 14h5v5")
    val Expand = icon("expand", "M14 10l6 -6 M15 4h5v5 M10 14l-6 6 M4 15v5h5")
    val Pip = icon("pip", "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2z M12 12h6v4h-6z")
    val ScreenShare = icon("screen_share", "M5 4h14a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2z M8 21h8 M12 17v4 M12 13.5v-6 M9.5 10l2.5 -2.5l2.5 2.5")
    val Emote = icon("emote", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M8 14c1 1.8 2.4 2.6 4 2.6s3 -.8 4 -2.6 M9 9.5v.5 M15 9.5v.5")
    val Filter = icon("filter", "M10 4l1.8 5.2L17 11l-5.2 1.8L10 18l-1.8 -5.2L3 11l5.2 -1.8z M18 3v4 M16 5h4 M18 16v4 M16 18h4")
    val None = icon("none", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M5.6 5.6l12.8 12.8")
}
