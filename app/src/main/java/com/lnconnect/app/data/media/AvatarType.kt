package com.lnconnect.app.data.media

import android.content.Context
import android.net.Uri

/** "gif"/"webp"/"png" bila file harus diunggah asli (beranimasi, atau stiker lokal); null = boleh dikompres. */
fun rawAvatarType(context: Context, uri: Uri): String? {
    val head = ByteArray(21)
    val read = context.contentResolver.openInputStream(uri)?.use { java.io.DataInputStream(it).read(head) } ?: return null
    fun tag(at: Int, t: String) = read >= at + t.length && t.indices.all { head[at + it] == t[it].code.toByte() }
    val sticker = uri.scheme == "file" && uri.path.orEmpty().contains("/stickers/")
    return when {
        tag(0, "GIF8") -> "gif"
        tag(0, "RIFF") && tag(8, "WEBPVP8X") && read > 20 && (head[20].toInt() and 0x02) != 0 -> "webp"
        sticker && tag(0, "RIFF") -> "webp"
        sticker && tag(1, "PNG") -> "png"
        else -> null
    }
}
