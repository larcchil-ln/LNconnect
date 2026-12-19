package com.lnconnect.app.ui.screens.ai

/**
 * Memecah teks yang mengalir (streaming) menjadi kalimat utuh supaya bisa langsung dibacakan
 * sambil AI masih menulis. Kalimat pertama sengaja pendek agar suara cepat mulai; kalimat berikutnya
 * digabung sampai cukup panjang agar intonasi tetap enak dan jumlah permintaan suara tidak membengkak.
 *
 * Titik hanya dianggap akhir kalimat bila diikuti spasi/baris baru, jadi "3.5" atau "v1.2" tidak terpotong.
 */
class LnAiSentenceChunker(
    private val firstMin: Int = 16,
    private val nextMin: Int = 48,
    private val hardMax: Int = 260
) {
    private val buffer = StringBuilder()
    private var count = 0

    /** Tambah potongan teks baru; kembalikan kalimat yang sudah lengkap (bisa kosong). */
    fun push(text: String): List<String> {
        buffer.append(text)
        return drain(final = false)
    }

    /** Jawaban selesai: keluarkan semua sisa teks. */
    fun finish(): List<String> = drain(final = true)

    fun reset() {
        buffer.setLength(0)
        count = 0
    }

    private fun drain(final: Boolean): List<String> {
        val out = mutableListOf<String>()
        while (buffer.isNotEmpty()) {
            val min = if (count == 0) firstMin else nextMin
            var cut = findCut(min)
            if (cut < 0 && buffer.length > hardMax) cut = softCut()
            if (cut < 0) break
            take(cut, out)
        }
        if (final && buffer.isNotEmpty()) take(buffer.length, out)
        return out
    }

    private fun take(cut: Int, out: MutableList<String>) {
        val piece = buffer.substring(0, cut).trim()
        buffer.delete(0, cut)
        if (piece.isNotEmpty()) {
            out += piece
            count++
        }
    }

    /** Posisi potong (eksklusif) di akhir kalimat yang sudah pasti selesai dan cukup panjang; -1 jika belum ada. */
    private fun findCut(min: Int): Int {
        val n = buffer.length
        var i = 0
        while (i < n) {
            val ch = buffer[i]
            if (ch == '\n') {
                if (buffer.substring(0, i).trim().length >= min) return i + 1
            } else if (isTerminator(ch)) {
                var j = i + 1
                while (j < n && (isTerminator(buffer[j]) || isCloser(buffer[j]))) j++
                // Terminator di ujung buffer belum pasti akhir kalimat (bisa jadi "3." lalu "5"): tunggu teks berikutnya.
                if (j >= n) return -1
                val boundary = buffer[j].isWhitespace() || isFullWidthTerminator(buffer[j - 1])
                if (boundary && buffer.substring(0, j).trim().length >= min) return j
                i = j
                continue
            }
            i++
        }
        return -1
    }

    /** Teks sangat panjang tanpa tanda baca: potong di koma/titik dua, atau spasi terakhir sebelum batas. */
    private fun softCut(): Int {
        val limit = minOf(hardMax, buffer.length)
        for (k in limit - 1 downTo nextMin) {
            val c = buffer[k]
            if (c == ',' || c == ';' || c == ':') return k + 1
        }
        for (k in limit - 1 downTo nextMin) {
            if (buffer[k] == ' ') return k + 1
        }
        return limit
    }

    private fun isTerminator(c: Char) =
        c == '.' || c == '!' || c == '?' || c == '…' || c == '。' || c == '！' || c == '？'

    private fun isFullWidthTerminator(c: Char) = c == '。' || c == '！' || c == '？'

    private fun isCloser(c: Char) = c == '"' || c == '\'' || c == ')' || c == ']' || c == '”' || c == '’' || c == '»'
}

private val CODE_FENCE = Regex("```[\\s\\S]*?(```|$)")
private val MD_LINK = Regex("\\[([^\\]]*)]\\([^)]*\\)")
private val URL_TEXT = Regex("https?://\\S+")
private val SOURCE_LINE = Regex("(?m)^\\s*Sumber:.*$")
private val LIST_MARK = Regex("(?m)^\\s*(?:[-•]|\\d+[.)])\\s+")

/** Teks yang pantas diucapkan: tanpa kode, tautan, baris "Sumber:", markdown, dan emoji. */
fun lnAiSpeechText(raw: String): String =
    LnAiVoice.clean(
        raw.replace(CODE_FENCE, " ")
            .replace(MD_LINK, "\$1")
            .replace(URL_TEXT, " ")
            .replace(SOURCE_LINE, " ")
            .replace(LIST_MARK, "")
    )
