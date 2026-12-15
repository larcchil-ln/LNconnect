package com.lnconnect.app.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PeerUserDto(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
    @SerialName("avatar_key") val avatarKey: String? = null,
    @SerialName("last_seen") val lastSeen: Long = 0L,
    val online: Boolean = false
)

@Serializable
data class UserSearchResponse(
    val users: List<PeerUserDto> = emptyList()
)

@Serializable
data class ChatDto(
    val id: String,
    val type: String = "dm",
    val title: String = "Chat",
    @SerialName("peer_user_id") val peerUserId: String? = null,
    @SerialName("peer_username") val peerUsername: String? = null,
    @SerialName("peer_display_name") val peerDisplayName: String? = null,
    @SerialName("peer_avatar_key") val peerAvatarKey: String? = null,
    @SerialName("peer_online") val peerOnline: Boolean = false,
    @SerialName("peer_last_seen") val peerLastSeen: Long = 0L,
    @SerialName("last_message_id") val lastMessageId: String? = null,
    @SerialName("last_message_text") val lastMessageText: String? = null,
    @SerialName("last_message_time") val lastMessageTime: Long = 0L,
    @SerialName("last_message_sender_id") val lastMessageSenderId: String? = null,
    @SerialName("last_message_status") val lastMessageStatus: String? = null,
    @SerialName("unread_count") val unreadCount: Int = 0,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val muted: Boolean = false
)

@Serializable
data class ChatsResponse(
    val chats: List<ChatDto> = emptyList()
)

@Serializable
data class StartChatRequest(
    @SerialName("peer_user_id") val peerUserId: String
)

@Serializable
data class StartChatResponse(
    val chat: ChatDto
)

@Serializable
data class ChatPrefsRequest(
    val pinned: Boolean? = null,
    val archived: Boolean? = null,
    val muted: Boolean? = null
)

@Serializable
data class MessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_name") val senderName: String = "Pengguna",
    val type: String = "text",
    val body: String,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("edited_at") val editedAt: Long? = null,
    @SerialName("deleted_at") val deletedAt: Long? = null,
    @SerialName("created_at") val createdAt: Long,
    val status: String = "sent"
)

@Serializable
data class MessagesResponse(
    val messages: List<MessageDto> = emptyList(),
    @SerialName("next_cursor") val nextCursor: Long? = null
)

@Serializable
data class SendMessageRequest(
    @SerialName("chat_id") val chatId: String,
    @SerialName("client_id") val clientId: String,
    val type: String = "text",
    val body: String,
    @SerialName("reply_to") val replyTo: String? = null
)

@Serializable
data class SendMessageResponse(
    val message: MessageDto
)

@Serializable
data class DeliveredRequest(
    @SerialName("message_ids") val messageIds: List<String>
)

@Serializable
data class ReadRequest(
    @SerialName("chat_id") val chatId: String,
    @SerialName("last_message_id") val lastMessageId: String? = null
)

@Serializable
data class SearchMessageHitDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_name") val senderName: String,
    val body: String,
    @SerialName("created_at") val createdAt: Long
)

@Serializable
data class GlobalSearchResponse(
    val results: List<SearchMessageHitDto> = emptyList()
)
