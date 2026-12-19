package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LnAiWakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LnAiWakeWordTest {
    @Test fun callOnly() {
        assertEquals("", LnAiWakeWordMatcher.match("Nana"))
        assertEquals("", LnAiWakeWordMatcher.match("halo nana"))
        assertEquals("", LnAiWakeWordMatcher.match("OK Nana!"))
    }

    @Test fun callWithCommand_keepsOriginalCasingAndPunctuation() {
        assertEquals("cuaca di Jakarta hari ini gimana?", LnAiWakeWordMatcher.match("Hey Nana, cuaca di Jakarta hari ini gimana?"))
        assertEquals("tolong setel timer", LnAiWakeWordMatcher.match("nana tolong setel timer"))
        assertEquals("jam berapa?", LnAiWakeWordMatcher.match("Na na, jam berapa?"))
    }

    @Test fun recognizerVariants() {
        assertEquals("", LnAiWakeWordMatcher.match("nanah"))
        assertEquals("apa kabar", LnAiWakeWordMatcher.match("hai nanaa apa kabar"))
    }

    @Test fun notAWakeWord() {
        assertNull(LnAiWakeWordMatcher.match("banana"))
        assertNull(LnAiWakeWordMatcher.match("nanas goreng enak"))
        assertNull(LnAiWakeWordMatcher.match("tadi nana bilang apa"))
        assertNull(LnAiWakeWordMatcher.match("cuaca hari ini"))
        assertNull(LnAiWakeWordMatcher.match(""))
    }
}
