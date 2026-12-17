package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.ui.theme.LNTheme
import com.lnconnect.app.ui.components.TimeFormatters
import org.json.JSONObject

@Composable
fun CallLogContent(message: MessageEntity, isOutgoing: Boolean) {
    val meta = runCatching { JSONObject(message.mediaMetaJson.orEmpty()) }.getOrDefault(JSONObject())
    val video = meta.optString("call_kind") == "video"
    val state = meta.optString("call_state")
    val seconds = meta.optLong("duration_ms") / 1000
    val failed = state == "missed" || state == "rejected"
    val status = when (state) {
        "ringing" -> "Berdering..."
        "active" -> "Sedang berlangsung"
        "rejected" -> "Ditolak"
        "missed" -> if (isOutgoing) "Tidak dijawab" else "Tak terjawab"
        else -> if (seconds < 60) "$seconds dtk" else "${seconds / 60} mnt"
    }
    val main = if (isOutgoing) Color.White else LNTheme.colors.textPrimary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(40.dp).background(main.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (video) Icons.Rounded.Videocam else Icons.Rounded.Call,
                contentDescription = null,
                tint = if (failed && !isOutgoing) LNTheme.colors.danger else main
            )
        }
        Column {
            Text(if (video) "Telepon video" else "Telepon suara", color = main, fontWeight = FontWeight.SemiBold)
            Text(status, color = main.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            TimeFormatters.formatBubbleTime(message.createdAt),
            color = main.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.Bottom)
        )
    }
}
