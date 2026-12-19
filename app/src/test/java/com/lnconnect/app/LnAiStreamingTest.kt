package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.lnAiStreamingDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LnAiStreamingTest {
    private val fence = "`".repeat(3)

    @Test
    fun streamingDisplay_plainTextUnchanged() {
        assertEquals("Halo **dunia**", lnAiStreamingDisplay("Halo **dunia**"))
    }

    @Test
    fun streamingDisplay_hidesUnfinishedWidgetCode() {
        val shown = lnAiStreamingDisplay("Lihat ini\n\n${fence}ln-widget\n<div><script>var a=")
        assertTrue(shown.startsWith("Lihat ini"))
        assertFalse(shown.contains("<script>"))
        assertTrue(shown.contains("Menyiapkan animasi"))
    }

    @Test
    fun streamingDisplay_hidesFinishedWidgetCodeToo() {
        val shown = lnAiStreamingDisplay("A\n${fence}ln-widget\n<div>x</div>\n$fence\nB")
        assertFalse(shown.contains("<div>"))
        assertTrue(shown.contains("A") && shown.contains("B"))
    }
}
