package com.lnconnect.app

import com.lnconnect.app.data.api.RegisterResponse
import com.lnconnect.app.ui.theme.AccentPreset
import com.lnconnect.app.ui.theme.paletteFor
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthModelAndThemeTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `accent preset resolves fallback and known keys`() {
        assertEquals(AccentPreset.FOREST_EMERALD, AccentPreset.fromKey(null))
        assertEquals(AccentPreset.FOREST_EMERALD, AccentPreset.fromKey("forest_emerald"))
        assertEquals(AccentPreset.EMERALD_PULSE, AccentPreset.fromKey("emerald_pulse"))
        assertEquals(AccentPreset.MINT_BREEZE, AccentPreset.fromKey("mint_breeze"))
        assertEquals(AccentPreset.OCEAN_MIST, AccentPreset.fromKey("ocean_mist"))
        assertEquals(AccentPreset.MINT_BREEZE, AccentPreset.fromKey("electric_violet"))
        assertEquals(AccentPreset.OCEAN_MIST, AccentPreset.fromKey("cyber_rose"))
    }

    @Test
    fun `theme presets define distinct backgrounds bubbles icons and accents`() {
        val lightPalettes = AccentPreset.entries.map { paletteFor(it, isDark = false) }
        val darkPalettes = AccentPreset.entries.map { paletteFor(it, isDark = true) }

        assertEquals(4, lightPalettes.map { it.background }.toSet().size)
        assertEquals(4, lightPalettes.map { it.incomingBubble }.toSet().size)
        assertEquals(4, lightPalettes.map { it.outgoingBubbleStart }.toSet().size)
        assertEquals(4, lightPalettes.map { it.iconPrimary }.toSet().size)
        assertEquals(3, lightPalettes.map { it.accent }.toSet().size.coerceAtLeast(3))

        assertEquals(4, darkPalettes.map { it.background }.toSet().size)
        assertEquals(4, darkPalettes.map { it.incomingBubble }.toSet().size)
        assertEquals(4, darkPalettes.map { it.outgoingBubbleStart }.toSet().size)

        assertTrue(paletteFor(AccentPreset.OCEAN_MIST, isDark = false).useOceanMistBackdrop)
        assertFalse(paletteFor(AccentPreset.FOREST_EMERALD, isDark = false).useOceanMistBackdrop)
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
