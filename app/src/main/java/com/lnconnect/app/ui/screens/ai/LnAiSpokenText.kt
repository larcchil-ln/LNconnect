package com.lnconnect.app.ui.screens.ai

/**
 * Mengubah teks jawaban menjadi teks yang enak DIUCAPKAN (bukan untuk ditampilkan): angka, uang, persen,
 * tanggal, jam, satuan, dan singkatan ditulis sebagai kata. Hanya berlaku untuk bahasa Indonesia/Melayu;
 * bahasa lain dikembalikan apa adanya karena mesin suaranya sudah membaca angka dengan benar.
 */
fun lnAiSpokenText(text: String, languageTag: String = "id-ID"): String {
    val lang = languageTag.substringBefore('-').lowercase()
    if (lang != "id" && lang != "ms") return text
    var s = text
    s = ISO_DATE.replace(s) { m -> dateWords(m.groupValues[3], m.groupValues[2], m.groupValues[1]) ?: m.value }
    s = SLASH_DATE.replace(s) { m -> dateWords(m.groupValues[1], m.groupValues[2], m.groupValues[3]) ?: m.value }
    s = MONTH_AFTER_NUMBER.replace(s) { m -> " " + MONTHS_SHORT.getValue(m.groupValues[1].lowercase().trimEnd('.')) }
    s = PHONE.replace(s) { m ->
        if (m.value.count { it.isDigit() } >= 9) digitsWords(m.value.filter { it.isDigit() }, plus = m.value.startsWith("+")) else m.value
    }
    s = TIME_PREFIXED.replace(s) { m -> timeWords(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
    s = TIME_COLON.replace(s) { m -> timeWords(null, m.groupValues[1], m.groupValues[2]) }
    s = CURRENCY_RP.replace(s) { m ->
        val unit = m.groupValues[2].lowercase().takeIf { it.isNotEmpty() }?.let { MAGNITUDES[it] }
        numberWords(m.groupValues[1]) + (unit?.let { " $it" } ?: "") + " rupiah"
    }
    s = CURRENCY_USD.replace(s) { m -> numberWords(m.groupValues[1]) + " dolar" }
    s = PERCENT.replace(s) { m -> numberWords(m.groupValues[1]) + " persen" }
    s = DEGREE_UNIT.replace(s) { m ->
        numberWords(m.groupValues[1]) + " derajat " + if (m.groupValues[2].equals("F", true)) "Fahrenheit" else "Celsius"
    }
    s = DEGREE.replace(s) { m -> numberWords(m.groupValues[1]) + " derajat" }
    s = UNIT_AFTER_NUMBER.replace(s) { m -> numberWords(m.groupValues[1]) + " " + UNITS.getValue(m.groupValues[2].lowercase()) }
    s = SINGLE_LETTER_UNIT.replace(s) { m -> numberWords(m.groupValues[1]) + " " + SINGLE_UNITS.getValue(m.groupValues[2]) }
    s = THOUSAND_K.replace(s) { m -> numberWords(m.groupValues[1]) + " ribu" }
    s = ORDINAL.replace(s) { m -> "ke " + numberWords(m.groupValues[1]) }
    s = RANGE.replace(s) { m -> m.groupValues[1] + " sampai " + m.groupValues[2] }
    s = NUMBER.replace(s) { m -> numberWords(m.value) }
    s = expandAbbreviations(s)
    s = s.replace("&", " dan ").replace('—', ',').replace('–', ' ')
    return s.replace(Regex("[ \\t]{2,}"), " ").replace(Regex("\\s+,"), ",").trim()
}

// ---------- Pola ----------
private const val NUM = "\\d+(?:[.,]\\d+)*"
private const val EDGE_BEFORE = "(?<![\\p{L}\\p{N}.,])"
private const val EDGE_AFTER = "(?![\\p{L}\\p{N}])"

private val ISO_DATE = Regex("(?<![\\d-])(\\d{4})-(\\d{1,2})-(\\d{1,2})(?![\\d-])")
private val SLASH_DATE = Regex("(?<![\\d/])(\\d{1,2})/(\\d{1,2})/(\\d{4})(?![\\d/])")
private val MONTH_AFTER_NUMBER = Regex(
    "(?<=\\d)\\s+(jan|feb|mar|apr|mei|jun|jul|agu|agt|ags|agust|sep|sept|okt|nov|des)(?:\\.(?=\\s+[\\p{Ll}\\p{N}]))?(?![\\p{L}\\p{N}])",
    RegexOption.IGNORE_CASE
)
private val PHONE = Regex("(?<![\\p{L}\\p{N}.,])(?:\\+62|0)\\d[\\d -]{6,14}\\d$EDGE_AFTER")
private val TIME_PREFIXED = Regex("\\b(pukul|jam)\\s*(\\d{1,2})[.:](\\d{2})(?!\\d)", RegexOption.IGNORE_CASE)
private val TIME_COLON = Regex("(?<![\\d:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\d:])")
private val CURRENCY_RP = Regex(
    "\\bRp\\.?\\s?($NUM)(?:\\s?(rb|ribu|k|jt|juta|miliar|milyar|triliun))?$EDGE_AFTER",
    RegexOption.IGNORE_CASE
)
private val CURRENCY_USD = Regex("(?:\\$\\s?|\\bUSD\\s?)($NUM)$EDGE_AFTER")
private val PERCENT = Regex("($NUM)\\s?%")
private val DEGREE_UNIT = Regex("($NUM)\\s?°\\s?([CF])$EDGE_AFTER", RegexOption.IGNORE_CASE)
private val DEGREE = Regex("($NUM)\\s?°")
private val UNIT_AFTER_NUMBER = Regex(
    "$EDGE_BEFORE($NUM)\\s?(km/jam|km/h|kmh|kg|km|cm|mm|ml|gr|mg|gb|mb|kb|tb|mah|kwh|kw|khz|mhz|ghz|hz|rpm|jt|rb)$EDGE_AFTER",
    RegexOption.IGNORE_CASE
)
private val SINGLE_LETTER_UNIT = Regex("$EDGE_BEFORE($NUM)([mglWV])$EDGE_AFTER")
private val THOUSAND_K = Regex("$EDGE_BEFORE(\\d+(?:[.,]\\d+)?)\\s?[kK]$EDGE_AFTER")
private val ORDINAL = Regex("\\b[kK]e-(\\d+)\\b")
private val RANGE = Regex("(?<![\\d-])(\\d{1,4})\\s?[–-]\\s?(\\d{1,4})(?![\\d-])")
private val NUMBER = Regex("$EDGE_BEFORE$NUM(?![\\p{L}])")

private val MONTHS_SHORT = mapOf(
    "jan" to "Januari", "feb" to "Februari", "mar" to "Maret", "apr" to "April", "mei" to "Mei", "jun" to "Juni",
    "jul" to "Juli", "agu" to "Agustus", "agt" to "Agustus", "ags" to "Agustus", "agust" to "Agustus",
    "sep" to "September", "sept" to "September", "okt" to "Oktober", "nov" to "November", "des" to "Desember"
)
private val MONTHS_FULL = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember"
)
private val MAGNITUDES = mapOf(
    "rb" to "ribu", "ribu" to "ribu", "k" to "ribu", "jt" to "juta", "juta" to "juta",
    "miliar" to "miliar", "milyar" to "miliar", "triliun" to "triliun"
)
private val UNITS = mapOf(
    "km/jam" to "kilometer per jam", "km/h" to "kilometer per jam", "kmh" to "kilometer per jam",
    "kg" to "kilogram", "km" to "kilometer", "cm" to "sentimeter", "mm" to "milimeter", "ml" to "mililiter",
    "gr" to "gram", "mg" to "miligram", "gb" to "gigabyte", "mb" to "megabyte", "kb" to "kilobyte", "tb" to "terabyte",
    "mah" to "miliamper jam", "kwh" to "kilowatt jam", "kw" to "kilowatt", "khz" to "kilohertz", "mhz" to "megahertz",
    "ghz" to "gigahertz", "hz" to "hertz", "rpm" to "rotasi per menit", "jt" to "juta", "rb" to "ribu"
)
private val SINGLE_UNITS = mapOf("m" to "meter", "g" to "gram", "l" to "liter", "W" to "watt", "V" to "volt")

// ---------- Angka ----------
private val ONES = arrayOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan")

/** Bilangan bulat 0..999 triliun dalam kata Indonesia ("seratus", "seribu", "dua belas", ...). */
internal fun idCardinal(n: Long): String {
    if (n == 0L) return ONES[0]
    fun rest(r: Long) = if (r > 0) " " + idCardinal(r) else ""
    return when {
        n < 10 -> ONES[n.toInt()]
        n == 10L -> "sepuluh"
        n == 11L -> "sebelas"
        n < 20 -> ONES[(n - 10).toInt()] + " belas"
        n < 100 -> ONES[(n / 10).toInt()] + " puluh" + rest(n % 10)
        n < 200 -> "seratus" + rest(n - 100)
        n < 1_000 -> ONES[(n / 100).toInt()] + " ratus" + rest(n % 100)
        n < 2_000 -> "seribu" + rest(n - 1_000)
        n < 1_000_000 -> idCardinal(n / 1_000) + " ribu" + rest(n % 1_000)
        n < 1_000_000_000 -> idCardinal(n / 1_000_000) + " juta" + rest(n % 1_000_000)
        n < 1_000_000_000_000 -> idCardinal(n / 1_000_000_000) + " miliar" + rest(n % 1_000_000_000)
        n < 1_000_000_000_000_000 -> idCardinal(n / 1_000_000_000_000) + " triliun" + rest(n % 1_000_000_000_000)
        else -> digitsWords(n.toString())
    }
}

private fun digitsWords(digits: String, plus: Boolean = false): String =
    (if (plus) "plus " else "") + digits.filter { it.isDigit() }.map { ONES[it - '0'] }.joinToString(" ")

private val DOT_THOUSANDS = Regex("^\\d{1,3}(?:\\.\\d{3})+(?:,(\\d+))?$")
private val COMMA_THOUSANDS = Regex("^\\d{1,3}(?:,\\d{3})+(?:\\.(\\d+))?$")
private val SIMPLE_DECIMAL = Regex("^(\\d+)[.,](\\d+)$")

/** Satu token angka (mis. "15.000", "2,5", "1,500", "007") menjadi kata. */
internal fun numberWords(token: String): String {
    DOT_THOUSANDS.matchEntire(token)?.let { m ->
        val intPart = token.substringBefore(',').replace(".", "")
        return withDecimals(intPart, m.groupValues[1])
    }
    COMMA_THOUSANDS.matchEntire(token)?.let { m ->
        val intPart = token.substringBefore('.').replace(",", "")
        return withDecimals(intPart, m.groupValues[1])
    }
    SIMPLE_DECIMAL.matchEntire(token)?.let { m -> return withDecimals(m.groupValues[1], m.groupValues[2]) }
    if (token.all { it.isDigit() }) return withDecimals(token, "")
    // Bentuk lain (mis. "1.2.3"): bacakan per angka, titik/koma sebagai "titik"/"koma".
    return token.map {
        when {
            it.isDigit() -> ONES[it - '0']
            it == '.' -> "titik"
            it == ',' -> "koma"
            else -> it.toString()
        }
    }.joinToString(" ")
}

private fun withDecimals(intPart: String, decimals: String): String {
    val head = if (intPart.length > 1 && intPart.startsWith("0") || intPart.length > 15) digitsWords(intPart)
    else idCardinal(intPart.toLong())
    return if (decimals.isEmpty()) head else head + " koma " + digitsWords(decimals)
}

private fun dateWords(day: String, month: String, year: String): String? {
    val d = day.toIntOrNull() ?: return null
    val mo = month.toIntOrNull() ?: return null
    if (d !in 1..31 || mo !in 1..12) return null
    return idCardinal(d.toLong()) + " " + MONTHS_FULL[mo - 1] + " " + idCardinal(year.toLong())
}

private fun timeWords(prefix: String?, hour: String, minute: String): String {
    val h = idCardinal(hour.toLong())
    val m = minute.toInt()
    val body = if (m == 0) h else "$h lewat ${idCardinal(m.toLong())} menit"
    return if (prefix == null) body else "${prefix.lowercase()} $body"
}

// ---------- Singkatan ----------
private val WORD_ABBREVIATIONS = mapOf(
    "dll" to "dan lain-lain", "dsb" to "dan sebagainya", "dst" to "dan seterusnya", "dkk" to "dan kawan-kawan",
    "yg" to "yang", "dgn" to "dengan", "dg" to "dengan", "utk" to "untuk", "tdk" to "tidak", "krn" to "karena",
    "sbg" to "sebagai", "spt" to "seperti", "tsb" to "tersebut", "sdh" to "sudah", "blm" to "belum",
    "jgn" to "jangan", "bgt" to "banget", "pd" to "pada", "hlm" to "halaman", "tgl" to "tanggal",
    "bln" to "bulan", "thn" to "tahun", "dpt" to "dapat", "sy" to "saya", "mis" to "misalnya"
)
private val WORD_ABBREVIATION_REGEX = Regex(
    "(?<![\\p{L}\\p{N}])(" + WORD_ABBREVIATIONS.keys.joinToString("|") + ")(?:\\.(?=\\s+[\\p{Ll}\\p{N}]))?(?![\\p{L}\\p{N}])",
    RegexOption.IGNORE_CASE
)
private val DOT_TITLES = mapOf(
    "prof" to "profesor", "ir" to "insinyur", "jl" to "jalan", "gg" to "gang", "no" to "nomor", "drs" to "doktorandus"
)
private val DOT_TITLE_REGEX = Regex("(?<![\\p{L}\\p{N}])(prof|ir|jl|gg|drs|no)\\.\\s*(?=[\\p{Lu}\\d])", RegexOption.IGNORE_CASE)
private val DOKTER = Regex("(?<![\\p{L}\\p{N}])dr\\.\\s*(?=\\p{Lu})")
private val DOKTOR = Regex("(?<![\\p{L}\\p{N}])Dr\\.\\s*(?=\\p{Lu})")
private val SAMPAI_DENGAN = Regex("(?<![\\p{L}\\p{N}])s\\.?[/d]\\.?d?\\.?(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
private val RP_LEFTOVER = Regex("(?<![\\p{L}\\p{N}])Rp(?![\\p{L}\\p{N}])")

private fun matchCase(original: String, replacement: String): String =
    if (original.isNotEmpty() && original[0].isUpperCase()) replacement.replaceFirstChar { it.uppercase() } else replacement

private fun expandAbbreviations(text: String): String {
    var s = text
    s = DOKTER.replace(s, "dokter ")
    s = DOKTOR.replace(s, "Doktor ")
    s = DOT_TITLE_REGEX.replace(s) { m -> matchCase(m.groupValues[1], DOT_TITLES.getValue(m.groupValues[1].lowercase())) + " " }
    s = WORD_ABBREVIATION_REGEX.replace(s) { m -> matchCase(m.groupValues[1], WORD_ABBREVIATIONS.getValue(m.groupValues[1].lowercase())) }
    s = RP_LEFTOVER.replace(s, "rupiah")
    return s
}
