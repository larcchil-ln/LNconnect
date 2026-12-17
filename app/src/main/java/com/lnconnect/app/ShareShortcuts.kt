package com.lnconnect.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.lnconnect.app.data.db.ChatEntity

/** Menampilkan chat teratas sebagai kontak langsung di menu Bagikan. */
object ShareShortcuts {
    private const val CATEGORY = "com.lnconnect.app.SHARE_CHAT"

    fun publish(context: Context, chats: List<ChatEntity>) {
        runCatching {
            // Hapus yang lama dulu (termasuk cache), agar chat terkunci/logout tidak tertinggal
            val old = ShortcutManagerCompat.getShortcuts(
                context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED
            ).map { it.id }
            val keep = chats.take(4)
            val gone = old - keep.map { it.id }.toSet()
            if (gone.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, gone)

            val shortcuts = keep.mapIndexed { rank, chat ->
                val name = chat.title.ifBlank { "Chat" }
                val icon = IconCompat.createWithAdaptiveBitmap(initialIcon(name))
                ShortcutInfoCompat.Builder(context, chat.id)
                    .setShortLabel(name)
                    .setLongLived(true)
                    .setRank(rank)
                    .setIcon(icon)
                    .setPerson(Person.Builder().setName(name).setIcon(icon).build())
                    .setCategories(setOf(CATEGORY))
                    // Dipakai saat ikon aplikasi ditekan lama
                    .setIntent(
                        Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW)
                    )
                    .build()
            }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        }
    }

    private fun initialIcon(name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(47, 127, 143))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 84f
            textAlign = Paint.Align.CENTER
        }
        val initial = name.substring(0, name.offsetByCodePoints(0, 1)).uppercase()
        canvas.drawText(initial, 108f, 108f - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }
}
