package com.lnconnect.app

import com.lnconnect.app.ui.screens.ai.idCardinal
import com.lnconnect.app.ui.screens.ai.lnAiSpokenText
import org.junit.Assert.assertEquals
import org.junit.Test

class LnAiSpokenTextTest {
    private fun say(s: String) = lnAiSpokenText(s, "id-ID")

    @Test
    fun cardinalNumbersUseIndonesianRules() {
        assertEquals("nol", idCardinal(0))
        assertEquals("sebelas", idCardinal(11))
        assertEquals("seratus", idCardinal(100))
        assertEquals("seribu", idCardinal(1_000))
        assertEquals("seribu lima ratus", idCardinal(1_500))
        assertEquals("dua ratus tiga puluh", idCardinal(230))
        assertEquals("dua ribu dua puluh enam", idCardinal(2026))
        assertEquals("satu juta dua ratus lima puluh ribu", idCardinal(1_250_000))
    }

    @Test
    fun priceAndDateFromTheScreenshotAreSpelledOut() {
        assertEquals(
            "sekitar dua ratus tiga puluh ribuan. Sabtu, sembilan belas Desember dua ribu dua puluh enam.",
            say("sekitar 230 ribuan. Sabtu, 19 Des 2026.")
        )
    }

    @Test
    fun currencyPercentAndUnits() {
        assertEquals("lima belas ribu rupiah", say("Rp15.000"))
        assertEquals("dua koma lima juta rupiah", say("Rp 2,5 juta"))
        assertEquals("dua ratus tiga puluh ribu rupiah", say("Rp230rb"))
        assertEquals("lima puluh persen", say("50%"))
        assertEquals("dua puluh lima derajat Celsius", say("25°C"))
        assertEquals("dua belas kilometer per jam", say("12 km/jam"))
        assertEquals("lima belas ribu pengikut", say("15k pengikut"))
    }

    @Test
    fun timesDecimalsRangesAndPhones() {
        assertEquals("jam sembilan belas lewat tiga puluh menit WIB", say("jam 19.30 WIB"))
        assertEquals("delapan lewat lima menit", say("08:05"))
        assertEquals("tiga koma satu empat", say("3,14"))
        assertEquals("sepuluh sampai dua puluh orang", say("10-20 orang"))
        assertEquals("nol delapan satu dua tiga empat lima enam tujuh delapan sembilan nol", say("0812-3456-7890"))
        assertEquals("sembilan belas Desember dua ribu dua puluh enam", say("2026-12-19"))
    }

    @Test
    fun abbreviationsAreExpanded() {
        assertEquals("yang penting untuk kita, misalnya tidur cukup", say("yg penting utk kita, mis. tidur cukup"))
        assertEquals("Jalan Merdeka nomor lima, dan lain-lain.", say("Jl. Merdeka no. 5, dll."))
        assertEquals("dokter Sari", say("dr. Sari"))
    }

    @Test
    fun wordsWithDigitsAndOtherLanguagesAreLeftAlone() {
        assertEquals("A4 5G H2O v1.2.3", say("A4 5G H2O v1.2.3"))
        assertEquals("It costs 230 dollars", lnAiSpokenText("It costs 230 dollars", "en-US"))
    }
}
