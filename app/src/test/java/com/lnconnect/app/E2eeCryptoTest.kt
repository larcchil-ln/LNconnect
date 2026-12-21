package com.lnconnect.app

import com.lnconnect.app.data.crypto.E2eeCrypto
import com.lnconnect.app.data.crypto.E2eeCrypto.DeviceKeys
import com.lnconnect.app.data.crypto.E2eeCrypto.DevicePublicKey
import com.lnconnect.app.data.crypto.E2eeCrypto.Opened
import com.lnconnect.app.data.crypto.E2eeCrypto.Payload
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.SecureRandom

class E2eeCryptoTest {

    private val alice = E2eeCrypto.generateDeviceKeys()
    private val aliceTablet = E2eeCrypto.generateDeviceKeys()
    private val bob = E2eeCrypto.generateDeviceKeys()
    private val eve = E2eeCrypto.generateDeviceKeys()

    private fun pub(userId: String, k: DeviceKeys) = DevicePublicKey(userId, k.deviceId, k.publicKey)
    private val aad = E2eeCrypto.aad("chat-1", "msg-1", "alice")
    private val trustAll: (String, String) -> Boolean = { _, _ -> true }

    private fun encryptToAll(payload: Payload = Payload(b = "halo bob")) = E2eeCrypto.encrypt(
        payload, aad, alice,
        listOf(pub("alice", alice), pub("alice", aliceTablet), pub("bob", bob))
    )

    @Test
    fun everyRecipientDeviceCanOpen_includingSenderDevices() {
        val wire = encryptToAll()
        assertTrue(wire.startsWith(E2eeCrypto.PREFIX))
        for (me in listOf(alice, aliceTablet, bob)) {
            val opened = E2eeCrypto.open(wire, aad, me, trustAll)
            assertEquals("halo bob", (opened as Opened.Ok).payload.b)
        }
    }

    @Test
    fun ciphertextDoesNotContainPlaintext() {
        assertTrue(!encryptToAll(Payload(b = "rahasia-super-unik-123")).contains("rahasia-super-unik-123"))
    }

    @Test
    fun deviceThatIsNotARecipientCannotOpen() {
        assertEquals(Opened.NotForThisDevice, E2eeCrypto.open(encryptToAll(), aad, eve, trustAll))
    }

    @Test
    fun tamperedEnvelopeIsRejected() {
        val wire = encryptToAll()
        val idx = wire.indexOf("\"c\":\"") + 8
        val flipped = wire.substring(0, idx) + (if (wire[idx] == 'A') 'B' else 'A') + wire.substring(idx + 1)
        assertEquals(Opened.Invalid, E2eeCrypto.open(flipped, aad, bob, trustAll))
    }

    @Test
    fun ciphertextCannotBeReplayedIntoAnotherChatOrAsAnotherSender() {
        val wire = encryptToAll()
        val otherChat = E2eeCrypto.aad("chat-2", "msg-1", "alice")
        val otherSender = E2eeCrypto.aad("chat-1", "msg-1", "mallory")
        val otherMessage = E2eeCrypto.aad("chat-1", "msg-2", "alice")
        assertEquals(Opened.Invalid, E2eeCrypto.open(wire, otherChat, bob, trustAll))
        assertEquals(Opened.Invalid, E2eeCrypto.open(wire, otherSender, bob, trustAll))
        assertEquals(Opened.Invalid, E2eeCrypto.open(wire, otherMessage, bob, trustAll))
    }

    @Test
    fun memberCannotForgeMessageAsAnotherSender() {
        // Eve (anggota grup) mengaku sebagai perangkat Alice: memakai device id + kunci publik Alice,
        // tetapi hanya punya kunci privat Eve. Bob mem-pin kunci Alice yang asli, jadi harus gagal.
        val forgedSender = DeviceKeys(alice.deviceId, eve.privateKey, alice.publicKey)
        val forged = E2eeCrypto.encrypt(Payload(b = "transfer uang"), aad, forgedSender, listOf(pub("bob", bob)))
        val opened = E2eeCrypto.open(forged, aad, bob) { _, _ -> true }
        assertEquals(Opened.Invalid, opened)
    }

    @Test
    fun changedSenderKeyIsReportedWhenPinDoesNotMatch() {
        val wire = encryptToAll()
        val opened = E2eeCrypto.open(wire, aad, bob) { _, _ -> false }
        assertEquals(Opened.SenderKeyChanged, opened)
    }

    @Test
    fun payloadFieldsSurviveRoundTrip() {
        val fileKey = E2eeCrypto.b64(E2eeCrypto.newFileKey())
        val payload = Payload(b = "keterangan", m = "{\"mime\":\"image/jpeg\",\"size\":42}", f = fileKey, fw = true)
        val opened = E2eeCrypto.open(encryptToAll(payload), aad, bob, trustAll) as Opened.Ok
        assertEquals(payload, opened.payload)
        assertEquals(alice.deviceId, opened.senderDeviceId)
    }

    @Test
    fun eachEncryptionUsesFreshKeys() {
        assertNotEquals(encryptToAll(), encryptToAll())
    }

    @Test
    fun lowOrderPublicKeyIsRejected() {
        val zeroKey = DevicePublicKey("bob", "dev", ByteArray(32))
        try {
            E2eeCrypto.encrypt(Payload(b = "x"), aad, alice, listOf(zeroKey))
            fail("Kunci berorde rendah harus ditolak")
        } catch (_: Exception) {
            // diharapkan
        }
    }

    @Test
    fun fileEncryptionRoundTripsAcrossSegments() {
        val key = E2eeCrypto.newFileKey()
        val plain = File.createTempFile("e2ee-plain", ".bin").apply { deleteOnExit() }
        val enc = File.createTempFile("e2ee-enc", ".bin").apply { deleteOnExit() }
        val out = File.createTempFile("e2ee-out", ".bin").apply { deleteOnExit() }
        plain.writeBytes(ByteArray(2_500_000).also { SecureRandom().nextBytes(it) }) // > 2 segmen 1 MiB

        E2eeCrypto.encryptFile(plain, enc, key)
        assertTrue(enc.length() > plain.length())
        E2eeCrypto.decryptFile(enc, out, key)
        assertArrayEquals(plain.readBytes(), out.readBytes())
    }

    @Test
    fun fileDecryptionFailsWithWrongKeyOrTamperedData() {
        val key = E2eeCrypto.newFileKey()
        val plain = File.createTempFile("e2ee-plain", ".bin").apply { deleteOnExit(); writeBytes(ByteArray(10_000) { it.toByte() }) }
        val enc = File.createTempFile("e2ee-enc", ".bin").apply { deleteOnExit() }
        val out = File.createTempFile("e2ee-out", ".bin").apply { deleteOnExit() }
        E2eeCrypto.encryptFile(plain, enc, key)

        try {
            E2eeCrypto.decryptFile(enc, out, E2eeCrypto.newFileKey())
            fail("Kunci salah harus gagal")
        } catch (_: Exception) {
        }

        val bytes = enc.readBytes()
        bytes[bytes.size - 5] = (bytes[bytes.size - 5].toInt() xor 0x01).toByte()
        enc.writeBytes(bytes)
        try {
            E2eeCrypto.decryptFile(enc, out, key)
            fail("Data yang diubah harus gagal")
        } catch (_: Exception) {
        }
    }

    @Test
    fun safetyNumberIsSymmetricAndWellFormed() {
        val a = E2eeCrypto.safetyNumber("alice", listOf(alice.publicKey, aliceTablet.publicKey), "bob", listOf(bob.publicKey))
        val b = E2eeCrypto.safetyNumber("bob", listOf(bob.publicKey), "alice", listOf(aliceTablet.publicKey, alice.publicKey))
        assertEquals(a, b)
        assertTrue(Regex("(\\d{5} ){11}\\d{5}").matches(a))
        val different = E2eeCrypto.safetyNumber("alice", listOf(alice.publicKey), "bob", listOf(eve.publicKey))
        assertNotEquals(a, different)
    }
}
