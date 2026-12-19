package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LnAiWakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LnAiWakeWordTest {
    @Test fun callOnly() {
        assertEquals("", LnAiWakeWordMatcher.match("Leo"))
        assertEquals("", LnAiWakeWordMatcher.match("halo leo"))
        assertEquals("", LnAiWakeWordMatcher.match("OK Leo!"))
    }

    @Test fun callWithCommand_keepsOriginalCasingAndPunctuation() {
        assertEquals("cuaca di Jakarta hari ini gimana?", LnAiWakeWordMatcher.match("Hey Leo, cuaca di Jakarta hari ini gimana?"))
        assertEquals("tolong setel timer", LnAiWakeWordMatcher.match("leo tolong setel timer"))
        assertEquals("jam berapa?", LnAiWakeWordMatcher.match("Le o, jam berapa?"))
    }

    @Test fun recognizerVariants() {
        assertEquals("", LnAiWakeWordMatcher.match("leoh"))
        assertEquals("apa kabar", LnAiWakeWordMatcher.match("hai leooo apa kabar"))
    }

    @Test fun notAWakeWord() {
        assertNull(LnAiWakeWordMatcher.match("galeo"))
        assertNull(LnAiWakeWordMatcher.match("leon goreng enak"))
        assertNull(LnAiWakeWordMatcher.match("tadi leo bilang apa"))
        assertNull(LnAiWakeWordMatcher.match("cuaca hari ini"))
        assertNull(LnAiWakeWordMatcher.match(""))
    }
}
