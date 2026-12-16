package com.lnconnect.app.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var chatRepository: ChatRepository

    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getStringExtra(PushNotificationHelper.EXTRA_CHAT_ID) ?: return
        val action = intent.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    PushNotificationHelper.ACTION_DIRECT_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(PushNotificationHelper.KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (replyText.isNotBlank()) {
                            chatRepository.sendTextMessage(chatId, replyText)
                            chatRepository.markChatRead(chatId)
                        }
                        PushNotificationHelper.clearChatNotifications(appContext, chatId)
                    }
                    PushNotificationHelper.ACTION_MARK_READ -> {
                        chatRepository.markChatRead(chatId)
                        PushNotificationHelper.clearChatNotifications(appContext, chatId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
