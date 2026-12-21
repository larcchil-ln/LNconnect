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
data class ReactionSummaryDto(
    val emoji: String,
    val count: Int,
    @SerialName("by_me") val byMe: Boolean = false,
    @SerialName("user_ids") val userIds: List<String> = emptyList()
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
    @SerialName("wallpaper_key") val wallpaperKey: String? = null,
    @SerialName("disappearing_sec") val disappearingSec: Int = 0,
    @SerialName("member_count") val memberCount: Int = 2,
    @SerialName("my_role") val myRole: String = "member",
    @SerialName("pinned_message_id") val pinnedMessageId: String? = null,
    @SerialName("pinned_message_body") val pinnedMessageBody: String? = null,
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
data class WallpaperRequest(
    @SerialName("wallpaper_key") val wallpaperKey: String?
)

@Serializable
data class DisappearingRequest(
    @SerialName("disappearing_sec") val disappearingSec: Int
)

@Serializable
data class MediaMeta(
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("duration_ms") val durationMs: Long = 0L,
    val size: Long = 0L,
    val mime: String = "",
    @SerialName("file_name") val fileName: String = "",
    val waveform: List<Int> = emptyList(),
    @SerialName("is_sticker") val isSticker: Boolean = false,
    @SerialName("is_video_note") val isVideoNote: Boolean = false,
    @SerialName("sticker_pack") val stickerPack: String? = null
)

@Serializable
data class MediaUploadResponse(
    val key: String,
    val mime: String,
    val size: Long
)

@Serializable
data class MessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_name") val senderName: String = "Pengguna",
    val type: String = "text",
    val body: String = "",
    @SerialName("media_key") val mediaKey: String? = null,
    @SerialName("media_meta_json") val mediaMetaJson: String? = null,
    @SerialName("view_once") val viewOnce: Boolean = false,
    val forwarded: Boolean = false,
    @SerialName("reply_to") val replyTo: String? = null,
    @SerialName("edited_at") val editedAt: Long? = null,
    @SerialName("deleted_at") val deletedAt: Long? = null,
    @SerialName("expires_at") val expiresAt: Long? = null,
    @SerialName("created_at") val createdAt: Long,
    val status: String = "sent",
    val reactions: List<ReactionSummaryDto> = emptyList(),
    @SerialName("is_starred") val isStarred: Boolean = false,
    @SerialName("is_pinned") val isPinned: Boolean = false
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
    val body: String = "",
    @SerialName("media_key") val mediaKey: String? = null,
    @SerialName("media_meta_json") val mediaMetaJson: String? = null,
    @SerialName("view_once") val viewOnce: Boolean = false,
    @SerialName("reply_to") val replyTo: String? = null
)

@Serializable
data class SendMessageResponse(
    val message: MessageDto
)

@Serializable
data class EditMessageRequest(
    val body: String
)

@Serializable
data class ReactMessageRequest(
    val emoji: String
)

@Serializable
data class ReactMessageResponse(
    val ok: Boolean = true,
    val reactions: List<ReactionSummaryDto> = emptyList()
)

@Serializable
data class ForwardMessageRequest(
    @SerialName("message_id") val messageId: String,
    @SerialName("target_chat_ids") val targetChatIds: List<String>
)

@Serializable
data class StarredMessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    @SerialName("sender_name") val senderName: String,
    @SerialName("chat_title") val chatTitle: String,
    val type: String = "text",
    val body: String = "",
    @SerialName("created_at") val createdAt: Long
)

@Serializable
data class StarredMessagesResponse(
    val stars: List<StarredMessageDto> = emptyList()
)

@Serializable
data class CreateScheduledRequest(
    /** ID dibuat klien; ikut terikat ke ciphertext (AAD) dan dipakai sebagai ID pesan saat terkirim. */
    val id: String? = null,
    @SerialName("chat_id") val chatId: String,
    val body: String,
    @SerialName("send_at") val sendAt: Long
)

@Serializable
data class ScheduledMessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    val body: String,
    @SerialName("send_at") val sendAt: Long
)

@Serializable
data class CreateScheduledResponse(
    val scheduled: ScheduledMessageDto
)

@Serializable
data class ScheduledListResponse(
    val scheduled: List<ScheduledMessageDto> = emptyList()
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
