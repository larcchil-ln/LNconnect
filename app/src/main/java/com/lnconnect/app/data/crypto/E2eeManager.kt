package com.lnconnect.app.data.crypto

import com.lnconnect.app.data.api.E2eeApi
import com.lnconnect.app.data.api.RegisterDeviceRequest
import com.lnconnect.app.data.crypto.E2eeCrypto.DeviceKeys
import com.lnconnect.app.data.crypto.E2eeCrypto.DevicePublicKey
import com.lnconnect.app.data.api.KeyBackupDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.lnconnect.app.data.crypto.E2eeCrypto.Opened
import com.lnconnect.app.data.crypto.E2eeCrypto.Payload
import com.lnconnect.app.data.local.CryptoTokenStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Kegagalan E2EE yang bersifat permanen (percobaan ulang tidak akan membantu). */
sealed class E2eeException(message: String) : Exception(message) {
    class PeerHasNoKeys(val userIds: List<String>) :
        E2eeException("Penerima belum memakai versi aplikasi dengan enkripsi end-to-end.")

    class KeyChanged(val userId: String) :
        E2eeException("Kunci keamanan seorang anggota chat berubah. Pesan tidak dikirim demi keamanan.")

    class NotSignedIn : E2eeException("Belum masuk.")
}

/**
 * Titik masuk E2EE untuk aplikasi: mengelola identitas perangkat, mendaftarkan kunci publik,
 * mengenkripsi pesan keluar, dan membuka pesan masuk.
 */
@Singleton
class E2eeManager @Inject constructor(
    private val store: E2eeKeyStore,
    private val api: E2eeApi,
    private val tokenStore: CryptoTokenStore
) {
    class ResolvedContent(val body: String, val mediaMetaJson: String?, val forwarded: Boolean)

    private class CachedRecipients(val at: Long, val devices: List<DevicePublicKey>, val missing: List<String>)

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val recipientCache = ConcurrentHashMap<String, CachedRecipients>()

    @Volatile
    private var identity: DeviceKeys? = null

    // ------------------------------------------------------------ identity

    /**
     * Pastikan perangkat ini punya kunci dan sudah terdaftar di server untuk sesi saat ini.
     * Boleh dipanggil berkali-kali; hanya bicara ke jaringan saat benar-benar perlu.
     * @throws IOException bila jaringan gagal (aman dicoba ulang).
     */
    suspend fun ensureReady(): DeviceKeys = mutex.withLock {
        val tokens = tokenStore.getTokens() ?: throw E2eeException.NotSignedIn()

        var keys: DeviceKeys = identity
            ?: store.loadIdentity()?.takeIf { it.userId == tokens.userId }?.keys
            ?: E2eeCrypto.generateDeviceKeys().also { store.saveIdentity(tokens.userId, it) }
        identity = keys

        if (store.registeredSessionId() != tokens.sessionId) {
            var resp = api.registerDevice(RegisterDeviceRequest(keys.deviceId, E2eeCrypto.b64(keys.publicKey)))
            if (resp.code() == 409) {
                // device id sudah dipakai dengan kunci lain (mis. data korup): mulai identitas baru.
                keys = E2eeCrypto.generateDeviceKeys()
                store.saveIdentity(tokens.userId, keys)
                identity = keys
                resp = api.registerDevice(RegisterDeviceRequest(keys.deviceId, E2eeCrypto.b64(keys.publicKey)))
            }
            if (!resp.isSuccessful) throw IOException("Pendaftaran kunci perangkat gagal (${resp.code()})")
            store.setRegisteredSessionId(tokens.sessionId)
        }
        keys
    }

    /** Hapus semua material E2EE (logout). */
    fun wipe() {
        identity = null
        recipientCache.clear()
        store.wipe()
    }

    private fun currentIdentity(): DeviceKeys? = identity ?: store.loadIdentity()?.keys?.also { identity = it }

    // ------------------------------------------------------------- sending

    private suspend fun recipientsFor(chatId: String, isGroup: Boolean, myUserId: String): List<DevicePublicKey> {
        val now = System.currentTimeMillis()
        val cached = recipientCache[chatId]
        val entry = if (cached != null && now - cached.at < RECIPIENT_TTL_MS) cached else {
            val resp = api.getChatDevices(chatId)
            if (!resp.isSuccessful) throw IOException("Gagal mengambil kunci anggota chat (${resp.code()})")
            val body = resp.body() ?: throw IOException("Respons kunci kosong")

            val devices = body.devices.map { d ->
                val pub = E2eeCrypto.unb64(d.publicKey)
                if (!store.checkOrPin(d.userId, d.deviceId, d.publicKey)) throw E2eeException.KeyChanged(d.userId)
                DevicePublicKey(d.userId, d.deviceId, pub)
            }
            val usersWithKeys = devices.map { it.userId }.toSet()
            val missing = body.members.filter { it != myUserId && it !in usersWithKeys }
            CachedRecipients(now, devices, missing).also { recipientCache[chatId] = it }
        }

        // Chat 1:1 tidak boleh "turun" ke tanpa-enkripsi atau terkirim hanya ke diri sendiri.
        // Grup: anggota tanpa kunci dilewati (mereka memang belum bisa membaca).
        if (!isGroup && entry.missing.isNotEmpty()) throw E2eeException.PeerHasNoKeys(entry.missing)
        return entry.devices
    }

    /** Enkripsi sebuah pesan untuk semua perangkat anggota chat (termasuk perangkat ini). */
    suspend fun encryptForChat(
        chatId: String,
        isGroup: Boolean,
        messageId: String,
        senderUserId: String,
        payload: Payload
    ): String {
        val me = ensureReady()
        val recipients = recipientsFor(chatId, isGroup, senderUserId)
        val withSelf = (recipients + DevicePublicKey(senderUserId, me.deviceId, me.publicKey))
            .distinctBy { it.deviceId }
        return E2eeCrypto.encrypt(payload, E2eeCrypto.aad(chatId, messageId, senderUserId), me, withSelf)
    }

    // ----------------------------------------------------------- receiving

    private fun open(chatId: String, messageId: String, senderUserId: String, body: String): Opened {
        val me = currentIdentity() ?: return Opened.NotForThisDevice
        for (key in listOf(me) + store.loadOldKeys()) {
            val result = E2eeCrypto.open(body, E2eeCrypto.aad(chatId, messageId, senderUserId), key) { deviceId, pub ->
                store.checkOrPin(senderUserId, deviceId, pub)
            }
            if (result != Opened.NotForThisDevice) return result
        }
        return Opened.NotForThisDevice
    }

    // -------------------------------------------------------- cadangan PIN

    suspend fun hasBackup(): Boolean = fetchBackup() != null

    private suspend fun fetchBackup(): String? {
        val resp = api.getBackup()
        if (!resp.isSuccessful) throw IOException("Gagal mengambil cadangan (${resp.code()})")
        return resp.body()?.blob
    }

    suspend fun saveBackup(pin: String) {
        val me = ensureReady()
        val userId = tokenStore.getTokens()?.userId ?: throw E2eeException.NotSignedIn()
        val all = (listOf(me) + store.loadOldKeys()).distinctBy { it.deviceId }
        val blob = withContext(Dispatchers.Default) { KeyBackup.seal(all, pin, userId) }
        if (!api.putBackup(KeyBackupDto(blob)).isSuccessful) throw IOException("Gagal menyimpan cadangan")
    }

    suspend fun restoreBackup(pin: String) {
        val userId = tokenStore.getTokens()?.userId ?: throw E2eeException.NotSignedIn()
        val blob = fetchBackup() ?: throw IOException("Belum ada cadangan")
        val keys = withContext(Dispatchers.Default) { KeyBackup.open(blob, pin, userId) }
        store.addOldKeys(keys)
        saveBackup(pin) // sertakan juga kunci perangkat yang sekarang
    }

    /** Ubah field pesan dari server menjadi isi yang dapat ditampilkan. Pesan lama (non-E2EE) lewat apa adanya. */
    fun resolveContent(
        chatId: String,
        messageId: String,
        senderUserId: String,
        body: String,
        mediaKey: String?,
        serverMediaMetaJson: String?,
        serverForwarded: Boolean
    ): ResolvedContent {
        if (!E2eeCrypto.isEnvelope(body)) return ResolvedContent(body, serverMediaMetaJson, serverForwarded)
        return when (val r = open(chatId, messageId, senderUserId, body)) {
            is Opened.Ok -> {
                val payload = r.payload
                if (mediaKey != null && payload.f != null) {
                    val mime = payload.m?.let { runCatching { json.parseToJsonElement(it).jsonObject["mime"]?.jsonPrimitive?.contentOrNull }.getOrNull() }
                    runCatching { store.putMediaKey(mediaKey, E2eeCrypto.unb64(payload.f), mime ?: "application/octet-stream") }
                }
                ResolvedContent(payload.b, payload.m, payload.fw || serverForwarded)
            }
            Opened.NotForThisDevice -> ResolvedContent(NOTICE_NOT_FOR_DEVICE, null, serverForwarded)
            Opened.SenderKeyChanged -> ResolvedContent(NOTICE_KEY_CHANGED, null, serverForwarded)
            Opened.Invalid -> ResolvedContent(NOTICE_UNREADABLE, null, serverForwarded)
        }
    }

    /** Untuk field yang hanya berisi teks (edit, berbintang, terjadwal, hasil cari). */
    fun decryptBodyOnly(chatId: String, messageId: String, senderUserId: String?, body: String): String {
        if (!E2eeCrypto.isEnvelope(body)) return body
        if (senderUserId == null) return NOTICE_UNREADABLE
        return when (val r = open(chatId, messageId, senderUserId, body)) {
            is Opened.Ok -> r.payload.b
            Opened.NotForThisDevice -> NOTICE_NOT_FOR_DEVICE
            Opened.SenderKeyChanged -> NOTICE_KEY_CHANGED
            Opened.Invalid -> NOTICE_UNREADABLE
        }
    }

    // --------------------------------------------------------------- media

    fun newFileKey(): ByteArray = E2eeCrypto.newFileKey()
    fun encryptFile(src: File, dst: File, key: ByteArray) = E2eeCrypto.encryptFile(src, dst, key)
    fun decryptFile(src: File, dst: File, key: ByteArray) = E2eeCrypto.decryptFile(src, dst, key)

    fun rememberFileKey(mediaKey: String, key: ByteArray, mime: String) = store.putMediaKey(mediaKey, key, mime)
    fun fileKeyB64(mediaKey: String): String? = store.getMediaKey(mediaKey)?.let { E2eeCrypto.b64(it.key) }
    fun hasFileKey(mediaKey: String): Boolean = store.getMediaKey(mediaKey) != null

    // ------------------------------------------------------------ forwarded

    fun markForwarded(clientId: String) = store.markForwarded(clientId)
    fun isForwarded(clientId: String): Boolean = store.isForwarded(clientId)
    fun clearForwarded(clientId: String) = store.clearForwarded(clientId)

    // -------------------------------------------------------- safety number

    /**
     * Angka keamanan untuk membandingkan identitas dengan lawan bicara secara langsung.
     * Null bila belum ada kunci yang dipin (belum pernah bertukar pesan).
     */
    fun safetyNumber(myUserId: String, peerUserId: String): String? {
        val mine = store.pinnedKeys(myUserId)
        val theirs = store.pinnedKeys(peerUserId)
        if (mine.isEmpty() || theirs.isEmpty()) return null
        return E2eeCrypto.safetyNumber(myUserId, mine, peerUserId, theirs)
    }

    companion object {
        private const val RECIPIENT_TTL_MS = 30_000L
        const val NOTICE_NOT_FOR_DEVICE = "🔒 Pesan ini dikirim sebelum perangkat ini terdaftar, jadi tidak bisa dibuka."
        const val NOTICE_KEY_CHANGED = "⚠️ Kunci keamanan pengirim berubah. Pesan tidak ditampilkan."
        const val NOTICE_UNREADABLE = "🔒 Pesan terenkripsi tidak dapat dibuka."
    }
}
