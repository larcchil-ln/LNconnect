package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.LnAiRich
import com.lnconnect.app.ui.screens.ai.LnInfoCardParser
import com.lnconnect.app.ui.screens.ai.lnAiStreamingDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LnAiInfoCardTest {
    private val fence = "```"

    @Test fun explainCard_parses() {
        val card = LnInfoCardParser.parse(
            """{"type":"explain","emoji":"🫀","title":"Jantung","tabs":[{"label":"Bahasa bayi","emoji":"👶","text":"Pompa kecil"},{"label":"Anak koas","text":"4 ruang"}]}"""
        )
        assertNotNull(card)
        assertEquals("explain", card!!.type)
        assertEquals(2, card.tabs.size)
    }

    @Test fun movieCard_ignoresUnknownKeysAndBlankItems() {
        val card = LnInfoCardParser.parse(
            """{"type":"MOVIE","foo":1,"items":[{"title":"A","meta":"Drama","text":"bagus"},{"title":"","text":""}]}"""
        )
        assertNotNull(card)
        assertEquals("movie", card!!.type)
        assertEquals(1, card.items.size)
    }

    @Test fun invalidOrUnknown_returnsNull() {
        assertNull(LnInfoCardParser.parse("bukan json"))
        assertNull(LnInfoCardParser.parse("""{"type":"hologram","items":[{"title":"x"}]}"""))
        assertNull(LnInfoCardParser.parse("""{"type":"steps","items":[]}"""))
        assertNull(LnInfoCardParser.parse("""{"type":"explain","tabs":[{"label":"x","text":" "}]}"""))
    }

    @Test fun richParse_splitsCardsFromText() {
        val answer = "Ini dia\n\n${fence}ln-card\n{\"type\":\"steps\",\"items\":[{\"title\":\"A\",\"text\":\"b\"}]}\n$fence\n\nSelesai"
        val parts = LnAiRich.parse(answer)
        assertEquals(3, parts.size)
        val card = parts[1] as LnAiRich.Part.Card
        assertTrue(card.complete)
        assertEquals("Ini dia\n\nSelesai", LnAiRich.plainText(answer))
    }

    @Test fun richParse_unfinishedCardIsIncomplete() {
        val parts = LnAiRich.parse("Awal\n${fence}ln-card\n{\"type\":\"movie\",\"items\":[")
        assertFalse((parts.last() as LnAiRich.Part.Card).complete)
    }

    @Test fun streamingDisplay_hidesCardJson() {
        val shown = lnAiStreamingDisplay("Lihat\n${fence}ln-card\n{\"type\":\"facts\"")
        assertFalse(shown.contains("{\"type\""))
        assertTrue(shown.contains("Menyiapkan kartu"))
    }

    @Test fun parse_stripsLeadingNumberFromStepTitles() {
        val card = LnInfoCardParser.parse("""{"type":"steps","items":[{"title":"1. Tentukan tujuan","text":"a"},{"title":"2) Kenali diri","text":"b"},{"title":"Langkah 3: Bangun kebiasaan","text":"c"}]}""")!!
        assertEquals(listOf("Tentukan tujuan", "Kenali diri", "Bangun kebiasaan"), card.items.map { it.title })
    }
}
