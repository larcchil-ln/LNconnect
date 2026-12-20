package com.lnconnect.app

import com.lnconnect.app.data.media.PdfTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfToolsTest {
    @Test
    fun reflow_joinsWrappedLinesIntoOneParagraph() {
        val raw = "Ini adalah kalimat panjang yang terpotong di tengah baris oleh PDF\nlalu dilanjutkan di baris berikutnya.\n\nParagraf kedua."
        val out = PdfTools.reflow(raw)
        assertEquals(
            "Ini adalah kalimat panjang yang terpotong di tengah baris oleh PDF lalu dilanjutkan di baris berikutnya.\n\nParagraf kedua.",
            out
        )
    }

    @Test
    fun reflow_keepsListItemsSeparate() {
        val out = PdfTools.reflow("Daftar belanja yang cukup panjang untuk dianggap satu baris penuh ya\n- apel\n- jeruk")
        assertEquals(3, out.split("\n\n").size)
    }

    @Test
    fun chunk_respectsSizeAndKeepsAllText() {
        val paragraph = "Kalimat contoh yang cukup panjang. ".repeat(40).trim()
        val text = List(8) { paragraph }.joinToString("\n\n")
        val chunks = PdfTools.chunk(text)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 3100 })
        assertEquals(text.replace(Regex("\\s+"), ""), chunks.joinToString("").replace(Regex("\\s+"), ""))
    }

    @Test
    fun titleFromMarkdown_usesFirstHeading() {
        assertEquals("Tips Tidur Nyenyak", PdfTools.titleFromMarkdown("Berikut dokumennya:\n\n# **Tips Tidur Nyenyak**\n\n- satu"))
    }

    @Test
    fun titleFromMarkdown_fallsBackToFirstSentence() {
        assertEquals("Minum air putih secukupnya", PdfTools.titleFromMarkdown("- Minum air putih secukupnya\n- Tidur teratur"))
    }

    @Test
    fun safeFileName_removesUnsafeCharacters() {
        assertEquals("Tips_ Tidur_", PdfTools.safeFileName("Tips/ Tidur?"))
    }
}
