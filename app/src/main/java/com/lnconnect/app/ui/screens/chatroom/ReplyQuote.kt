package com.lnconnect.app.ui.screens.chatroom

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.media.MediaHelper
import java.io.File

/** Teks ringkas untuk pesan yang dibalas; caption diutamakan. */
fun replyPreviewText(target: MessageEntity?, meta: MediaMeta?, fallback: String?): String {
    if (target == null) return fallback?.takeIf { it.isNotBlank() } ?: "Pesan"
    if (target.deletedAt != null) return "Pesan dihapus"
    if (target.viewOnce) return "Media sekali lihat"
    if (target.body.isNotBlank()) return target.body
    return when (target.type) {
        "image" -> if (meta?.isSticker == true) "Stiker" else "Foto"
        "video" -> if (meta?.isVideoNote == true) "Catatan video" else "Video"
        "audio" -> "Pesan suara"
        "file" -> meta?.fileName?.takeIf { it.isNotBlank() } ?: "Berkas"
        else -> "Pesan"
    }
}

/** Gambar kecil untuk foto/stiker/video yang dibalas. Media sekali lihat tidak ditampilkan. */
@Composable
fun ReplyThumbnail(target: MessageEntity?, meta: MediaMeta?, modifier: Modifier = Modifier) {
    if (target == null || target.viewOnce || target.deletedAt != null) return
    if (target.type != "image" && target.type != "video") return
    val local = target.localMediaPath?.let { File(it) }?.takeIf { it.exists() }
    val model: Any = local
        ?: target.mediaKey?.let { MediaHelper.buildMediaRequestUrl(it) }
        ?: return
    val isVideo = target.type == "video"
    val shape = if (meta?.isVideoNote == true) CircleShape else RoundedCornerShape(8.dp)

    Box(
        modifier = modifier
            .size(46.dp)
            .clip(shape)
            .testTag("reply_thumbnail"),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = model,
            contentDescription = if (isVideo) "Video yang dibalas" else "Gambar yang dibalas",
            contentScale = if (meta?.isSticker == true) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.size(46.dp)
        )
        if (isVideo) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(20.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape)
            )
        }
    }
}
