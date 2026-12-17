package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.lnconnect.app.ui.theme.LNTheme

/** Penanda pesan yang dihapus untuk semua orang. Tahan untuk menghapusnya dari HP sendiri. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RevokedMessageBubble(text: String, isOutgoing: Boolean, onDeleteForMe: () -> Unit) {
    val colors = LNTheme.colors
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box {
            Surface(
                shape = shape,
                color = colors.elevated.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.outline),
                modifier = Modifier
                    .clip(shape)
                    .combinedClickable(onClick = {}, onLongClick = { menu = true })
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Block, null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        color = colors.textSecondary
                    )
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Hapus untuk saya") },
                    onClick = {
                        menu = false
                        onDeleteForMe()
                    }
                )
            }
        }
    }
}
