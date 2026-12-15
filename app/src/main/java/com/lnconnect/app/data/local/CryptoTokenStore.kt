package com.lnconnect.app.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.secureSessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lnconnect_secure_session"
)

@Serializable
data class StoredSessionTokens(
    val accessToken: String,
    val refreshToken: String,
    val sessionId: String,
    val userId: String,
    val expiresAtSec: Long
)

@Singleton
class CryptoTokenStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val mutex = Mutex()
    private val encryptedBlobKey = stringPreferencesKey("encrypted_session_blob")

    @Volatile
    private var cachedTokens: StoredSessionTokens? = null

    suspend fun saveTokens(tokens: StoredSessionTokens) {
        mutex.withLock {
            val serialized = json.encodeToString(tokens)
            val encrypted = encrypt(serialized.toByteArray(Charsets.UTF_8))
            context.secureSessionDataStore.edit { prefs ->
                prefs[encryptedBlobKey] = encrypted
            }
            cachedTokens = tokens
        }
    }

    suspend fun getTokens(): StoredSessionTokens? {
        cachedTokens?.let { return it }
        return mutex.withLock {
            cachedTokens?.let { return@withLock it }
            val blob = context.secureSessionDataStore.data.first()[encryptedBlobKey] ?: return@withLock null
            val decrypted = runCatching {
                val bytes = decrypt(blob)
                json.decodeFromString<StoredSessionTokens>(bytes.toString(Charsets.UTF_8))
            }.getOrNull()
            if (decrypted == null) {
                context.secureSessionDataStore.edit { it.remove(encryptedBlobKey) }
            }
            cachedTokens = decrypted
            decrypted
        }
    }

    fun getAccessTokenFast(): String? = cachedTokens?.accessToken

    suspend fun clear() {
        mutex.withLock {
            cachedTokens = null
            context.secureSessionDataStore.edit { it.remove(encryptedBlobKey) }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainBytes: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        val packed = ByteBuffer.allocate(4 + iv.size + cipherText.size)
            .putInt(iv.size)
            .put(iv)
            .put(cipherText)
            .array()
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): ByteArray {
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(packed)
        val ivLength = buffer.int
        require(ivLength in 12..16) { "Invalid IV length" }
        val iv = ByteArray(ivLength)
        buffer.get(iv)
        val cipherText = ByteArray(buffer.remaining())
        buffer.get(cipherText)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "lnconnect_token_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
