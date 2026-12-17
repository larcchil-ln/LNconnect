package com.lnconnect.app.ui.screens.chatroom

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

val MusicExtensions = setOf("MP3", "FLAC", "M4A", "WAV", "OGG", "AAC", "OPUS", "WMA", "AMR", "MID")

fun isMusicFile(name: String): Boolean = name.substringAfterLast('.', "").uppercase() in MusicExtensions

data class RecentFile(val uri: Uri, val name: String, val size: Long, val time: Long) {
    val isAudio: Boolean get() = isMusicFile(name)
}

/** Berkas yang pernah dipilih dari aplikasi ini (tanpa perlu izin membaca seluruh penyimpanan). */
object RecentFiles {
    private const val PREFS = "recent_files"
    private const val KEY = "items"
    private const val MAX = 20

    fun load(context: Context): List<RecentFile> = runCatching {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")
        val array = JSONArray(raw)
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            RecentFile(
                Uri.parse(item.getString("uri")),
                item.getString("name"),
                item.getLong("size"),
                item.getLong("time")
            )
        }
    }.getOrDefault(emptyList())

    fun remember(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            var name = "Berkas"
            var size = 0L
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0) ?: name
                    size = cursor.getLong(1)
                }
            }
            val all = listOf(RecentFile(uri, name, size, System.currentTimeMillis())) +
                load(context).filter { it.uri != uri }
            all.drop(MAX).forEach {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            val array = JSONArray()
            all.take(MAX).forEach {
                array.put(
                    JSONObject().put("uri", it.uri.toString()).put("name", it.name)
                        .put("size", it.size).put("time", it.time)
                )
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
        }
    }
}
