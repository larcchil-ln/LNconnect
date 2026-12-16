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
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.lnconnect.app.MainActivity
import com.lnconnect.app.R
import com.lnconnect.app.data.local.ChatLockStore
import java.util.concurrent.ConcurrentHashMap

object PushNotificationHelper {
    const val CHANNEL_MESSAGES = "lnconnect_messages"
    const val ACTION_DIRECT_REPLY = "com.lnconnect.app.action.DIRECT_REPLY"
    const val ACTION_MARK_READ = "com.lnconnect.app.action.MARK_READ"
    const val KEY_TEXT_REPLY = "key_text_reply"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"

    private data class MessageLine(
        val senderId: String,
        val senderName: String,
        val text: String,
        val timestampMs: Long
    )

    private val chatHistory = ConcurrentHashMap<String, MutableList<MessageLine>>()

    fun ensureMessageChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_MESSAGES) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_MESSAGES,
                    "Pesan Masuk",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi pesan chat masuk dengan balas cepat"
                    enableVibration(true)
                    setShowBadge(true)
                }
            )
        }
    }

    fun showChatMessageNotification(
        context: Context,
        chatId: String,
        senderId: String,
        senderName: String,
        bodyPreview: String,
        timestampMs: Long,
        showPreview: Boolean
    ) {
        ensureMessageChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val isLockedChat = ChatLockStore.isLocked(chatId)
        val displayBody = if (showPreview && !isLockedChat) {
            bodyPreview.ifBlank { "Pesan baru" }
        } else {
            "Pesan baru masuk"
        }

        val lines = chatHistory.getOrPut(chatId) { mutableListOf() }
        synchronized(lines) {
            lines.add(
                MessageLine(
                    senderId = senderId,
                    senderName = if (isLockedChat) "Obrolan terkunci" else senderName,
                    text = displayBody,
                    timestampMs = timestampMs
                )
            )
            while (lines.size > 6) {
                lines.removeAt(0)
            }
        }

        val mePerson = Person.Builder()
            .setName("Saya")
            .setKey("me")
            .build()
        val style = NotificationCompat.MessagingStyle(mePerson)
        synchronized(lines) {
            for (line in lines) {
                val sender = Person.Builder()
                    .setName(line.senderName)
                    .setKey(line.senderId)
                    .build()
                style.addMessage(line.text, line.timestampMs, sender)
            }
        }

        val notifId = notifIdForChat(chatId)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Balas cepat...")
            .build()

        val replyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_DIRECT_REPLY
            putExtra(EXTRA_CHAT_ID, chatId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPending = PendingIntent.getBroadcast(
            context,
            notifId + 10_000,
            replyIntent,
            replyFlags
        )

        val replyAction = NotificationCompat.Action.Builder(
            0,
            "Balas",
            replyPending
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CHAT_ID, chatId)
        }
        val markReadPending = PendingIntent.getBroadcast(
            context,
            notifId + 20_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            0,
            "Tandai Dibaca",
            markReadPending
        ).build()

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .apply {
                if (!isLockedChat) {
                    addAction(replyAction)
                    addAction(markReadAction)
                }
            }
            .build()

        runCatching {
            nm.notify(notifId, notification)
        }
    }

    fun clearChatNotifications(context: Context, chatId: String) {
        chatHistory.remove(chatId)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(notifIdForChat(chatId))
    }

    fun clearAllChatNotifications(context: Context) {
        chatHistory.keys.toList().forEach { chatId ->
            clearChatNotifications(context, chatId)
        }
    }

    private fun notifIdForChat(chatId: String): Int = 6000 + (chatId.hashCode() and 0x0FFF)
}
