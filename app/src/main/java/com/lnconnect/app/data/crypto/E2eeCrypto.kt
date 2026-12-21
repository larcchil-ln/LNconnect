package com.lnconnect.app.data.crypto

import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import com.google.crypto.tink.subtle.AesGcmJce
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.Random
import com.google.crypto.tink.subtle.X25519
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

/**
 * Primitif kripto E2EE LNConnect (tanpa dependensi Android, bisa diuji di JVM).
 *
 * Skema (amplop v1):
 *  - Tiap perangkat punya pasangan kunci statis X25519.
 *  - Tiap pesan: kunci acak K (256 bit) mengenkripsi payload dengan AES-256-GCM.
 *  - K dibungkus terpisah untuk SETIAP perangkat penerima (termasuk perangkat pengirim sendiri):
 *      dh1 = X25519(ephemeralPriv, recipientPub)   -> kerahasiaan
 *      dh2 = X25519(senderStaticPriv, recipientPub) -> autentikasi pengirim
 *      wrapKey = HKDF-SHA256(dh1 || dh2, salt = ephPub || recipientPub || senderPub)
 *  - AAD mengikat ciphertext ke chat, ID pesan, dan ID pengirim sehingga server tidak bisa
 *    memindahkan ciphertext ke chat lain atau mengatasnamakan pengirim lain.
 *
 * Batasan yang disengaja: tidak ada forward secrecy / ratchet (kunci perangkat statis).
 */
object E2eeCrypto {
    const val PREFIX = "e2ee1:"
    const val BLOB_MIME = "application/x-lnc-e2ee"

    private const val VERSION = 1
    private const val KEY_BYTES = 32
    private const val STREAM_SEGMENT = 1 shl 20
    private val HKDF_INFO = "lnc-e2ee1-wrap".toByteArray(Charsets.UTF_8)
    private val MEDIA_AAD = "lnc-e2ee1-media".toByteArray(Charsets.UTF_8)

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val b64Enc = Base64.getUrlEncoder().withoutPadding()
    private val b64Dec = Base64.getUrlDecoder()

    // ---------------------------------------------------------------- model

    class DeviceKeys(
        val deviceId: String,
        val privateKey: ByteArray,
        val publicKey: ByteArray
    )

    class DevicePublicKey(
        val userId: String,
        val deviceId: String,
        val publicKey: ByteArray
    )

    /** Isi pesan sebenarnya. Hanya ini yang pernah terlihat sebagai plaintext, dan hanya di perangkat. */
    @Serializable
    data class Payload(
        /** Teks pesan / keterangan media. */
        val b: String = "",
        /** media_meta_json asli (ukuran, mime, nama berkas, waveform, ...). */
        val m: String? = null,
        /** Kunci berkas media (base64url) bila ini pesan media. */
        val f: String? = null,
        /** Pesan diteruskan. */
        val fw: Boolean = false
    )

    @Serializable
    private data class WrappedKey(val e: String, val w: String)

    @Serializable
    private data class Envelope(
        val v: Int = VERSION,
        /** device id pengirim */
        val s: String,
        /** kunci publik perangkat pengirim */
        val sp: String,
        /** payload terenkripsi (iv || ciphertext || tag) */
        val c: String,
        /** device id penerima -> kunci K terbungkus */
        val k: Map<String, WrappedKey>
    )

    sealed interface Opened {
        data class Ok(val payload: Payload, val senderDeviceId: String) : Opened
        data object NotForThisDevice : Opened
        data object SenderKeyChanged : Opened
        data object Invalid : Opened
    }

    // ----------------------------------------------------------------- util

    fun b64(bytes: ByteArray): String = b64Enc.encodeToString(bytes)
    fun unb64(s: String): ByteArray = b64Dec.decode(s)

    fun isEnvelope(body: String?): Boolean = body != null && body.startsWith(PREFIX)

    fun generateDeviceKeys(): DeviceKeys {
        val priv = X25519.generatePrivateKey()
        return DeviceKeys(UUID.randomUUID().toString(), priv, X25519.publicFromPrivate(priv))
    }

    fun aad(chatId: String, messageId: String, senderUserId: String): ByteArray =
        "lnc-e2ee1|$chatId|$messageId|$senderUserId".toByteArray(Charsets.UTF_8)

    private fun sharedSecret(priv: ByteArray, pub: ByteArray): ByteArray {
        require(pub.size == KEY_BYTES) { "Panjang kunci publik tidak valid" }
        val secret = X25519.computeSharedSecret(priv, pub)
        // Titik berorde kecil menghasilkan rahasia nol: tolak.
        var acc = 0
        for (b in secret) acc = acc or b.toInt()
        require(acc != 0) { "Kunci publik tidak valid" }
        return secret
    }

    private fun wrapKey(dh1: ByteArray, dh2: ByteArray, ephPub: ByteArray, recipientPub: ByteArray, senderPub: ByteArray): ByteArray =
        Hkdf.computeHkdf("HmacSha256", dh1 + dh2, ephPub + recipientPub + senderPub, HKDF_INFO, KEY_BYTES)

    // -------------------------------------------------------------- message

    fun encrypt(
        payload: Payload,
        aad: ByteArray,
        sender: DeviceKeys,
        recipients: List<DevicePublicKey>
    ): String {
        require(recipients.isNotEmpty()) { "Tidak ada perangkat penerima" }
        val messageKey = Random.randBytes(KEY_BYTES)
        val sealed = AesGcmJce(messageKey).encrypt(json.encodeToString(payload).toByteArray(Charsets.UTF_8), aad)

        val wrapped = LinkedHashMap<String, WrappedKey>()
        for (r in recipients) {
            val ephPriv = X25519.generatePrivateKey()
            val ephPub = X25519.publicFromPrivate(ephPriv)
            val dh1 = sharedSecret(ephPriv, r.publicKey)
            val dh2 = sharedSecret(sender.privateKey, r.publicKey)
            val wk = wrapKey(dh1, dh2, ephPub, r.publicKey, sender.publicKey)
            wrapped[r.deviceId] = WrappedKey(b64(ephPub), b64(AesGcmJce(wk).encrypt(messageKey, aad)))
        }
        val env = Envelope(s = sender.deviceId, sp = b64(sender.publicKey), c = b64(sealed), k = wrapped)
        return PREFIX + json.encodeToString(env)
    }

    /**
     * @param verifySender dipanggil dengan (deviceId pengirim, kunci publik base64url) sebelum
     *        dekripsi; kembalikan false bila kunci itu bertentangan dengan kunci yang pernah dipin.
     */
    fun open(
        wire: String,
        aad: ByteArray,
        me: DeviceKeys,
        verifySender: (deviceId: String, publicKeyB64: String) -> Boolean
    ): Opened {
        val env = try {
            json.decodeFromString<Envelope>(wire.removePrefix(PREFIX))
        } catch (_: Exception) {
            return Opened.Invalid
        }
        if (env.v != VERSION) return Opened.Invalid
        val mine = env.k[me.deviceId] ?: return Opened.NotForThisDevice
        return try {
            if (!verifySender(env.s, env.sp)) return Opened.SenderKeyChanged
            val senderPub = unb64(env.sp)
            val ephPub = unb64(mine.e)
            val dh1 = sharedSecret(me.privateKey, ephPub)
            val dh2 = sharedSecret(me.privateKey, senderPub)
            val wk = wrapKey(dh1, dh2, ephPub, me.publicKey, senderPub)
            val messageKey = AesGcmJce(wk).decrypt(unb64(mine.w), aad)
            val plain = AesGcmJce(messageKey).decrypt(unb64(env.c), aad)
            Opened.Ok(json.decodeFromString<Payload>(plain.toString(Charsets.UTF_8)), env.s)
        } catch (_: Exception) {
            Opened.Invalid
        }
    }

    // ---------------------------------------------------------------- media

    fun newFileKey(): ByteArray = Random.randBytes(KEY_BYTES)

    private fun streaming(key: ByteArray) =
        AesGcmHkdfStreaming(key, "HmacSha256", KEY_BYTES, STREAM_SEGMENT, 0)

    fun encryptFile(src: File, dst: File, key: ByteArray) {
        src.inputStream().use { input ->
            streaming(key).newEncryptingStream(dst.outputStream(), MEDIA_AAD).use { out -> input.copyTo(out) }
        }
    }

    fun decryptFile(src: File, dst: File, key: ByteArray) {
        streaming(key).newDecryptingStream(src.inputStream(), MEDIA_AAD).use { input ->
            dst.outputStream().use { out -> input.copyTo(out) }
        }
    }

    // ------------------------------------------------------- safety number

    /**
     * Angka keamanan 60 digit untuk dua pengguna. Kedua pihak yang membandingkan angka ini
     * (tatap muka / telepon) bisa memastikan server tidak menyisipkan kunci palsu.
     */
    fun safetyNumber(userA: String, keysA: List<ByteArray>, userB: String, keysB: List<ByteArray>): String {
        fun side(userId: String, keys: List<ByteArray>): ByteArray {
            val md = MessageDigest.getInstance("SHA-256")
            md.update("lnc-safety-v1|$userId".toByteArray(Charsets.UTF_8))
            keys.map { b64(it) }.sorted().forEach { md.update(it.toByteArray(Charsets.UTF_8)) }
            return md.digest()
        }
        val parts = listOf(side(userA, keysA), side(userB, keysB)).sortedBy { b64(it) }
        val md = MessageDigest.getInstance("SHA-512")
        parts.forEach { md.update(it) }
        val digest = md.digest()
        return (0 until 12).joinToString(" ") { i ->
            var v = 0L
            for (j in 0 until 5) v = (v shl 8) or (digest[i * 5 + j].toLong() and 0xFF)
            (v % 100_000L).toString().padStart(5, '0')
        }
    }
}
