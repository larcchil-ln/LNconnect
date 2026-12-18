package com.lnconnect.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class LocalSearchHit(
    val id: String,
    val chatId: String,
    val chatTitle: String,
    val senderName: String,
    val body: String,
    val createdAt: Long
)

@Dao
interface ChatDao {
    @Query(
        """
        SELECT * FROM chats
        WHERE archived = 0
        ORDER BY pinned DESC, lastMessageTime DESC
        """
    )
    fun observeActiveChats(): Flow<List<ChatEntity>>

    @Query(
        """
        SELECT * FROM chats
        WHERE archived = 1
        ORDER BY lastMessageTime DESC
        """
    )
    fun observeArchivedChats(): Flow<List<ChatEntity>>

    @Query("SELECT COUNT(*) FROM chats WHERE archived = 1")
    fun observeArchivedCount(): Flow<Int>

    @Query("SELECT SUM(unreadCount) FROM chats WHERE archived = 0")
    fun observeTotalUnreadCount(): Flow<Int?>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    fun observeChat(chatId: String): Flow<ChatEntity?>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    suspend fun getChatById(chatId: String): ChatEntity?

    @Query("SELECT COUNT(*) FROM chats WHERE pinned = 1")
    suspend fun getPinnedCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChats(chats: List<ChatEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChat(chat: ChatEntity)

    @Query("UPDATE chats SET draftText = :draft WHERE id = :chatId")
    suspend fun updateDraft(chatId: String, draft: String)

    @Query("UPDATE chats SET typingLabel = :typingLabel WHERE id = :chatId")
    suspend fun updateTyping(chatId: String, typingLabel: String?)

    @Query("UPDATE chats SET peerOnline = :online, peerLastSeen = :lastSeen WHERE peerUserId = :userId")
    suspend fun updatePeerPresence(userId: String, online: Boolean, lastSeen: Long)

    @Query("UPDATE chats SET pinned = :pinned WHERE id = :chatId")
    suspend fun setPinned(chatId: String, pinned: Boolean)

    @Query("UPDATE chats SET archived = :archived, pinned = CASE WHEN :archived = 1 THEN 0 ELSE pinned END WHERE id = :chatId")
    suspend fun setArchived(chatId: String, archived: Boolean)

    @Query("UPDATE chats SET muted = :muted WHERE id = :chatId")
    suspend fun setMuted(chatId: String, muted: Boolean)

    @Query("UPDATE chats SET unreadCount = 0 WHERE id = :chatId")
    suspend fun clearUnreadCount(chatId: String)

    @Query("UPDATE chats SET wallpaperKey = :wallpaperKey WHERE id = :chatId")
    suspend fun updateWallpaper(chatId: String, wallpaperKey: String?)

    @Query("UPDATE chats SET disappearingSec = :sec WHERE id = :chatId")
    suspend fun updateDisappearingSec(chatId: String, sec: Int)

    @Query("UPDATE chats SET pinnedMessageId = :messageId, pinnedMessageBody = :body WHERE id = :chatId")
    suspend fun updatePinnedBanner(chatId: String, messageId: String?, body: String?)

    @Query("UPDATE chats SET pinnedMessageId = NULL, pinnedMessageBody = NULL WHERE pinnedMessageId = :messageId")
    suspend fun clearPinnedBanner(messageId: String)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChat(chatId: String)

    @Query(
        """
        SELECT * FROM messages
        WHERE chatId = :chatId
        ORDER BY createdAt DESC
        """
    )
    fun observeMessages(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Query("SELECT id FROM messages WHERE chatId = :chatId AND senderId != :myUserId AND status != 'READ' ORDER BY createdAt DESC LIMIT 50")
    suspend fun getUnreadIncomingIds(chatId: String, myUserId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<MessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("UPDATE messages SET status = :status, isOutbox = 0 WHERE id = :messageId")
    suspend fun updateMessageStatus(messageId: String, status: String)

    @Query("UPDATE messages SET status = :status WHERE id IN (:messageIds)")
    suspend fun updateMessagesStatus(messageIds: List<String>, status: String)

    @Query("UPDATE chats SET lastMessageStatus = :status WHERE lastMessageId IN (:messageIds)")
    suspend fun updateChatLastMessageStatus(messageIds: List<String>, status: String)

    /** Naikkan centang di daftar chat hanya jika status baru lebih tinggi (tidak pernah turun). */
    @Query(
        """
        UPDATE chats SET lastMessageStatus = :status
        WHERE lastMessageId IN (:messageIds)
          AND (CASE lastMessageStatus WHEN 'READ' THEN 3 WHEN 'DELIVERED' THEN 2 WHEN 'SENT' THEN 1 ELSE 0 END) < :rank
        """
    )
    suspend fun raiseChatLastMessageStatus(messageIds: List<String>, status: String, rank: Int)

    /** Samakan centang pesan terakhir di daftar chat dengan status pesan sebenarnya di chat room. */
    @Query(
        """
        UPDATE chats SET lastMessageStatus = (SELECT m.status FROM messages m WHERE m.id = chats.lastMessageId)
        WHERE id = :chatId
          AND lastMessageId IS NOT NULL
          AND EXISTS (SELECT 1 FROM messages m WHERE m.id = chats.lastMessageId)
        """
    )
    suspend fun syncChatLastMessageStatus(chatId: String)

    @Query("UPDATE messages SET mediaKey = NULL, localMediaPath = NULL, body = '' WHERE id = :messageId")
    suspend fun markViewOnceOpened(messageId: String)

    @Query("UPDATE messages SET body = :body, editedAt = :editedAt WHERE id = :messageId")
    suspend fun markMessageEdited(messageId: String, body: String, editedAt: Long)

    @Query("UPDATE messages SET deletedAt = :deletedAt, body = '', mediaKey = NULL, localMediaPath = NULL, reactionsJson = NULL, isPinned = 0 WHERE id = :messageId")
    suspend fun markMessageDeleted(messageId: String, deletedAt: Long)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageLocal(messageId: String)

    @Query("UPDATE messages SET reactionsJson = :reactionsJson WHERE id = :messageId")
    suspend fun updateMessageReactions(messageId: String, reactionsJson: String?)

    @Query("UPDATE messages SET isStarred = :starred WHERE id = :messageId")
    suspend fun updateMessageStarred(messageId: String, starred: Boolean)

    @Query("UPDATE messages SET isPinned = CASE WHEN id = :pinnedMessageId THEN 1 ELSE 0 END WHERE chatId = :chatId")
    suspend fun syncChatMessagePinFlag(chatId: String, pinnedMessageId: String?)

    @Query("DELETE FROM messages WHERE expiresAt IS NOT NULL AND expiresAt <= :nowMs")
    suspend fun deleteExpiredMessages(nowMs: Long)

    @Query("SELECT * FROM messages WHERE chatId = :chatId")
    suspend fun getAllMessages(chatId: String): List<MessageEntity>

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun clearChatMessages(chatId: String)

    // Outbox operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOutbox(item: OutboxEntity)

    @Query("SELECT * FROM outbox ORDER BY createdAt ASC")
    suspend fun getPendingOutbox(): List<OutboxEntity>

    @Query("SELECT COUNT(*) FROM outbox")
    fun observeOutboxCount(): Flow<Int>

    @Query("UPDATE outbox SET mediaKey = :mediaKey WHERE clientId = :clientId")
    suspend fun updateOutboxMediaKey(clientId: String, mediaKey: String)

    @Query("DELETE FROM outbox WHERE clientId = :clientId")
    suspend fun removeOutbox(clientId: String)

    @Query("UPDATE outbox SET retryCount = retryCount + 1, lastError = :error WHERE clientId = :clientId")
    suspend fun recordOutboxFailure(clientId: String, error: String?)

    // FTS4 local search
    @Query(
        """
        SELECT m.id, m.chatId, c.title AS chatTitle, m.senderName, m.body, m.createdAt
        FROM messages m
        JOIN messages_fts fts ON m.rowid = fts.rowid
        JOIN chats c ON c.id = m.chatId
        WHERE messages_fts MATCH :ftsQuery AND m.deletedAt IS NULL
        ORDER BY m.createdAt DESC
        LIMIT 40
        """
    )
    suspend fun searchMessagesFts(ftsQuery: String): List<LocalSearchHit>

    @Transaction
    suspend fun insertOutgoingOptimistic(message: MessageEntity, outbox: OutboxEntity) {
        upsertMessage(message)
        enqueueOutbox(outbox)
        val previewText = message.body.ifBlank {
            when (message.type) {
                "image" -> if (message.mediaMetaJson?.contains(Regex("\"is_?sticker\"\\s*:\\s*true", RegexOption.IGNORE_CASE)) == true) "😊 Stiker" else "📷 Foto"
                "video" -> "🎥 Video"
                "audio" -> if (message.mediaMetaJson?.contains("\"waveform\":[") == true) "🎤 Pesan suara" else "🎵 Audio"
                "file" -> "📎 Dokumen"
                else -> ""
            }
        }
        val chat = getChatById(message.chatId)
        if (chat != null) {
            upsertChat(
                chat.copy(
                    lastMessageId = message.id,
                    lastMessageText = previewText,
                    lastMessageTime = message.createdAt,
                    lastMessageSenderId = message.senderId,
                    lastMessageStatus = message.status,
                    draftText = ""
                )
            )
        }
    }

    @Query("DELETE FROM chats")
    suspend fun deleteAllChats()

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM outbox")
    suspend fun deleteAllOutbox()

    // Call history operations
    @Query("SELECT * FROM calls ORDER BY startedAt DESC")
    fun observeCalls(): Flow<List<CallEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalls(calls: List<CallEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCall(call: CallEntity)

    @Query("DELETE FROM calls")
    suspend fun deleteAllCalls()
}
