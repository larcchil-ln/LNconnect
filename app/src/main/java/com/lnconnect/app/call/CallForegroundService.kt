package com.lnconnect.app.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lnconnect.app.MainActivity
import com.lnconnect.app.R
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CallServiceEntryPoint {
    fun callManager(): CallManager
}

class CallForegroundService : Service() {

    private var inForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val entryPoint = EntryPointAccessors.fromApplication(applicationContext, CallServiceEntryPoint::class.java)
        val callManager = entryPoint.callManager()

        when (intent?.action) {
            ACTION_START_ONGOING -> {
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Panggilan LNConnect"
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val connectedAt = intent.getLongExtra(EXTRA_CONNECTED_AT, 0L)
                val notification = buildOngoingNotification(
                    peerName, isVideo, connectedAt,
                    intent.getStringExtra(EXTRA_STATUS) ?: "Menghubungkan…"
                )

                val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED

                @Suppress("DEPRECATION")
                val screenPermission = intent.getParcelableExtra<Intent>(EXTRA_SCREEN_PERMISSION)
                val sharing = screenPermission != null || intent.getBooleanExtra(EXTRA_SHARING, false)

                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    var type = 0
                    if (hasMic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    if (isVideo && hasCam) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    if (sharing) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    type
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sharing) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    0
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && fgsType == 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                runCatching {
                    ServiceCompat.startForeground(this, NOTIF_ONGOING_ID, notification, fgsType)
                }.onSuccess {
                    inForeground = true
                    screenPermission?.let { callManager.beginScreenShare(it) }
                }.onFailure {
                    // Gagal menambah berbagi layar tidak boleh mematikan service panggilan.
                    if (screenPermission != null) callManager.screenShareFailed()
                    if (!inForeground) stopSelf()
                }
            }
            ACTION_DECLINE -> {
                cancelIncomingNotification(this)
                callManager.rejectIncomingCall()
                stopSelf()
            }
            ACTION_HANGUP -> {
                callManager.endActiveCall()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildOngoingNotification(peerName: String, isVideo: Boolean, connectedAt: Long, status: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ACTION, "open")
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hangupIntent = Intent(this, CallForegroundService::class.java).apply {
            action = ACTION_HANGUP
        }
        val hangupPending = PendingIntent.getService(
            this,
            102,
            hangupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val connected = connectedAt > 0L
        val subtitle = when {
            !connected -> status
            isVideo -> "Panggilan video berlangsung"
            else -> "Panggilan suara berlangsung"
        }
        // CallStyle = Android 12+ menampilkan pil panggilan (ikon telepon + waktu) di status bar.
        val person = androidx.core.app.Person.Builder().setName(peerName).setImportant(true).build()
        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(person, hangupPending)
                    .setIsVideo(isVideo)
            )
            // Hijau kebiruan; warna pil akhirnya tetap ditentukan sistem HP.
            .setColor(0xFF00BFA5.toInt())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // Android 16+: minta dipromosikan jadi Live Update (chip status bar).
            .addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
            .setContentTitle(peerName)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // Stopwatch notifikasi berjalan dari waktu tersambung yang sama dengan timer di app.
            .apply {
                if (connected) {
                    setShowWhen(true)
                    setWhen(connectedAt)
                    setUsesChronometer(true)
                } else {
                    setShowWhen(false)
                    setUsesChronometer(false)
                }
            }
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openPending)
            .build()
    }

    companion object {
        const val CHANNEL_ONGOING = "lnconnect_calls_ongoing_v2"
        const val CHANNEL_INCOMING = "lnconnect_calls_incoming"
        const val NOTIF_ONGOING_ID = 4101
        const val NOTIF_INCOMING_ID = 4102

        const val ACTION_START_ONGOING = "com.lnconnect.app.action.CALL_ONGOING"
        const val ACTION_DECLINE = "com.lnconnect.app.action.CALL_DECLINE"
        const val ACTION_HANGUP = "com.lnconnect.app.action.CALL_HANGUP"
        const val ACTION_STOP = "com.lnconnect.app.action.CALL_STOP"

        const val EXTRA_SCREEN_PERMISSION = "extra_screen_permission"
        const val EXTRA_SHARING = "extra_sharing"
        const val EXTRA_STATUS = "extra_status"
        const val EXTRA_PEER_NAME = "extra_peer_name"
        const val EXTRA_IS_VIDEO = "extra_is_video"
        const val EXTRA_CONNECTED_AT = "extra_connected_at"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALL_ACTION = "extra_call_action"

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ONGOING) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ONGOING,
                        "Panggilan Berlangsung",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifikasi saat panggilan suara atau video aktif"
                        setSound(null, null)
                        enableVibration(false)
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_INCOMING) == null) {
                val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_INCOMING,
                        "Panggilan Masuk",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Notifikasi layar penuh untuk panggilan masuk"
                        enableVibration(true)
                        setSound(ringUri, audioAttrs)
                    }
                )
            }
        }

        fun showIncomingNotification(
            context: Context,
            callId: String,
            callerName: String,
            isVideo: Boolean
        ) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val fullScreenIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_CALL_ACTION, "open")
                putExtra(EXTRA_CALL_ID, callId)
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                201,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val answerIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_CALL_ACTION, "answer")
                putExtra(EXTRA_CALL_ID, callId)
            }
            val answerPending = PendingIntent.getActivity(
                context,
                202,
                answerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val declineIntent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_DECLINE
                putExtra(EXTRA_CALL_ID, callId)
            }
            val declinePending = PendingIntent.getService(
                context,
                203,
                declineIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(callerName)
                .setContentText(if (isVideo) "Berdering… Panggilan video masuk" else "Berdering… Panggilan suara masuk")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(fullScreenPending, true)
                .setContentIntent(fullScreenPending)
                .addAction(0, "Tolak", declinePending)
                .addAction(0, "Jawab", answerPending)

            runCatching {
                nm.notify(NOTIF_INCOMING_ID, builder.build())
            }
        }

        fun cancelIncomingNotification(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(NOTIF_INCOMING_ID)
        }

        fun stop(context: Context) {
            cancelIncomingNotification(context)
            runCatching {
                context.stopService(Intent(context, CallForegroundService::class.java))
            }
        }
    }
}
