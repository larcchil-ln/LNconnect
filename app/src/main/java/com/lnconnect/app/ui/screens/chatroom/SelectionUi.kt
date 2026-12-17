package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import com.lnconnect.app.ui.components.glassStrokeBrush
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lnconnect.app.ui.theme.LNTheme

/** Aksi yang bernilai null tidak ditampilkan. */
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onForward: () -> Unit,
    onReply: (() -> Unit)?,
    onStar: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    onMore: (() -> Unit)?,
    onShare: (() -> Unit)? = null
) {
    Surface(
        color = LNTheme.colors.glassBackground,
        shape = LNTheme.shapes.card,
        border = BorderStroke(1.dp, glassStrokeBrush()),
        modifier = Modifier.statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Action(Icons.AutoMirrored.Rounded.ArrowBack, "Batal", onClose)
            Text("$count", style = MaterialTheme.typography.titleLarge, color = LNTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            onReply?.let { Action(Icons.AutoMirrored.Rounded.Reply, "Balas", it) }
            onStar?.let { Action(Icons.Rounded.Star, "Bintangi", it) }
            onCopy?.let { Action(Icons.Rounded.ContentCopy, "Salin pesan", it) }
            onShare?.let { Action(Icons.Rounded.Share, "Bagikan", it) }
            Action(Icons.Rounded.Delete, "Hapus", onDelete)
            Action(Icons.Rounded.Forward, "Teruskan", onForward)
            onMore?.let { Action(Icons.Rounded.MoreVert, "Lainnya", it) }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(44.dp)) { Icon(icon, label, tint = LNTheme.colors.textPrimary) }
}

@Composable
fun QuickReactionBar(onReact: (String) -> Unit, onMore: () -> Unit) {
    Surface(color = LNTheme.colors.elevated, shape = LNTheme.shapes.pill, shadowElevation = 6.dp) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("👍", "❤️", "😂", "😮", "😢", "🙏").forEach {
                Text(it, fontSize = 24.sp, modifier = Modifier.clickable { onReact(it) }.padding(7.dp))
            }
            IconButton(onMore) { Icon(Icons.Rounded.Add, "Reaksi lainnya", tint = LNTheme.colors.textPrimary) }
        }
    }
}
