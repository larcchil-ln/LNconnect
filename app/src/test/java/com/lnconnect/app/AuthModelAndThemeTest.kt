package com.lnconnect.app

import com.lnconnect.app.data.api.RegisterResponse
import com.lnconnect.app.ui.theme.AccentPreset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthModelAndThemeTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `accent preset resolves fallback and known keys`() {
        assertEquals(AccentPreset.ELECTRIC_VIOLET, AccentPreset.fromKey(null))
        assertEquals(AccentPreset.CYBER_ROSE, AccentPreset.fromKey("cyber_rose"))
        assertEquals(AccentPreset.EMERALD_PULSE, AccentPreset.fromKey("emerald_pulse"))
    }

    @Test
    fun `register response deserializes worker payload`() {
        val raw = """
            {
              "user": {
                "id": "u1",
                "username": "nabil",
                "display_name": "Nabil",
                "bio": "",
                "avatar_key": null,
                "created_at": 1700000000,
                "last_seen": 1700000000
              },
              "tokens": {
                "access_token": "acc.jwt.tok",
                "refresh_token": "ref.jwt.tok",
                "session_id": "s1",
                "expires_in": 900
              },
              "recovery_phrase": ["alam","aman","angin","awan","badai","baja","bakti","balai","bangun","barat","baru","batu"]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<RegisterResponse>(raw)
        assertEquals("nabil", parsed.user.username)
        assertEquals(12, parsed.recoveryPhrase.size)
        assertEquals(900L, parsed.tokens.expiresInSec)
    }
}
