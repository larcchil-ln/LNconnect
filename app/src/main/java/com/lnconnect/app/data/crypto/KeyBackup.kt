package com.lnconnect.app.data.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Mengunci daftar kunci perangkat dengan PIN sebelum dikirim ke server. */
object KeyBackup {
    private const val ITERATIONS = 600_000

    private fun cipher(mode: Int, pin: String, salt: ByteArray, iv: ByteArray, userId: String): Cipher {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(userId.toByteArray())
        }
    }

    fun seal(keys: List<E2eeCrypto.DeviceKeys>, pin: String, userId: String): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val plain = keys.joinToString("\n") {
            "${it.deviceId}|${E2eeCrypto.b64(it.privateKey)}|${E2eeCrypto.b64(it.publicKey)}"
        }
        val sealed = cipher(Cipher.ENCRYPT_MODE, pin, salt, iv, userId).doFinal(plain.toByteArray())
        return E2eeCrypto.b64(salt + iv + sealed)
    }

    /** Melempar exception bila PIN salah. */
    fun open(blob: String, pin: String, userId: String): List<E2eeCrypto.DeviceKeys> {
        val raw = E2eeCrypto.unb64(blob)
        val plain = cipher(Cipher.DECRYPT_MODE, pin, raw.copyOfRange(0, 16), raw.copyOfRange(16, 28), userId)
            .doFinal(raw, 28, raw.size - 28)
        return String(plain).lines().map {
            val (id, priv, pub) = it.split("|")
            E2eeCrypto.DeviceKeys(id, E2eeCrypto.unb64(priv), E2eeCrypto.unb64(pub))
        }
    }
}
