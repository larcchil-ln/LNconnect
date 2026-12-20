package com.lnconnect.app.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.lnconnect.app.R

/**
 * Menjaga proses tetap hidup selama LN AI menjawab, supaya jawaban tetap selesai
 * walau pengguna pindah ke app lain / layar utama.
 */
class LnAiForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm?.getNotificationChannel(CHANNEL_WORKING) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(CHANNEL_WORKING, "LN AI sedang bekerja", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Tampil singkat selama LN AI menyiapkan jawaban"
                        setShowBadge(false)
                    }
                )
            }
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_WORKING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("LN AI sedang menjawab…")
            .setContentText("Kamu akan diberi tahu saat jawabannya selesai.")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_WORKING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIF_WORKING_ID, notification)
            }
        }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_WORKING = "lnconnect_ln_ai_working"
        private const val NOTIF_WORKING_ID = 7102

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, LnAiForegroundService::class.java))
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, LnAiForegroundService::class.java)) }
        }
    }
}
