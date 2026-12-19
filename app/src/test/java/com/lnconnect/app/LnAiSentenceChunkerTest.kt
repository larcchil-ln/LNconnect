package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LnAiSentenceChunker
import com.lnconnect.app.ui.screens.ai.lnAiSpeechText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LnAiSentenceChunkerTest {
    private fun feed(chunker: LnAiSentenceChunker, vararg parts: String): List<String> =
        parts.flatMap { chunker.push(it) }

    @Test
    fun firstSentenceIsEmittedAsSoonAsItIsComplete() {
        val c = LnAiSentenceChunker()
        val out = feed(c, "Halo, aku LN AI", ". Senang bisa ", "membantu kamu hari ini.")
        assertEquals(listOf("Halo, aku LN AI."), out)
        assertEquals(listOf("Senang bisa membantu kamu hari ini."), c.finish())
    }

    @Test
    fun decimalNumbersAreNotSplit() {
        val c = LnAiSentenceChunker()
        val out = feed(c, "Suhunya sekitar 3.", "5 derajat Celsius sekarang. ")
        assertEquals(listOf("Suhunya sekitar 3.5 derajat Celsius sekarang."), out)
    }

    @Test
    fun terminatorAtBufferEndWaitsForMoreText() {
        val c = LnAiSentenceChunker()
        assertTrue(feed(c, "Ini kalimat yang cukup panjang.").isEmpty())
        assertEquals(listOf("Ini kalimat yang cukup panjang."), c.finish())
    }

    @Test
    fun laterSentencesAreMergedUntilLongEnough() {
        val c = LnAiSentenceChunker()
        assertEquals(listOf("Baik, aku mengerti."), feed(c, "Baik, aku mengerti. "))
        // "Ya." terlalu pendek untuk berdiri sendiri, digabung dengan kalimat sesudahnya.
        val out = feed(c, "Ya. Sekarang kita mulai membahas rencana kegiatan akhir pekan ini. ")
        assertEquals(listOf("Ya. Sekarang kita mulai membahas rencana kegiatan akhir pekan ini."), out)
    }

    @Test
    fun finishFlushesRemainder() {
        val c = LnAiSentenceChunker()
        assertTrue(feed(c, "Tanpa tanda baca di akhir").isEmpty())
        assertEquals(listOf("Tanpa tanda baca di akhir"), c.finish())
        assertTrue(c.finish().isEmpty())
    }

    @Test
    fun veryLongTextWithoutPunctuationIsCutSoftly() {
        val c = LnAiSentenceChunker(firstMin = 16, nextMin = 48, hardMax = 100)
        val longText = "kata ".repeat(40)
        val out = c.push(longText)
        assertTrue(out.isNotEmpty())
        assertTrue(out.all { it.length <= 100 })
    }

    @Test
    fun speechTextDropsCodeLinksSourcesAndMarkdown() {
        val raw = "**Halo** 😊 lihat [situs ini](https://x.id) atau https://y.id\n```ln-widget\n<div/>\n```\nSumber: Open-Meteo"
        assertEquals("Halo lihat situs ini atau", lnAiSpeechText(raw))
    }
}
