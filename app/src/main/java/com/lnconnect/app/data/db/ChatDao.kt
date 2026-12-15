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

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun deleteChat(chatId: String)

    @Query(
        """
        SELECT * FROM messages
        WHERE chatId = :chatId AND deletedAt IS NULL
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

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun clearChatMessages(chatId: String)

    // Outbox operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOutbox(item: OutboxEntity)

    @Query("SELECT * FROM outbox ORDER BY createdAt ASC")
    suspend fun getPendingOutbox(): List<OutboxEntity>

    @Query("SELECT COUNT(*) FROM outbox")
    fun observeOutboxCount(): Flow<Int>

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
        val chat = getChatById(message.chatId)
        if (chat != null) {
            upsertChat(
                chat.copy(
                    lastMessageId = message.id,
                    lastMessageText = message.body,
                    lastMessageTime = message.createdAt,
                    lastMessageSenderId = message.senderId,
                    lastMessageStatus = message.status,
                    draftText = ""
                )
            )
        }
    }

    @Transaction
    suspend fun clearAllChatData() {
        // Used on logout
    }

    @Query("DELETE FROM chats")
    suspend fun deleteAllChats()

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM outbox")
    suspend fun deleteAllOutbox()
}
