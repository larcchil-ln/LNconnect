package com.lnconnect.app

import com.lnconnect.app.data.local.PreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesUrlNormalizationTest {

    @Test
    fun `normalizeBaseUrl adds https and trims trailing slash`() {
        assertEquals(
            "https://lnconnect-api.example.workers.dev",
            PreferencesStore.normalizeBaseUrl("  lnconnect-api.example.workers.dev/  ")
        )
        assertEquals(
            "https://lnconnect-api.example.workers.dev",
            PreferencesStore.normalizeBaseUrl("https://lnconnect-api.example.workers.dev///")
        )
        assertEquals("", PreferencesStore.normalizeBaseUrl("   "))
    }
}
