package com.lnconnect.app.data.crypto

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Penyimpanan lokal untuk material E2EE:
 *  - kunci privat perangkat, dibungkus AES-GCM dengan kunci Android Keystore (tidak bisa diekspor),
 *  - "pin" kunci publik perangkat lain (trust-on-first-use) untuk mendeteksi kunci yang diganti,
 *  - kunci berkas media per media key.
 *
 * Semua dihapus saat logout (basis data pesan lokal juga dihapus saat itu).
 */
@Singleton
class E2eeKeyStore @Inject constructor(@ApplicationContext context: Context) {

    class StoredIdentity(val userId: String, val keys: E2eeCrypto.DeviceKeys)

    class MediaKey(val key: ByteArray, val mime: String)

    private val prefs: SharedPreferences = context.getSharedPreferences("lnconnect_e2ee", Context.MODE_PRIVATE)
    private val mediaPrefs: SharedPreferences = context.getSharedPreferences("lnconnect_e2ee_media", Context.MODE_PRIVATE)
    private val lock = Any()

    // ------------------------------------------------------------- identity

    fun loadIdentity(): StoredIdentity? = synchronized(lock) {
        val userId = prefs.getString(K_USER, null) ?: return null
        val deviceId = prefs.getString(K_DEVICE, null) ?: return null
        val pub = prefs.getString(K_PUB, null) ?: return null
        val wrapped = prefs.getString(K_PRIV, null) ?: return null
        val priv = runCatching { unwrap(E2eeCrypto.unb64(wrapped)) }.getOrNull() ?: return null
        val pubBytes = runCatching { E2eeCrypto.unb64(pub) }.getOrNull() ?: return null
        StoredIdentity(userId, E2eeCrypto.DeviceKeys(deviceId, priv, pubBytes))
    }

    fun saveIdentity(userId: String, keys: E2eeCrypto.DeviceKeys) = synchronized(lock) {
        prefs.edit()
            .putString(K_USER, userId)
            .putString(K_DEVICE, keys.deviceId)
            .putString(K_PUB, E2eeCrypto.b64(keys.publicKey))
            .putString(K_PRIV, E2eeCrypto.b64(wrap(keys.privateKey)))
            .remove(K_REGISTERED_SESSION)
            .commit()
        Unit
    }

    /** Kunci lama hasil pemulihan; hanya untuk membuka pesan lama. */
    fun loadOldKeys(): List<E2eeCrypto.DeviceKeys> = synchronized(lock) {
        prefs.getStringSet(K_OLD, emptySet()).orEmpty().mapNotNull { line ->
            runCatching {
                val (id, priv, pub) = line.split("|")
                E2eeCrypto.DeviceKeys(id, unwrap(E2eeCrypto.unb64(priv)), E2eeCrypto.unb64(pub))
            }.getOrNull()
        }
    }

    fun addOldKeys(keys: List<E2eeCrypto.DeviceKeys>) = synchronized(lock) {
        val known = loadOldKeys().map { it.deviceId }.toSet()
        val added = keys.filter { it.deviceId !in known }.map {
            "${it.deviceId}|${E2eeCrypto.b64(wrap(it.privateKey))}|${E2eeCrypto.b64(it.publicKey)}"
        }
        prefs.edit().putStringSet(K_OLD, prefs.getStringSet(K_OLD, emptySet()).orEmpty() + added).commit()
        Unit
    }

    fun registeredSessionId(): String? = prefs.getString(K_REGISTERED_SESSION, null)

    fun setRegisteredSessionId(sessionId: String?) {
        prefs.edit().apply {
            if (sessionId == null) remove(K_REGISTERED_SESSION) else putString(K_REGISTERED_SESSION, sessionId)
        }.apply()
    }

    // ----------------------------------------------------------------- pins

    /**
     * Trust-on-first-use. true bila kunci cocok dengan pin atau baru saja dipin;
     * false bila device id yang sama sebelumnya memakai kunci publik berbeda.
     */
    fun checkOrPin(userId: String, deviceId: String, publicKeyB64: String): Boolean = synchronized(lock) {
        val key = "pin:$userId:$deviceId"
        val existing = prefs.getString(key, null)
        if (existing == null) {
            prefs.edit().putString(key, publicKeyB64).apply()
            true
        } else {
            existing == publicKeyB64
        }
    }

    /** Semua kunci publik perangkat yang pernah dipin untuk seorang pengguna (untuk angka keamanan). */
    fun pinnedKeys(userId: String): List<ByteArray> = synchronized(lock) {
        val prefix = "pin:$userId:"
        prefs.all.filterKeys { it.startsWith(prefix) }.values
            .mapNotNull { (it as? String)?.let { s -> runCatching { E2eeCrypto.unb64(s) }.getOrNull() } }
    }

    // ---------------------------------------------------------------- media

    fun putMediaKey(mediaKey: String, key: ByteArray, mime: String) {
        mediaPrefs.edit().putString(mediaKey, E2eeCrypto.b64(key) + "|" + mime).apply()
    }

    fun getMediaKey(mediaKey: String): MediaKey? {
        val raw = mediaPrefs.getString(mediaKey, null) ?: return null
        val idx = raw.indexOf('|')
        if (idx <= 0) return null
        val key = runCatching { E2eeCrypto.unb64(raw.substring(0, idx)) }.getOrNull() ?: return null
        return MediaKey(key, raw.substring(idx + 1))
    }

    // ---------------------------------------------------------- forwarded set

    fun markForwarded(clientId: String) = synchronized(lock) {
        prefs.edit().putStringSet(K_FORWARDED, (forwardedSet() + clientId)).apply()
    }

    fun isForwarded(clientId: String): Boolean = synchronized(lock) { forwardedSet().contains(clientId) }

    fun clearForwarded(clientId: String) = synchronized(lock) {
        prefs.edit().putStringSet(K_FORWARDED, (forwardedSet() - clientId)).apply()
    }

    private fun forwardedSet(): Set<String> = prefs.getStringSet(K_FORWARDED, emptySet()) ?: emptySet()

    // ---------------------------------------------------------------- wipe

    fun wipe() = synchronized(lock) {
        prefs.edit().clear().commit()
        mediaPrefs.edit().clear().commit()
        Unit
    }

    // ------------------------------------------------------------- keystore

    private fun wrappingKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun unwrap(blob: ByteArray): ByteArray {
        val iv = blob.copyOfRange(0, GCM_IV_BYTES)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(blob, GCM_IV_BYTES, blob.size - GCM_IV_BYTES)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "lnconnect_e2ee_wrap_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
        const val K_OLD = "old_keys"
        const val K_USER = "user_id"
        const val K_DEVICE = "device_id"
        const val K_PUB = "pub"
        const val K_PRIV = "priv_wrapped"
        const val K_REGISTERED_SESSION = "registered_session"
        const val K_FORWARDED = "forwarded_pending"
    }
}
