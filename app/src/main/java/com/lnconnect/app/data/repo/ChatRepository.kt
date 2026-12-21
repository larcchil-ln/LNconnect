package com.lnconnect.app.data.repo

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.lnconnect.app.data.local.ChatLockStore
import com.lnconnect.app.data.api.ChatApi
import com.lnconnect.app.data.api.ChatDto
import com.lnconnect.app.data.api.ChatPrefsRequest
import com.lnconnect.app.data.api.CreateScheduledRequest
import com.lnconnect.app.data.api.DeliveredRequest
import com.lnconnect.app.data.api.DisappearingRequest
import com.lnconnect.app.data.api.EditMessageRequest
import com.lnconnect.app.data.api.ForwardMessageRequest
import com.lnconnect.app.data.api.MediaMeta
import com.lnconnect.app.data.api.MessageDto
import com.lnconnect.app.data.api.PeerUserDto
import com.lnconnect.app.data.api.ReactMessageRequest
import com.lnconnect.app.data.api.ReactionSummaryDto
import com.lnconnect.app.data.api.ReadRequest
import com.lnconnect.app.data.api.ScheduledMessageDto
import com.lnconnect.app.data.api.SearchMessageHitDto
import com.lnconnect.app.data.api.SendMessageRequest
import com.lnconnect.app.data.api.StarredMessageDto
import com.lnconnect.app.data.api.StartChatRequest
import com.lnconnect.app.data.api.WallpaperRequest
import com.lnconnect.app.data.crypto.E2eeCrypto
import com.lnconnect.app.data.crypto.E2eeException
import com.lnconnect.app.data.crypto.E2eeManager
import com.lnconnect.app.data.db.ChatDao
import com.lnconnect.app.data.db.ChatEntity
import com.lnconnect.app.data.db.LocalSearchHit
import com.lnconnect.app.data.db.MessageDeliveryStatus
import com.lnconnect.app.data.db.MessageEntity
import com.lnconnect.app.data.db.OutboxEntity
import com.lnconnect.app.data.local.CryptoTokenStore
import com.lnconnect.app.data.media.MediaHelper
import com.lnconnect.app.data.media.PreparedMedia
import com.lnconnect.app.data.upload.OutboxSyncWorker
import com.lnconnect.app.data.ws.RealtimeSocketClient
import com.lnconnect.app.data.ws.SocketState
import com.lnconnect.app.data.ws.WsEvent
import com.lnconnect.app.push.PushNotificationHelper
import com.lnconnect.app.push.PushTokenManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaCache: com.lnconnect.app.data.media.MediaCache,
    private val chatApi: ChatApi,
    private val chatDao: ChatDao,
    private val authRepository: AuthRepository,
    private val tokenStore: CryptoTokenStore,
    private val socketClient: RealtimeSocketClient,
    private val mediaHelper: MediaHelper,
    private val pushTokenManager: PushTokenManager,
    private val e2ee: E2eeManager,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outboxMutex = Mutex()
    private val typingClearJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    private var openChatId: String? = null

    val activeChatsFlow: Flow<List<ChatEntity>> = chatDao.observeActiveChats()
    val archivedChatsFlow: Flow<List<ChatEntity>> = chatDao.observeArchivedChats()
    val archivedCountFlow: Flow<Int> = chatDao.observeArchivedCount()
    val totalUnreadFlow: Flow<Int> = chatDao.observeTotalUnreadCount().map { it ?: 0 }
    val outboxCountFlow: Flow<Int> = chatDao.observeOutboxCount()
    val socketState: StateFlow<SocketState> = socketClient.socketState
    val isNetworkAvailable: StateFlow<Boolean> = socketClient.isNetworkAvailable

    init {
        observeSessionLifecycle()
        observeRealtimeEvents()
    }

    private fun observeSessionLifecycle() {
        scope.launch {
            authRepository.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        socketClient.start()
                        // Daftarkan kunci publik perangkat lebih dulu agar lawan bicara bisa mengenkripsi untuk kita.
                        runCatching { e2ee.ensureReady() }
                        pushTokenManager.syncCurrentToken()
                        purgeExpiredLocalMessages()
                        refreshChats()
                        flushOutbox()
                    }
                    SessionStatus.Unauthenticated -> {
                        socketClient.stop()
                        e2ee.wipe()
                        PushNotificationHelper.clearAllChatNotifications(context)
                        chatDao.deleteAllOutbox()
                        chatDao.deleteAllMessages()
                        chatDao.deleteAllChats()
                        chatDao.deleteAllCalls()
                    }
                    SessionStatus.Checking -> Unit
                }
            }
        }
    }

    private fun observeRealtimeEvents() {
        scope.launch {
            socketClient.events.collect { event ->
                when (event) {
                    WsEvent.Connected -> {
                        flushOutbox()
                        refreshChats()
                        openChatId?.let { activeId ->
                            syncLatestMessages(activeId)
                            markChatRead(activeId)
                        }
                    }
                    WsEvent.AuthUnauthorized -> {
                        if (authRepository.refreshAccessToken()) {
                            socketClient.reconnectNow()
                        }
                    }
                    is WsEvent.MessageNew -> handleIncomingMessage(event.message)
                    is WsEvent.ReceiptUpdate -> handleReceiptUpdate(event)
                    is WsEvent.TypingUpdate -> handleTypingUpdate(event)
                    is WsEvent.PresenceUpdate -> {
                        chatDao.updatePeerPresence(event.userId, event.online, event.lastSeen)
                    }
                    is WsEvent.ViewOnceOpened -> {
                        evictMedia(event.messageId)
                        chatDao.markViewOnceOpened(event.messageId)
                    }
                    is WsEvent.MessageEdited -> {
                        val local = chatDao.getMessageById(event.messageId)
                        val text = e2ee.decryptBodyOnly(event.chatId, event.messageId, local?.senderId, event.body)
                        chatDao.markMessageEdited(event.messageId, text, event.editedAt)
                    }
                    is WsEvent.MessageDeleted -> {
                        evictMedia(event.messageId)
                        chatDao.markMessageDeleted(event.messageId, event.deletedAt)
                        chatDao.clearPinnedBanner(event.messageId)
                        refreshChats()
                    }
                    is WsEvent.MessageReaction -> {
                        val myId = tokenStore.getTokens()?.userId
                        val normalized = event.reactions.map { r ->
                            r.copy(byMe = myId != null && r.userIds.contains(myId))
                        }
                        val encoded = if (normalized.isEmpty()) null else json.encodeToString(normalized)
                        chatDao.updateMessageReactions(event.messageId, encoded)
                    }
                    is WsEvent.ChatPinUpdated -> {
                        // Server hanya tahu ciphertext; teks banner diambil dari pesan lokal yang sudah didekripsi.
                        val localPinned = event.messageId?.let { chatDao.getMessageById(it) }
                        val bannerText = localPinned
                            ?.let { previewFor(it.type, it.body, it.mediaMetaJson).ifBlank { null } }
                            ?: event.body
                        chatDao.updatePinnedBanner(event.chatId, event.messageId, bannerText)
                        chatDao.syncChatMessagePinFlag(event.chatId, event.messageId)
                    }
                    is WsEvent.ChatDisappearingUpdated -> {
                        chatDao.updateDisappearingSec(event.chatId, event.disappearingSec)
                    }
                    is WsEvent.ChatUpdated -> {
                        refreshChats()
                    }
                    is WsEvent.CallIncoming,
                    is WsEvent.CallAccepted,
                    is WsEvent.CallEnded,
                    is WsEvent.CallSignal -> Unit
                    WsEvent.Disconnected -> Unit
                }
            }
        }
    }

    fun observeChat(chatId: String): Flow<ChatEntity?> = chatDao.observeChat(chatId)

    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = chatDao.observeMessages(chatId)

    suspend fun purgeExpiredLocalMessages() {
        chatDao.deleteExpiredMessages(System.currentTimeMillis())
    }

    fun isChatCurrentlyOpen(chatId: String): Boolean = openChatId == chatId

    suspend fun setOpenChat(chatId: String?) {
        if (chatId != null && ChatLockStore.isHidden(chatId)) return
        openChatId = chatId
        if (chatId != null) {
            PushNotificationHelper.clearChatNotifications(context, chatId)
            chatDao.clearUnreadCount(chatId)
            markChatRead(chatId)
        }
    }

    fun sendTyping(chatId: String, activity: String) {
        socketClient.sendTyping(chatId, activity)
    }

    suspend fun saveDraft(chatId: String, draft: String) {
        chatDao.updateDraft(chatId, draft)
    }

    fun closeChatRoom(chatId: String, draft: String) {
        if (openChatId == chatId) {
            openChatId = null
        }
        socketClient.sendTyping(chatId, "idle")
        scope.launch {
            chatDao.updateDraft(chatId, draft)
        }
    }

    suspend fun searchUsers(query: String): ApiResult<List<PeerUserDto>> {
        return try {
            val resp = chatApi.searchUsers(query.trim())
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(body.users)
            } else {
                ApiResult.Error("Gagal mencari pengguna (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Periksa koneksi internetmu.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal mencari pengguna.")
        }
    }

    suspend fun startDmChat(peerUserId: String): ApiResult<ChatEntity> {
        return try {
            val resp = chatApi.startChat(StartChatRequest(peerUserId))
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val existing = chatDao.getChatById(body.chat.id)
                val entity = body.chat.toEntity(existing)
                chatDao.upsertChat(entity)
                ApiResult.Success(entity)
            } else {
                ApiResult.Error("Tidak dapat membuka percakapan (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Koneksi internet terputus.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memulai chat.")
        }
    }

    suspend fun refreshChats(): ApiResult<Unit> {
        return try {
            flushPendingPrefs()
            val resp = chatApi.getChats()
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val mapped = body.chats.map { dto ->
                    val existing = chatDao.getChatById(dto.id)
                    val base = dto.toEntity(existing).withLocalPreviews(dto)
                    val pending = activePending(dto.id)
                    val entity = if (pending == null) base else base.copy(
                        pinned = pending.pinned ?: base.pinned,
                        archived = pending.archived ?: base.archived,
                        muted = pending.muted ?: base.muted
                    )
                    // Chat yang sedang dibuka sudah pasti terbaca; jangan timpa dengan hitungan server yang telat
                    if (openChatId == entity.id) entity.copy(unreadCount = 0) else entity
                }
                chatDao.upsertChats(mapped)
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal memuat daftar chat (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Sedang offline — menampilkan chat tersimpan.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal menyinkronkan chat.")
        }
    }

    suspend fun syncLatestMessages(chatId: String, cursor: Long? = null): ApiResult<Long?> {
        return try {
            purgeExpiredLocalMessages()
            val resp = chatApi.getMessages(chatId = chatId, cursor = cursor, limit = 40)
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val entities = body.messages.map { it.toEntity() }
                entities.filter { it.deletedAt != null }.forEach { chatDao.clearPinnedBanner(it.id) }
                val enriched = entities.map { msg ->
                    if (msg.replyToId != null) {
                        val ref = entities.firstOrNull { it.id == msg.replyToId }
                            ?: chatDao.getMessageById(msg.replyToId)
                        if (ref != null) {
                            msg.copy(replyToSender = ref.senderName, replyToBody = ref.body)
                        } else msg
                    } else msg
                }
                chatDao.upsertMessages(enriched)
                purgeHidden()
                chatDao.syncChatLastMessageStatus(chatId)

                val myId = tokenStore.getTokens()?.userId
                if (myId != null) {
                    val toDeliver = body.messages
                        .filter { it.senderId != myId && it.status == "sent" }
                        .map { it.id }
                    if (toDeliver.isNotEmpty()) {
                        runCatching { chatApi.markDelivered(DeliveredRequest(toDeliver)) }
                    }
                }
                ApiResult.Success(body.nextCursor)
            } else {
                ApiResult.Error("Gagal memuat pesan (${resp.code()})")
            }
        } catch (_: IOException) {
            ApiResult.Error("Offline — menampilkan riwayat tersimpan.")
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memuat pesan.")
        }
    }

    suspend fun sendTextMessage(
        chatId: String,
        text: String,
        replyTo: MessageEntity? = null,
        forwarded: Boolean = false
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val tokens = tokenStore.getTokens() ?: return
        val me = authRepository.sessionStatus.value as? SessionStatus.Authenticated
        val myName = me?.user?.displayName ?: "Saya"
        val clientId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val chat = chatDao.getChatById(chatId)
        val expiresAt = if ((chat?.disappearingSec ?: 0) > 0) {
            nowMs + (chat?.disappearingSec ?: 0) * 1000L
        } else null

        val optimistic = MessageEntity(
            id = clientId,
            chatId = chatId,
            senderId = tokens.userId,
            senderName = myName,
            type = "text",
            body = trimmed,
            forwarded = forwarded,
            replyToId = replyTo?.id,
            replyToSender = replyTo?.senderName,
            replyToBody = replyTo?.body,
            status = MessageDeliveryStatus.SENDING.name,
            createdAt = nowMs,
            expiresAt = expiresAt,
            isOutbox = true
        )
        val outboxItem = OutboxEntity(
            clientId = clientId,
            chatId = chatId,
            type = "text",
            body = trimmed,
            replyToId = replyTo?.id,
            createdAt = nowMs
        )

        if (forwarded) e2ee.markForwarded(clientId)
        chatDao.insertOutgoingOptimistic(optimistic, outboxItem)
        socketClient.sendTyping(chatId, "idle")

        scope.launch {
            val allDone = flushOutbox()
            if (!allDone) {
                scheduleOutboxWorker()
            }
        }
    }

    suspend fun sendMediaMessage(
        chatId: String,
        type: String,
        prepared: PreparedMedia,
        caption: String = "",
        viewOnce: Boolean = false,
        replyTo: MessageEntity? = null,
        forwarded: Boolean = false
    ) {
        val tokens = tokenStore.getTokens() ?: return
        val me = authRepository.sessionStatus.value as? SessionStatus.Authenticated
        val myName = me?.user?.displayName ?: "Saya"
        val clientId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val metaJson = json.encodeToString(prepared.meta)
        val chat = chatDao.getChatById(chatId)
        val expiresAt = if ((chat?.disappearingSec ?: 0) > 0) {
            nowMs + (chat?.disappearingSec ?: 0) * 1000L
        } else null

        val optimistic = MessageEntity(
            id = clientId,
            chatId = chatId,
            senderId = tokens.userId,
            senderName = myName,
            type = type,
            body = caption.trim(),
            mediaKey = null,
            mediaMetaJson = metaJson,
            localMediaPath = prepared.file.absolutePath,
            viewOnce = viewOnce,
            forwarded = forwarded,
            replyToId = replyTo?.id,
            replyToSender = replyTo?.senderName,
            replyToBody = replyTo?.body,
            status = MessageDeliveryStatus.SENDING.name,
            createdAt = nowMs,
            expiresAt = expiresAt,
            isOutbox = true
        )
        val outboxItem = OutboxEntity(
            clientId = clientId,
            chatId = chatId,
            type = type,
            body = caption.trim(),
            mediaLocalPath = prepared.file.absolutePath,
            mediaMime = prepared.mime,
            mediaMetaJson = metaJson,
            viewOnce = viewOnce,
            replyToId = replyTo?.id,
            createdAt = nowMs
        )
        if (forwarded) e2ee.markForwarded(clientId)
        chatDao.insertOutgoingOptimistic(optimistic, outboxItem)
        scope.launch {
            val allDone = flushOutbox()
            if (!allDone) {
                scheduleOutboxWorker()
            }
        }
    }

    suspend fun editMessage(messageId: String, newBody: String): ApiResult<Unit> {
        val trimmed = newBody.trim()
        if (trimmed.isEmpty()) return ApiResult.Error("Pesan tidak boleh kosong.")
        return try {
            val msg = chatDao.getMessageById(messageId) ?: return ApiResult.Error("Pesan tidak ditemukan.")
            val myId = tokenStore.getTokens()?.userId ?: return ApiResult.Error("Sesi berakhir.")
            val isGroup = chatDao.getChatById(msg.chatId)?.type == "group"
            val envelope = e2ee.encryptForChat(
                chatId = msg.chatId,
                isGroup = isGroup,
                messageId = messageId,
                senderUserId = myId,
                payload = E2eeCrypto.Payload(b = trimmed, fw = msg.forwarded)
            )
            val resp = chatApi.editMessage(messageId, EditMessageRequest(envelope))
            if (resp.isSuccessful) {
                chatDao.markMessageEdited(messageId, trimmed, System.currentTimeMillis())
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal mengedit pesan (batas 15 menit mungkin berakhir).")
            }
        } catch (e: E2eeException) {
            ApiResult.Error(e.message ?: "Pesan tidak dapat dienkripsi.")
        } catch (_: Exception) {
            ApiResult.Error("Tidak dapat terhubung ke server.")
        }
    }

    suspend fun deleteMessage(messageId: String, forEveryone: Boolean): ApiResult<Unit> {
        return try {
            val scopeStr = if (forEveryone) "everyone" else "me"
            val resp = chatApi.deleteMessage(messageId, scopeStr)
            if (resp.isSuccessful) {
                if (forEveryone) {
                    evictMedia(messageId)
                    chatDao.markMessageDeleted(messageId, System.currentTimeMillis())
                    chatDao.clearPinnedBanner(messageId)
                } else {
                    hideLocally(messageId)
                }
                refreshChats()
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal menghapus pesan (${resp.code()})")
            }
        } catch (_: Exception) {
            if (!forEveryone) {
                hideLocally(messageId)
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Koneksi dibutuhkan untuk hapus untuk semua orang.")
            }
        }
    }

    suspend fun reactToMessage(messageId: String, emoji: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.reactMessage(messageId, ReactMessageRequest(emoji))
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                val encoded = if (body.reactions.isEmpty()) null else json.encodeToString(body.reactions)
                chatDao.updateMessageReactions(messageId, encoded)
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal memberi reaksi")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun togglePinMessage(chatId: String, message: MessageEntity): ApiResult<Unit> {
        return try {
            val nextPin = !message.isPinned
            val resp = if (nextPin) chatApi.pinMessage(message.id) else chatApi.unpinMessage(message.id)
            if (resp.isSuccessful) {
                if (nextPin) {
                    val preview = message.body.ifBlank { message.type }
                    chatDao.updatePinnedBanner(chatId, message.id, preview)
                    chatDao.syncChatMessagePinFlag(chatId, message.id)
                } else {
                    chatDao.updatePinnedBanner(chatId, null, null)
                    chatDao.syncChatMessagePinFlag(chatId, null)
                }
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal menyematkan pesan")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun toggleStarMessage(message: MessageEntity): ApiResult<Boolean> {
        val next = !message.isStarred
        chatDao.updateMessageStarred(message.id, next)
        return try {
            val resp = if (next) chatApi.starMessage(message.id) else chatApi.unstarMessage(message.id)
            if (resp.isSuccessful) {
                ApiResult.Success(next)
            } else {
                chatDao.updateMessageStarred(message.id, !next)
                ApiResult.Error("Gagal memperbarui bintang")
            }
        } catch (_: Exception) {
            chatDao.updateMessageStarred(message.id, !next)
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun getStarredMessages(): ApiResult<List<StarredMessageDto>> {
        return try {
            val resp = chatApi.getStarredMessages()
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                ApiResult.Success(
                    body.stars.map {
                        it.copy(body = e2ee.decryptBodyOnly(it.chatId, it.id, it.senderId, it.body))
                    }
                )
            } else {
                ApiResult.Error("Gagal memuat pesan berbintang")
            }
        } catch (_: Exception) {
            ApiResult.Error("Tidak dapat terhubung ke server.")
        }
    }

    suspend fun forwardMessage(messageId: String, targetChatIds: List<String>): ApiResult<Unit> {
        if (targetChatIds.isEmpty()) return ApiResult.Error("Pilih minimal 1 tujuan.")
        // Server tidak bisa membaca pesan E2EE, jadi meneruskan = mengirim pesan baru yang
        // dienkripsi ulang untuk chat tujuan (bukan menyalin baris di server).
        val src = chatDao.getMessageById(messageId) ?: return ApiResult.Error("Pesan tidak ditemukan.")
        if (src.viewOnce) return ApiResult.Error("Media sekali lihat tidak dapat diteruskan.")
        if (src.deletedAt != null) return ApiResult.Error("Pesan sudah dihapus.")

        var skippedMedia = 0
        for (target in targetChatIds.distinct()) {
            if (src.type == "text") {
                sendTextMessage(target, src.body, forwarded = true)
            } else if (!forwardMediaTo(src, target)) {
                skippedMedia++
            }
        }
        refreshChats()
        return if (skippedMedia == 0) ApiResult.Success(Unit)
        else ApiResult.Error("Media belum terunduh di perangkat ini. Buka dulu medianya, lalu teruskan lagi.")
    }

    private suspend fun forwardMediaTo(src: MessageEntity, targetChatId: String): Boolean {
        val source = src.localMediaPath?.let(::File)?.takeIf { it.exists() }
            ?: src.mediaKey?.let(mediaCache::cachedFile)
            ?: return false
        val meta = parseMediaMeta(src.mediaMetaJson) ?: com.lnconnect.app.data.api.MediaMeta()
        val safeName = meta.fileName.ifBlank { source.name }.replace('/', '_').replace('\\', '_')
        val copy = File(context.cacheDir, "fwd_${UUID.randomUUID()}_$safeName")
        return try {
            source.copyTo(copy, overwrite = true)
            sendMediaMessage(
                chatId = targetChatId,
                type = src.type,
                prepared = PreparedMedia(copy, meta.mime.ifBlank { "application/octet-stream" }, meta),
                caption = src.body,
                forwarded = true
            )
            true
        } catch (_: IOException) {
            copy.delete()
            false
        }
    }

    suspend fun setDisappearingSec(chatId: String, sec: Int): ApiResult<Unit> {
        return try {
            val resp = chatApi.updateDisappearing(chatId, DisappearingRequest(sec))
            if (resp.isSuccessful) {
                chatDao.updateDisappearingSec(chatId, sec)
                ApiResult.Success(Unit)
            } else {
                ApiResult.Error("Gagal mengubah pesan sementara (${resp.code()})")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun scheduleMessage(chatId: String, body: String, sendAtMs: Long): ApiResult<ScheduledMessageDto> {
        return try {
            val trimmed = body.trim()
            val myId = tokenStore.getTokens()?.userId ?: return ApiResult.Error("Sesi berakhir.")
            val isGroup = chatDao.getChatById(chatId)?.type == "group"
            val scheduleId = UUID.randomUUID().toString()
            // Dienkripsi sekarang untuk perangkat anggota chat saat ini; server hanya menyimpan ciphertext.
            val envelope = e2ee.encryptForChat(chatId, isGroup, scheduleId, myId, E2eeCrypto.Payload(b = trimmed))
            val resp = chatApi.createScheduledMessage(CreateScheduledRequest(scheduleId, chatId, envelope, sendAtMs))
            val resBody = resp.body()
            if (resp.isSuccessful && resBody != null) {
                ApiResult.Success(resBody.scheduled.copy(body = trimmed))
            } else {
                ApiResult.Error("Gagal menjadwalkan pesan (${resp.code()})")
            }
        } catch (e: E2eeException) {
            ApiResult.Error(e.message ?: "Pesan tidak dapat dienkripsi.")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun getScheduledMessages(chatId: String): ApiResult<List<ScheduledMessageDto>> {
        return try {
            val resp = chatApi.getScheduledMessages(chatId)
            val resBody = resp.body()
            if (resp.isSuccessful && resBody != null) {
                val myId = tokenStore.getTokens()?.userId
                ApiResult.Success(
                    resBody.scheduled.map {
                        it.copy(body = e2ee.decryptBodyOnly(it.chatId, it.id, myId, it.body))
                    }
                )
            } else {
                ApiResult.Error("Gagal memuat jadwal pesan")
            }
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun cancelScheduledMessage(id: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.deleteScheduledMessage(id)
            if (resp.isSuccessful) ApiResult.Success(Unit)
            else ApiResult.Error("Gagal membatalkan jadwal")
        } catch (_: Exception) {
            ApiResult.Error("Koneksi internet terputus.")
        }
    }

    suspend fun retryMessage(messageId: String) {
        val msg = chatDao.getMessageById(messageId) ?: return
        chatDao.updateMessageStatus(messageId, MessageDeliveryStatus.SENDING.name)
        chatDao.enqueueOutbox(
            OutboxEntity(
                clientId = msg.id,
                chatId = msg.chatId,
                type = msg.type,
                body = msg.body,
                mediaLocalPath = msg.localMediaPath,
                mediaMime = parseMediaMeta(msg.mediaMetaJson)?.mime,
                mediaKey = msg.mediaKey,
                mediaMetaJson = msg.mediaMetaJson,
                viewOnce = msg.viewOnce,
                replyToId = msg.replyToId,
                createdAt = msg.createdAt
            )
        )
        if (!flushOutbox()) {
            scheduleOutboxWorker()
        }
    }

    suspend fun flushOutbox(): Boolean = outboxMutex.withLock {
        val pending = chatDao.getPendingOutbox()
        if (pending.isEmpty()) return@withLock true
        val myId = tokenStore.getTokens()?.userId ?: return@withLock false

        var allSuccess = true
        for (item in pending) {
            try {
                var uploadedKey = item.mediaKey
                // Media diunggah sebagai blob terenkripsi; kuncinya hanya dikirim di dalam amplop pesan.
                val needsUpload = item.mediaLocalPath != null &&
                    (uploadedKey == null || !e2ee.hasFileKey(uploadedKey))
                if (needsUpload) {
                    val file = File(item.mediaLocalPath!!)
                    if (!file.exists()) {
                        chatDao.updateMessageStatus(item.clientId, MessageDeliveryStatus.FAILED.name)
                        chatDao.removeOutbox(item.clientId)
                        continue
                    }
                    val fileKey = e2ee.newFileKey()
                    val blob = File(context.cacheDir, "e2ee_${item.clientId}.tmp")
                    val uploadResp = try {
                        e2ee.encryptFile(file, blob, fileKey)
                        uploadSingleFile(
                            file = blob,
                            mime = E2eeCrypto.BLOB_MIME,
                            kind = item.type,
                            chatId = item.chatId
                        )
                    } finally {
                        blob.delete()
                    }
                    val uploadBody = uploadResp.body()
                    if (uploadResp.isSuccessful && uploadBody != null) {
                        uploadedKey = uploadBody.key
                        // Simpan kunci SEGERA: bila pengiriman pesan gagal dan diulang, blob yang sama tetap bisa dibuka.
                        e2ee.rememberFileKey(uploadedKey, fileKey, item.mediaMime ?: "application/octet-stream")
                        chatDao.updateOutboxMediaKey(item.clientId, uploadedKey)
                    } else if (uploadResp.code() in 400..499 && uploadResp.code() != 401 && uploadResp.code() != 429) {
                        chatDao.updateMessageStatus(item.clientId, MessageDeliveryStatus.FAILED.name)
                        chatDao.removeOutbox(item.clientId)
                        continue
                    } else {
                        chatDao.recordOutboxFailure(item.clientId, "Upload HTTP ${uploadResp.code()}")
                        allSuccess = false
                        break
                    }
                }

                val isGroup = chatDao.getChatById(item.chatId)?.type == "group"
                val envelope = e2ee.encryptForChat(
                    chatId = item.chatId,
                    isGroup = isGroup,
                    messageId = item.clientId,
                    senderUserId = myId,
                    payload = E2eeCrypto.Payload(
                        b = item.body,
                        m = item.mediaMetaJson,
                        f = uploadedKey?.let { e2ee.fileKeyB64(it) },
                        fw = e2ee.isForwarded(item.clientId)
                    )
                )
                val resp = chatApi.sendMessage(
                    SendMessageRequest(
                        chatId = item.chatId,
                        clientId = item.clientId,
                        type = item.type,
                        body = envelope,
                        mediaKey = uploadedKey,
                        // Metadata media ada di dalam amplop; server tidak menerima salinan apa pun.
                        mediaMetaJson = null,
                        viewOnce = item.viewOnce,
                        replyTo = item.replyToId
                    )
                )
                val body = resp.body()
                if (resp.isSuccessful && body != null) {
                    val existing = chatDao.getMessageById(item.clientId)
                    val synced = body.message.toEntity().copy(
                        localMediaPath = existing?.localMediaPath,
                        replyToSender = existing?.replyToSender,
                        replyToBody = existing?.replyToBody,
                        isOutbox = false
                    )
                    chatDao.upsertMessage(synced)
                    purgeHidden()
                    chatDao.removeOutbox(item.clientId)
                    e2ee.clearForwarded(item.clientId)
                    chatDao.raiseChatLastMessageStatus(listOf(synced.id), synced.status, MessageDeliveryStatus.fromApi(synced.status).rank)
                } else if (resp.code() in 400..499 && resp.code() != 401 && resp.code() != 429) {
                    chatDao.updateMessageStatus(item.clientId, MessageDeliveryStatus.FAILED.name)
                    chatDao.removeOutbox(item.clientId)
                } else {
                    chatDao.recordOutboxFailure(item.clientId, "HTTP ${resp.code()}")
                    allSuccess = false
                }
            } catch (e: E2eeException) {
                // Permanen: penerima belum punya kunci, atau kunci anggota chat berubah. Jangan kirim tanpa enkripsi.
                chatDao.updateMessageStatus(item.clientId, MessageDeliveryStatus.FAILED.name)
                chatDao.removeOutbox(item.clientId)
                e2ee.clearForwarded(item.clientId)
            } catch (e: Exception) {
                chatDao.recordOutboxFailure(item.clientId, e.message)
                allSuccess = false
                break
            }
        }
        allSuccess
    }

    private suspend fun uploadSingleFile(
        file: File,
        mime: String,
        kind: String,
        chatId: String?
    ): retrofit2.Response<com.lnconnect.app.data.api.MediaUploadResponse> {
        val cleanedMime = mime.lowercase().substringBefore(';').trim()
        val wireMime = if (cleanedMime in WORKER_SAFE_UPLOAD_MIMES) {
            cleanedMime
        } else {
            "application/octet-stream"
        }
        return chatApi.uploadMedia(
            file = MultipartBody.Part.createFormData(
                "file",
                file.name,
                file.asRequestBody(wireMime.toMediaTypeOrNull())
            ),
            kind = kind.toRequestBody("text/plain".toMediaTypeOrNull()),
            chatId = chatId?.toRequestBody("text/plain".toMediaTypeOrNull())
        )
    }

    private suspend fun rawAvatarFile(uri: Uri): Pair<java.io.File, String>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val type = com.lnconnect.app.data.media.rawAvatarType(context, uri) ?: return@withContext null
        val file = java.io.File.createTempFile("avatar_", ".$type", context.cacheDir)
        context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
            ?: error("Tidak dapat membaca gambar.")
        file to "image/$type"
    }

    suspend fun uploadAvatar(uri: Uri): ApiResult<String> {
        return try {
            // Stiker dan GIF/WebP beranimasi diunggah apa adanya supaya animasi/transparansi tidak hilang.
            val raw = rawAvatarFile(uri)
            if (raw != null && raw.first.length() > 2 * 1024 * 1024) {
                raw.first.delete()
                return ApiResult.Error("Ukuran GIF/stiker maksimal 2 MB.")
            }
            val prepared = if (raw == null) mediaHelper.prepareCompressedImage(uri, maxEdgePx = 720, quality = 85) else null
            val file = raw?.first ?: prepared!!.file
            val mime = raw?.second ?: prepared!!.mime
            val resp = uploadSingleFile(file, mime, kind = "avatar", chatId = null)
            file.delete()
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                when (val prof = authRepository.updateProfile(avatarKey = body.key)) {
                    is ApiResult.Success -> ApiResult.Success(body.key)
                    is ApiResult.Error -> prof
                }
            } else {
                ApiResult.Error("Gagal mengunggah foto profil (${resp.code()})")
            }
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memproses foto profil.")
        }
    }

    suspend fun setChatWallpaperFromUri(chatId: String, uri: Uri): ApiResult<String?> {
        return try {
            val prepared = mediaHelper.prepareCompressedImage(uri, maxEdgePx = 1440, quality = 80)
            val resp = uploadSingleFile(prepared.file, prepared.mime, kind = "wallpaper", chatId = chatId)
            prepared.file.delete()
            val body = resp.body()
            if (resp.isSuccessful && body != null) {
                setChatWallpaperPreset(chatId, body.key)
            } else {
                ApiResult.Error("Gagal mengunggah wallpaper (${resp.code()})")
            }
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "Gagal memproses wallpaper.")
        }
    }

    suspend fun setChatWallpaperPreset(chatId: String, wallpaperKey: String?): ApiResult<String?> {
        return try {
            val resp = chatApi.updateWallpaper(chatId, WallpaperRequest(wallpaperKey))
            if (resp.isSuccessful) {
                chatDao.updateWallpaper(chatId, wallpaperKey)
                ApiResult.Success(wallpaperKey)
            } else ApiResult.Error("Gagal menyimpan wallpaper (${resp.code()})")
        } catch (_: Exception) {
            ApiResult.Error("Gagal menyimpan wallpaper (sedang offline).")
        }
    }

    private val hiddenPrefs by lazy { context.getSharedPreferences("hidden_messages", Context.MODE_PRIVATE) }

    private suspend fun hideLocally(messageId: String) {
        evictMedia(messageId)
        hiddenPrefs.edit().putBoolean(messageId, true).apply()
        chatDao.deleteMessageLocal(messageId)
        chatDao.clearPinnedBanner(messageId)
    }

    private suspend fun purgeHidden() {
        hiddenPrefs.all.keys.forEach { chatDao.deleteMessageLocal(it) }
    }

    suspend fun clearChat(chatId: String): ApiResult<Unit> {
        return try {
            val resp = chatApi.clearChat(chatId)
            if (!resp.isSuccessful) return ApiResult.Error("Gagal membersihkan chat (${resp.code()})")
            val appDirs = listOf(context.cacheDir.absolutePath, context.filesDir.absolutePath)
            chatDao.getAllMessages(chatId).forEach { msg ->
                msg.mediaKey?.let { mediaCache.evict(it); mediaHelper.deleteDownloaded(it) }
                msg.localMediaPath?.takeIf { path -> appDirs.any { path.startsWith(it) } }?.let { java.io.File(it).delete() }
            }
            chatDao.clearChatMessages(chatId)
            chatDao.getChatById(chatId)?.let { chatDao.upsertChat(it.copy(lastMessageText = null, lastMessageStatus = null)) }
            ApiResult.Success(Unit)
        } catch (_: Exception) {
            ApiResult.Error("Koneksi dibutuhkan untuk membersihkan chat.")
        }
    }

    private suspend fun evictMedia(messageId: String) {
        chatDao.getMessageById(messageId)?.mediaKey?.let { mediaCache.evict(it) }
    }

    suspend fun markViewOnceOpened(messageId: String) {
        evictMedia(messageId)
        chatDao.markViewOnceOpened(messageId)
        runCatching { chatApi.markViewOnceOpened(messageId) }
    }

    fun parseMediaMeta(raw: String?): MediaMeta? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<MediaMeta>(raw) }.getOrNull()
    }

    fun parseReactions(raw: String?): List<ReactionSummaryDto> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ReactionSummaryDto>>(raw) }.getOrDefault(emptyList())
    }

    private fun scheduleOutboxWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            OutboxSyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    suspend fun togglePin(chatId: String, targetPinned: Boolean): ApiResult<Unit> {
        if (targetPinned && chatDao.getPinnedCount() >= 3) {
            return ApiResult.Error("Maksimal 3 chat dapat disematkan.")
        }
        recordPendingPrefs(chatId, PendingPrefs(pinned = targetPinned))
        chatDao.setPinned(chatId, targetPinned)
        return updateServerPrefs(chatId)
    }

    suspend fun toggleArchive(chatId: String, archived: Boolean): ApiResult<Unit> {
        // Catat dulu sebelum menyentuh database, supaya refresh yang sedang berjalan tidak menimpanya.
        recordPendingPrefs(chatId, PendingPrefs(archived = archived))
        chatDao.setArchived(chatId, archived)
        return updateServerPrefs(chatId)
    }

    suspend fun toggleMute(chatId: String, muted: Boolean): ApiResult<Unit> {
        recordPendingPrefs(chatId, PendingPrefs(muted = muted))
        chatDao.setMuted(chatId, muted)
        return updateServerPrefs(chatId)
    }

    suspend fun deleteChat(chatId: String): ApiResult<Unit> {
        chatDao.clearChatMessages(chatId)
        chatDao.deleteChat(chatId)
        return try {
            val resp = chatApi.deleteChat(chatId)
            if (resp.isSuccessful) ApiResult.Success(Unit) else ApiResult.Error("Gagal menghapus di server")
        } catch (_: Exception) {
            ApiResult.Error("Dihapus secara lokal; akan disinkronkan saat online.")
        }
    }

    /**
     * Perubahan arsip/sematkan/bisukan yang belum (atau baru saja) dikonfirmasi server.
     * Selama masih tercatat di sini, refreshChats() tidak boleh menimpa nilai lokal dengan data server
     * yang mungkin basi — inilah penyebab chat yang baru dikeluarkan dari arsip balik lagi.
     */
    private data class PendingPrefs(
        val pinned: Boolean? = null,
        val archived: Boolean? = null,
        val muted: Boolean? = null,
        val confirmedAt: Long? = null
    ) {
        fun mergedWith(o: PendingPrefs) = PendingPrefs(
            pinned = o.pinned ?: pinned,
            archived = o.archived ?: archived,
            muted = o.muted ?: muted,
            confirmedAt = null
        )
    }

    private val pendingPrefs = HashMap<String, PendingPrefs>()
    private val pendingLock = Any()
    private val prefsGraceMs = 20_000L

    private fun recordPendingPrefs(chatId: String, change: PendingPrefs) {
        synchronized(pendingLock) {
            pendingPrefs[chatId] = pendingPrefs[chatId]?.mergedWith(change) ?: change
        }
    }

    private fun activePending(chatId: String): PendingPrefs? = synchronized(pendingLock) {
        val p = pendingPrefs[chatId] ?: return null
        val done = p.confirmedAt
        if (done != null && System.currentTimeMillis() - done > prefsGraceMs) {
            pendingPrefs.remove(chatId)
            null
        } else p
    }

    private suspend fun flushPendingPrefs() {
        val ids = synchronized(pendingLock) {
            pendingPrefs.filterValues { it.confirmedAt == null }.keys.toList()
        }
        ids.forEach { updateServerPrefs(it) }
    }

    private suspend fun updateServerPrefs(chatId: String): ApiResult<Unit> {
        val snapshot = synchronized(pendingLock) { pendingPrefs[chatId] }
            ?: return ApiResult.Success(Unit)
        return try {
            val resp = chatApi.updatePrefs(
                chatId,
                ChatPrefsRequest(pinned = snapshot.pinned, archived = snapshot.archived, muted = snapshot.muted)
            )
            if (resp.isSuccessful) {
                synchronized(pendingLock) {
                    // Tahan sebentar: balasan getChats yang sudah terlanjur dikirim bisa saja masih lama.
                    if (pendingPrefs[chatId] == snapshot) {
                        pendingPrefs[chatId] = snapshot.copy(confirmedAt = System.currentTimeMillis())
                    }
                }
                ApiResult.Success(Unit)
            } else {
                // Ditolak server (mis. batas sematkan): lepas catatan agar tampilan ikut data server.
                if (resp.code() in 400..499 && resp.code() != 408 && resp.code() != 429) {
                    synchronized(pendingLock) { if (pendingPrefs[chatId] == snapshot) pendingPrefs.remove(chatId) }
                }
                ApiResult.Error("Gagal menyimpan pengaturan chat (${resp.code()})")
            }
        } catch (_: Exception) {
            // Offline / server error: catatan dipertahankan dan dicoba lagi di refresh berikutnya.
            ApiResult.Error("Tersimpan lokal (sedang offline).")
        }
    }

    suspend fun markChatRead(chatId: String) {
        if (ChatLockStore.isHidden(chatId)) return
        val myId = tokenStore.getTokens()?.userId ?: return
        val unreadIds = chatDao.getUnreadIncomingIds(chatId, myId)
        if (unreadIds.isNotEmpty()) {
            chatDao.updateMessagesStatus(unreadIds, MessageDeliveryStatus.READ.name)
        }
        chatDao.clearUnreadCount(chatId)
        runCatching {
            chatApi.markRead(ReadRequest(chatId = chatId, lastMessageId = unreadIds.firstOrNull()))
        }
    }

    /** Muat ulang pesan dari server setelah kunci dipulihkan. */
    suspend fun resyncAfterRestore() {
        chatDao.deleteAllMessages()
        refreshChats()
    }

    suspend fun searchLocal(query: String): List<LocalSearchHit> {
        val cleaned = query.trim().replace("\"", "")
        if (cleaned.length < 2) return emptyList()
        return runCatching {
            chatDao.searchMessagesFts("$cleaned*")
        }.getOrDefault(emptyList())
    }

    suspend fun searchRemote(query: String): List<SearchMessageHitDto> {
        val cleaned = query.trim()
        if (cleaned.length < 2) return emptyList()
        return runCatching {
            val resp = chatApi.searchMessages(cleaned)
            if (resp.isSuccessful) {
                resp.body()?.results.orEmpty().map {
                    it.copy(body = e2ee.decryptBodyOnly(it.chatId, it.id, it.senderId, it.body))
                }
            } else emptyList()
        }.getOrDefault(emptyList())
    }

    private suspend fun handleIncomingMessage(dto: MessageDto) {
        val myId = tokenStore.getTokens()?.userId
        val existingChat = chatDao.getChatById(dto.chatId)
        val existingMsg = chatDao.getMessageById(dto.id)
        val replyRef = dto.replyTo?.let { chatDao.getMessageById(it) }

        val entity = dto.toEntity().copy(
            replyToSender = replyRef?.senderName ?: existingMsg?.replyToSender,
            replyToBody = replyRef?.body ?: existingMsg?.replyToBody,
            isOutbox = false
        )
        // Update status log panggilan: jangan tambah unread atau geser urutan chat
        if (dto.type == "call" && existingMsg != null) {
            if (existingMsg.deletedAt != null) return
            chatDao.upsertMessage(
                entity.copy(isStarred = existingMsg.isStarred, isPinned = existingMsg.isPinned)
            )
            purgeHidden()
            return
        }
        chatDao.upsertMessage(entity)
        purgeHidden()

        val isFromPeer = dto.senderId != myId
        val isCurrentlyOpen = openChatId == dto.chatId

        // Gunakan isi yang sudah didekripsi (entity), bukan field mentah dari server.
        val previewBody = previewFor(dto.type, entity.body, entity.mediaMetaJson)

        if (existingChat != null) {
            val nextUnread = when {
                !isFromPeer -> existingChat.unreadCount
                dto.type == "call" -> existingChat.unreadCount
                isCurrentlyOpen -> 0
                else -> existingChat.unreadCount + 1
            }
            chatDao.upsertChat(
                existingChat.copy(
                    lastMessageId = dto.id,
                    lastMessageText = previewBody,
                    lastMessageTime = dto.createdAt,
                    lastMessageSenderId = dto.senderId,
                    lastMessageStatus = entity.status,
                    unreadCount = nextUnread,
                    archived = false,
                    typingLabel = if (isFromPeer) null else existingChat.typingLabel
                )
            )
        } else {
            refreshChats()
        }

        if (isFromPeer) {
            if (isCurrentlyOpen) {
                markChatRead(dto.chatId)
            } else {
                runCatching { chatApi.markDelivered(DeliveredRequest(listOf(dto.id))) }
            }
        }
    }

    /** Dipanggil saat push pesan diterima (app tertutup): HP penerima sudah menerima pesan = centang dua. */
    suspend fun markDeliveredFromPush(messageId: String) {
        runCatching { chatApi.markDelivered(DeliveredRequest(listOf(messageId))) }
    }

    private suspend fun handleReceiptUpdate(event: WsEvent.ReceiptUpdate) {
        val targetStatus = MessageDeliveryStatus.fromApi(event.status)
        chatDao.raiseChatLastMessageStatus(event.messageIds, targetStatus.name, targetStatus.rank)
        val idsToAdvance = mutableListOf<String>()
        for (id in event.messageIds) {
            val existing = chatDao.getMessageById(id) ?: continue
            val currentRank = runCatching {
                MessageDeliveryStatus.valueOf(existing.status).rank
            }.getOrDefault(0)
            if (targetStatus.rank > currentRank) {
                idsToAdvance.add(id)
            }
        }
        if (idsToAdvance.isNotEmpty()) {
            chatDao.updateMessagesStatus(idsToAdvance, targetStatus.name)
        }
    }

    private suspend fun handleTypingUpdate(event: WsEvent.TypingUpdate) {
        val myId = tokenStore.getTokens()?.userId
        if (event.userId == myId) return

        val label = when (event.activity) {
            "typing" -> "sedang mengetik..."
            "recording" -> "merekam suara..."
            else -> null
        }
        chatDao.updateTyping(event.chatId, label)

        typingClearJobs[event.chatId]?.cancel()
        if (label != null) {
            typingClearJobs[event.chatId] = scope.launch {
                delay(4_200)
                chatDao.updateTyping(event.chatId, null)
            }
        }
    }

    fun mapChatDto(dto: ChatDto, existing: ChatEntity? = null) = dto.toEntity(existing)

    private fun ChatDto.toEntity(existing: ChatEntity?) = ChatEntity(
        id = id,
        type = type,
        title = title,
        peerUserId = peerUserId,
        peerUsername = peerUsername,
        peerDisplayName = peerDisplayName,
        peerAvatarKey = peerAvatarKey,
        wallpaperKey = wallpaperKey,
        disappearingSec = disappearingSec,
        memberCount = memberCount,
        myRole = myRole,
        pinnedMessageId = pinnedMessageId?.takeUnless { hiddenPrefs.contains(it) },
        pinnedMessageBody = pinnedMessageBody?.takeUnless { pinnedMessageId?.let(hiddenPrefs::contains) == true },
        peerOnline = peerOnline,
        peerLastSeen = peerLastSeen,
        lastMessageId = lastMessageId,
        lastMessageText = lastMessageText,
        lastMessageTime = lastMessageTime,
        lastMessageSenderId = lastMessageSenderId,
        lastMessageStatus = lastMessageStatus?.let { MessageDeliveryStatus.fromApi(it).name },
        unreadCount = unreadCount,
        pinned = pinned,
        archived = archived,
        muted = muted,
        draftText = existing?.draftText.orEmpty(),
        typingLabel = existing?.typingLabel
    )

    /** Mendekripsi amplop E2EE (bila ada) sebelum pesan masuk ke database lokal. */
    private fun MessageDto.toEntity(): MessageEntity {
        val content = e2ee.resolveContent(
            chatId = chatId,
            messageId = id,
            senderUserId = senderId,
            body = body,
            mediaKey = mediaKey,
            serverMediaMetaJson = mediaMetaJson,
            serverForwarded = forwarded
        )
        return MessageEntity(
            id = id,
            chatId = chatId,
            senderId = senderId,
            senderName = senderName,
            type = type,
            body = content.body,
            mediaKey = mediaKey,
            mediaMetaJson = content.mediaMetaJson,
            viewOnce = viewOnce,
            forwarded = content.forwarded,
            replyToId = replyTo,
            status = MessageDeliveryStatus.fromApi(status).name,
            createdAt = createdAt,
            editedAt = editedAt,
            deletedAt = deletedAt,
            expiresAt = expiresAt,
            reactionsJson = if (reactions.isEmpty()) null else json.encodeToString(reactions),
            isStarred = isStarred,
            isPinned = isPinned,
            isOutbox = false
        )
    }

    /** Teks pratinjau (daftar chat, banner sematan) dari isi pesan yang sudah dibuka. */
    private fun previewFor(type: String, body: String, metaJson: String?): String {
        if (body.isNotBlank()) return body
        val meta = parseMediaMeta(metaJson)
        return when (type) {
            "image" -> if (meta?.isSticker == true) "😊 Stiker" else "📷 Foto"
            "video" -> if (meta?.isVideoNote == true) "🎬 Catatan video" else "🎥 Video"
            "audio" -> if (meta?.waveform.isNullOrEmpty()) "🎵 Audio" else "🎤 Pesan suara"
            "file" -> "📎 ${meta?.fileName?.ifBlank { "Berkas" } ?: "Berkas"}"
            else -> ""
        }
    }

    /**
     * Server hanya memegang ciphertext, jadi pratinjau dari server generik ("🔒 Pesan terenkripsi").
     * Bila pesannya ada di database lokal (sudah didekripsi), pakai teks aslinya.
     */
    private suspend fun ChatEntity.withLocalPreviews(dto: ChatDto): ChatEntity {
        var result = this
        dto.lastMessageId?.let { chatDao.getMessageById(it) }
            ?.takeIf { it.deletedAt == null }
            ?.let { previewFor(it.type, it.body, it.mediaMetaJson) }
            ?.takeIf { it.isNotBlank() }
            ?.let { result = result.copy(lastMessageText = it) }
        dto.pinnedMessageId?.let { chatDao.getMessageById(it) }
            ?.let { previewFor(it.type, it.body, it.mediaMetaJson) }
            ?.takeIf { it.isNotBlank() }
            ?.let { result = result.copy(pinnedMessageBody = it) }
        return result
    }

    companion object {
        private val WORKER_SAFE_UPLOAD_MIMES = setOf(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "video/mp4",
            "video/quicktime",
            "audio/mp4",
            "audio/m4a",
            "audio/aac",
            "audio/mpeg",
            "audio/ogg",
            "application/pdf",
            "text/plain",
            "application/zip",
            "application/octet-stream",
            E2eeCrypto.BLOB_MIME
        )
    }
}
