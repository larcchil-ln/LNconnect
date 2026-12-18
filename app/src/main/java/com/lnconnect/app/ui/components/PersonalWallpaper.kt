package com.lnconnect.app.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import java.io.File

/**
 * Wallpaper pribadi per chat: hanya tersimpan di HP ini dan tidak dikirim ke server,
 * jadi lawan bicara tidak ikut melihatnya. Kalau diisi, ini menimpa wallpaper berdua.
 */
object PersonalWallpaper {
    val paths = mutableStateMapOf<String, String>()
    private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences("personal_wallpaper", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        prefs(c).all.forEach { (k, v) ->
            if (v is String && File(v).exists()) paths[k] = v
        }
        loaded = true
    }

    fun set(c: Context, chatId: String, uri: Uri): Boolean = runCatching {
        val file = File(c.filesDir, "wallpaper_me_${chatId.take(12)}_${System.currentTimeMillis()}")
        c.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        paths[chatId]?.let { File(it).delete() }
        paths[chatId] = file.absolutePath
        prefs(c).edit().putString(chatId, file.absolutePath).apply()
    }.isSuccess

    fun remove(c: Context, chatId: String) {
        paths.remove(chatId)?.let { File(it).delete() }
        prefs(c).edit().remove(chatId).apply()
    }
}
