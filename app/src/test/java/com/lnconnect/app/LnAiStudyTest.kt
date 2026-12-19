package com.lnconnect.app

import com.lnconnect.app.data.media.PdfTools
import com.lnconnect.app.ui.screens.ai.LnAiRich
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LnAiStudyTest {
    private val fence = "`".repeat(3)

    @Test
    fun parse_splitsTextAndWidget() {
        val answer = "Halo\n\n${fence}ln-widget\n<div>x</div>\n$fence\n\nPenutup"
        val parts = LnAiRich.parse(answer)
        assertEquals(3, parts.size)
        assertTrue(parts[0] is LnAiRich.Part.Text)
        val widget = parts[1] as LnAiRich.Part.Widget
        assertEquals("<div>x</div>", widget.html)
        assertTrue(widget.complete)
        assertEquals("Halo\n\nPenutup", LnAiRich.plainText(answer))
    }

    @Test
    fun parse_marksTruncatedWidgetAsIncomplete() {
        val parts = LnAiRich.parse("Awal\n${fence}ln-widget\n<div>terpotong")
        val widget = parts.last() as LnAiRich.Part.Widget
        assertFalse(widget.complete)
    }

    @Test
    fun parse_plainAnswerStaysSingleText() {
        val parts = LnAiRich.parse("Jawaban biasa tanpa animasi.")
        assertEquals(1, parts.size)
    }

    @Test
    fun keywords_prefersQuotedTerm() {
        val k = PdfTools.studyKeywords("jelaskan dari pdf bagian “Hidrokel” ya, tambahkan animasi")
        assertEquals(setOf("hidrokel"), k.keys)
    }

    @Test
    fun selectRelevant_picksChunkAboutTopic() {
        val filler = (1..40).joinToString("\n\n") { "Paragraf umum nomor $it tentang topik lain. ".repeat(12) }
        val topic = "Hidrokel adalah penumpukan cairan serosa di tunika vaginalis. ".repeat(10)
        val text = filler + "\n\n" + topic + "\n\n" + filler
        val picked = PdfTools.selectRelevant(text, "jelaskan “hidrokel”", 6000)
        assertTrue(picked.length <= 6500)
        assertTrue(picked.contains("Hidrokel adalah penumpukan"))
    }

    @Test
    fun selectRelevant_shortTextReturnedAsIs() {
        assertEquals("pendek", PdfTools.selectRelevant("pendek", "apa saja"))
    }
}
