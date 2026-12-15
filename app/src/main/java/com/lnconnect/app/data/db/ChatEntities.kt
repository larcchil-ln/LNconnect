package com.lnconnect.app.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageDeliveryStatus(val rank: Int) {
    SENDING(0),
    SENT(1),
    DELIVERED(2),
    READ(3),
    FAILED(-1);

    companion object {
        fun fromApi(raw: String?): MessageDeliveryStatus = when (raw?.lowercase()) {
            "read" -> READ
            "delivered" -> DELIVERED
            "sent" -> SENT
            "failed" -> FAILED
            else -> SENT
        }
    }
}

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val type: String = "dm",
    val title: String,
    val peerUserId: String? = null,
    val peerUsername: String? = null,
    val peerDisplayName: String? = null,
    val peerAvatarKey: String? = null,
    val peerOnline: Boolean = false,
    val peerLastSeen: Long = 0L,
    val lastMessageId: String? = null,
    val lastMessageText: String? = null,
    val lastMessageTime: Long = 0L,
    val lastMessageSenderId: String? = null,
    val lastMessageStatus: String? = null,
    val unreadCount: Int = 0,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false,
    val draftText: String = "",
    val typingLabel: String? = null
)

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["chatId", "createdAt"])
    ]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val type: String = "text",
    val body: String,
    val replyToId: String? = null,
    val replyToSender: String? = null,
    val replyToBody: String? = null,
    val status: String = MessageDeliveryStatus.SENT.name,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deletedAt: Long? = null,
    val isOutbox: Boolean = false
)

@Fts4(contentEntity = MessageEntity::class)
@Entity(tableName = "messages_fts")
data class MessageFtsEntity(
    val body: String
)

@Entity(tableName = "outbox")
data class OutboxEntity(
    @PrimaryKey val clientId: String,
    val chatId: String,
    val type: String = "text",
    val body: String,
    val replyToId: String? = null,
    val createdAt: Long,
    val retryCount: Int = 0,
    val lastError: String? = null
)
