package com.lnconnect.app.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lnconnect.app.MainActivity
import com.lnconnect.app.R

/** Notifikasi "LN AI sudah menjawab" saat pengguna sedang di app lain / layar utama. */
object LnAiNotifier {
    const val CHANNEL_DONE = "lnconnect_ln_ai_done"
    const val EXTRA_OPEN_LN_AI = "extra_open_ln_ai"
    const val NOTIF_DONE_ID = 7101

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_DONE) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Jawaban LN AI", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Pemberitahuan saat LN AI selesai menjawab"
                    setShowBadge(true)
                }
            )
        }
    }

    fun showDone(context: Context, preview: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_LN_AI, true)
        }
        val pending = PendingIntent.getActivity(
            context, NOTIF_DONE_ID, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = preview.replace(Regex("\\s+"), " ").trim().ifBlank { "Jawabanmu sudah siap." }
            .let { if (it.length > 300) it.take(300).trimEnd() + "…" else it }

        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LN AI sudah menjawab")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(NOTIF_DONE_ID, notification) }
    }

    fun cancelDone(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(NOTIF_DONE_ID)
    }
}
