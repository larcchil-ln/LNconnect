package com.lnconnect.app.ui.screens.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Ikon navbar buatan sendiri: garis membulat, versi aktif diberi isian lembut (duotone). */
internal object LnNavIcons {
    private const val CHAT = "M12,3.5C6.8,3.5 3,7 3,11.6C3,13.7 3.8,15.5 5.2,16.9L4.2,20.5L8.3,19C9.4,19.5 10.7,19.7 12,19.7C17.2,19.7 21,16.2 21,11.6C21,7 17.2,3.5 12,3.5Z"
    private const val CHAT_LINES = "M8,10H16M8,13.5H13"
    private const val STATUS_RING = "M14.5,3.4C18.3,4.5 21,7.9 21,12C21,13.3 20.7,14.5 20.2,15.6M17.5,19C16,20.3 14.1,21 12,21C9.9,21 8,20.3 6.5,19M3.8,15.6C3.3,14.5 3,13.3 3,12C3,7.9 5.7,4.5 9.5,3.4"
    private const val STATUS_CORE = "M12,7.5C14.5,7.5 16.5,9.5 16.5,12C16.5,14.5 14.5,16.5 12,16.5C9.5,16.5 7.5,14.5 7.5,12C7.5,9.5 9.5,7.5 12,7.5Z"
    private const val PHONE = "M7,3.5L9.5,3.8L11,8L8.8,9.8C10,12.4 11.6,14 14.2,15.2L16,13L20.2,14.5L20.5,17C20.5,19 19,20.5 17,20.5C9.8,20.1 3.9,14.2 3.5,7C3.5,5 5,3.5 7,3.5Z"

    val Chat = icon("chat", CHAT, CHAT_LINES, false)
    val ChatActive = icon("chat_on", CHAT, CHAT_LINES, true)
    val Status = icon("status", STATUS_CORE, STATUS_RING, false)
    val StatusActive = icon("status_on", STATUS_CORE, STATUS_RING, true)
    val Calls = icon("calls", PHONE, null, false)
    val CallsActive = icon("calls_on", PHONE, null, true)

    private fun icon(name: String, body: String, detail: String?, active: Boolean): ImageVector {
        val builder = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        fun add(data: String, fill: Boolean) {
            builder.addPath(
                pathData = PathParser().parsePathString(data).toNodes(),
                fill = if (fill) SolidColor(Color.Black) else null,
                fillAlpha = 0.32f,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        add(body, active)
        detail?.let { add(it, false) }
        return builder.build()
    }
}
