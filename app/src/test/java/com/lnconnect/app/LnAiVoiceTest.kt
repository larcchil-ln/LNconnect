package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LnAiVoice
import org.junit.Assert.assertEquals
import org.junit.Test

class LnAiVoiceTest {
    @Test
    fun clean_removesMarkdownAndEmoji() {
        assertEquals("Halo kamu Ini penting", LnAiVoice.clean("**Halo** kamu 😊\n# Ini `penting`"))
    }
}
