package com.lnconnect.app

import com.lnconnect.app.data.api.ActiveSessionsResponse
import com.lnconnect.app.data.api.BlockedUsersResponse
import com.lnconnect.app.data.api.PrivacySettingsDto
import com.lnconnect.app.data.api.PushRegisterRequest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Fase6SettingsPushTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun privacySettingsRoundTrip() {
        val raw = """{"last_seen":"nobody","read_receipts":false,"calls":"everyone"}"""
        val decoded = json.decodeFromString<PrivacySettingsDto>(raw)
        assertEquals("nobody", decoded.lastSeen)
        assertFalse(decoded.readReceipts)
        assertEquals("everyone", decoded.calls)
    }

    @Test
    fun activeSessionsParsesIsCurrentFlag() {
        val raw = """
            {
              "sessions": [
                {"id":"s1","device":"Pixel 8","created_at":1700000000,"expires_at":1702592000,"is_current":true},
                {"id":"s2","device":"Galaxy S24","created_at":1699900000,"expires_at":1702492000,"is_current":false}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<ActiveSessionsResponse>(raw)
        assertEquals(2, parsed.sessions.size)
        assertTrue(parsed.sessions[0].isCurrent)
        assertFalse(parsed.sessions[1].isCurrent)
        assertEquals("Galaxy S24", parsed.sessions[1].device)
    }

    @Test
    fun blockedUsersParsesList() {
        val raw = """
            {
              "blocked_users": [
                {"id":"u9","username":"spammer","display_name":"Akun Spam","bio":"","avatar_key":null,"last_seen":0}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<BlockedUsersResponse>(raw)
        assertEquals(1, parsed.blockedUsers.size)
        assertEquals("spammer", parsed.blockedUsers[0].username)
    }

    @Test
    fun pushRegisterSerializesDefaults() {
        val encoded = json.encodeToString(PushRegisterRequest(token = "fcm_token_example_123456"))
        assertTrue(encoded.contains("\"platform\":\"android\""))
        assertTrue(encoded.contains("fcm_token_example_123456"))
    }
}
