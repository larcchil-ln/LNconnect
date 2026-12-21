package com.lnconnect.app.push

import android.app.ActivityManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.lnconnect.app.call.CallManager
import com.lnconnect.app.data.api.CallRecordDto
import com.lnconnect.app.data.local.PreferencesStore
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import javax.inject.Inject

@AndroidEntryPoint
class LNConnectFirebaseMessagingService : FirebaseMessagingService() {

    @Inject
    lateinit var pushTokenManager: PushTokenManager

    @Inject
    lateinit var chatRepository: ChatRepository

    @Inject
    lateinit var preferencesStore: PreferencesStore

    @Inject
    lateinit var callManager: CallManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        pushTokenManager.uploadToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        when (data["type"]) {
            "chat_message" -> {
                val chatId = data["chat_id"] ?: return
                val process = ActivityManager.RunningAppProcessInfo()
                ActivityManager.getMyMemoryState(process)
                val inForeground = process.importance ==
                    ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                if (inForeground && chatRepository.isChatCurrentlyOpen(chatId)) return
                val senderId = data["sender_id"] ?: "user"
                data["message_id"]?.let { msgId ->
                    serviceScope.launch { chatRepository.markDeliveredFromPush(msgId) }
                }
                val senderName = data["sender_name"] ?: "LNConnect"
                var preview = data["body_preview"] ?: "Pesan baru"
                val createdAt = data["created_at"]?.toLongOrNull() ?: System.currentTimeMillis()

                serviceScope.launch {
                    val m = data["message_id"]?.let { id -> kotlinx.coroutines.withTimeoutOrNull(8000L) { chatRepository.syncLatestMessages(chatId); chatRepository.observeMessages(chatId).first().firstOrNull { it.id == id } } }; val plain = m?.takeIf { it.deletedAt == null && !it.viewOnce && it.body.isNotBlank() && !it.body.startsWith("🔒") && !it.body.startsWith("⚠️") }?.body; if (plain != null) preview = plain.take(140)
                    val showPreview = preferencesStore.isNotificationPreviewEnabled()
                    PushNotificationHelper.showChatMessageNotification(
                        context = applicationContext,
                        chatId = chatId,
                        senderId = senderId,
                        senderName = senderName,
                        bodyPreview = preview,
                        timestampMs = createdAt,
                        showPreview = showPreview
                    )
                    chatRepository.refreshChats()
                }
            }
            "call_incoming" -> {
                val callId = data["call_id"] ?: return
                val callerId = data["caller_id"] ?: return
                val callerName = data["caller_name"] ?: "Panggilan LNConnect"
                val callerUsername = data["caller_username"] ?: ""
                val callerAvatar = data["caller_avatar_key"]?.takeIf { it.isNotBlank() }
                val chatId = data["chat_id"]?.takeIf { it.isNotBlank() }
                val kind = data["kind"] ?: "voice"
                val startedAt = data["started_at"]?.toLongOrNull() ?: System.currentTimeMillis()

                callManager.handlePushIncomingCall(
                    CallRecordDto(
                        id = callId,
                        callerId = callerId,
                        calleeId = null,
                        chatId = chatId,
                        kind = kind,
                        state = "ringing",
                        startedAt = startedAt,
                        peerId = callerId,
                        peerUsername = callerUsername,
                        peerDisplayName = callerName,
                        peerAvatarKey = callerAvatar,
                        isIncoming = true
                    )
                )
            }
            "call_cancelled" -> {
                val callId = data["call_id"] ?: return
                val reason = data["reason"] ?: "ended"
                callManager.handlePushCallCancelled(callId, reason)
            }
        }
    }
}
