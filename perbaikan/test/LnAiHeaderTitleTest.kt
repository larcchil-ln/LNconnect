package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LN_AI_DEFAULT_SUBTITLE
import com.lnconnect.app.ui.screens.ai.lnAiHeaderTitle
import org.junit.Assert.assertEquals
import org.junit.Test

class LnAiHeaderTitleTest {
    @Test
    fun noPrompt_usesDefaultSubtitle() {
        assertEquals(LN_AI_DEFAULT_SUBTITLE, lnAiHeaderTitle(null))
        assertEquals(LN_AI_DEFAULT_SUBTITLE, lnAiHeaderTitle("   "))
    }

    @Test
    fun longPrompt_isCutToFirstWords() {
        val prompt = "Coba jelaskan atom itu seperti apa dengan bahasa yang mudah di pahami dan tolong di animasikan"
        assertEquals("Coba jelaskan atom itu seperti apa…", lnAiHeaderTitle(prompt))
    }

    @Test
    fun shortPrompt_kept_withoutTrailingPunctuation() {
        assertEquals("Apa itu atom", lnAiHeaderTitle("Apa itu atom?"))
    }

    @Test
    fun onlyFirstSentence_isUsed() {
        assertEquals("Jelaskan atom…", lnAiHeaderTitle("Jelaskan atom. Pakai bahasa bayi ya."))
    }

    @Test
    fun studyPrefix_isIgnored() {
        assertEquals("Ringkas bab dua", lnAiHeaderTitle("📄 buku.pdf\nRingkas bab dua"))
    }
}
