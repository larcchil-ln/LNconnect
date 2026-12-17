package com.lnconnect.app.ui.screens.chatlist

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Ikon garis 24x24 dari data path SVG. */
private fun svg(path: String): ImageVector = ImageVector.Builder("preview", 16.dp, 16.dp, 24f, 24f)
    .addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    .build()

private val icons by lazy {
    mapOf(
        "😊" to svg("M14 3H7a4 4 0 0 0-4 4v10a4 4 0 0 0 4 4h10a4 4 0 0 0 4-4v-7L14 3 M14 3v3a4 4 0 0 0 4 4h3 M8 14q4 3.5 8 0 M8 9.5h.01"),
        "📷" to svg("M6 4h12a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3z M9 8.5a1 1 0 1 0 .01 0 M21 15l-5-5L5 20"),
        "🎥" to svg("M5 6h8a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H5a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z M16 10l6-3v10l-6-3"),
        "🎬" to svg("M12 2a10 10 0 1 0 .01 0z M10 8l6 4-6 4z"),
        "🎤" to svg("M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3z M5 11a7 7 0 0 0 14 0 M12 18v3"),
        "📎" to svg("M14 2H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7z M14 2v5h5 M9 13h6 M9 17h6")
    )
}

@Composable
fun MessagePreviewText(raw: String, color: Color, weight: FontWeight) {
    val entry = icons.entries.firstOrNull { raw.startsWith(it.key + " ") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (entry != null) {
            Icon(entry.value, contentDescription = null, tint = color)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text = if (entry != null) raw.removePrefix(entry.key + " ") else raw,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = weight,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
