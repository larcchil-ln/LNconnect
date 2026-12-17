package com.lnconnect.app.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.io.File

/** Latar header Beranda pilihan pengguna: warna tema, gradasi, atau foto sendiri. */
object HeaderStyle {
    val presets: List<Pair<String, List<Color>>> = listOf(
        "Samudra" to listOf(Color(0xFF0B3A6E), Color(0xFF1488B8)),
        "Senja" to listOf(Color(0xFF7A2E4D), Color(0xFFC4653F)),
        "Ungu" to listOf(Color(0xFF32205F), Color(0xFF7652B8)),
        "Malam" to listOf(Color(0xFF0B1020), Color(0xFF26345C))
    )

    /** "" = ikut tema, nama preset, atau "photo:<path>". */
    var value by mutableStateOf("")
        private set
    private var loaded = false

    val effects = listOf("Sinematik", "Kilau", "Partikel", "Aurora", "Diam")
    var effect by mutableStateOf("Sinematik")
        private set

    /** Foto header per chat (chatId -> path). Hanya tersimpan di HP ini. */
    val chatPhotos = mutableStateMapOf<String, String>()

    private fun prefs(c: Context) = c.getSharedPreferences("header_style", Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return
        value = prefs(c).getString("value", "").orEmpty()
        effect = prefs(c).getString("effect", null) ?: "Sinematik"
        prefs(c).all.forEach { (k, v) ->
            if (k.startsWith("chat:") && v is String) chatPhotos[k.removePrefix("chat:")] = v
        }
        loaded = true
    }

    fun chooseEffect(c: Context, v: String) {
        effect = v
        prefs(c).edit().putString("effect", v).apply()
    }

    fun setChatPhoto(c: Context, chatId: String, uri: Uri): Boolean = runCatching {
        val file = File(c.filesDir, "chat_header_${System.currentTimeMillis()}")
        c.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        chatPhotos[chatId]?.let { File(it).delete() }
        chatPhotos[chatId] = file.absolutePath
        prefs(c).edit().putString("chat:$chatId", file.absolutePath).apply()
    }.isSuccess

    fun removeChatPhoto(c: Context, chatId: String) {
        chatPhotos.remove(chatId)?.let { File(it).delete() }
        prefs(c).edit().remove("chat:$chatId").apply()
    }

    fun set(c: Context, v: String) {
        value = v
        prefs(c).edit().putString("value", v).apply()
        // Hapus foto lama yang sudah tidak dipakai.
        c.filesDir.listFiles()
            ?.filter { it.name.startsWith("header_bg_") && "photo:${it.absolutePath}" != v }
            ?.forEach { it.delete() }
    }

    fun setPhoto(c: Context, uri: Uri): Boolean = runCatching {
        val file = File(c.filesDir, "header_bg_${System.currentTimeMillis()}")
        c.contentResolver.openInputStream(uri)!!.use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        set(c, "photo:${file.absolutePath}")
    }.isSuccess
}
