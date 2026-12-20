package com.lnconnect.app.data.media

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.LeadingMarginSpan
import android.text.style.TypefaceSpan
import android.text.style.StyleSpan
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream
import java.io.OutputStream

/** Hasil ekstraksi teks dari PDF. */
data class PdfText(val text: String, val pageCount: Int)

class PdfTextException(message: String) : Exception(message)

/** Alat baca & tulis PDF untuk fitur koreksi dokumen LN AI. */
object PdfTools {
    const val MAX_CHARS = 60_000
    private const val CHUNK_SIZE = 3000

    // Batas fitur "PDF untuk dipelajari" (LN AI mode belajar).
    const val STUDY_MAX_BYTES = 25L * 1024 * 1024
    const val STUDY_MAX_PAGES = 300
    const val STUDY_MAX_CHARS = 800_000
    const val STUDY_CONTEXT_CHARS = 10_000

    fun displayName(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: "dokumen.pdf"
    }

    /** Ekstrak teks PDF. Jalankan di background thread. */
    fun extractText(context: Context, uri: Uri): PdfText {
        PDFBoxResourceLoader.init(context.applicationContext)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw PdfTextException("File tidak dapat dibuka.")
        var raw = ""
        var pages = 0
        try {
            stream.use { input ->
                PDDocument.load(input).use { doc ->
                    if (doc.isEncrypted) throw PdfTextException("PDF ini dilindungi kata sandi, jadi tidak bisa dibaca.")
                    pages = doc.numberOfPages
                    raw = PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                }
            }
        } catch (e: PdfTextException) {
            throw e
        } catch (e: Exception) {
            throw PdfTextException("PDF tidak dapat dibaca. Pastikan file tidak rusak.")
        }
        val text = reflow(raw)
        if (text.isBlank()) {
            throw PdfTextException("Tidak ada teks yang bisa dibaca. PDF ini mungkin hasil scan (berupa gambar).")
        }
        return PdfText(text, pages)
    }

    /** Ukuran file dalam byte, atau null bila tidak diketahui. */
    fun fileSize(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()

    /** Ekstrak teks PDF untuk belajar. Dibatasi [STUDY_MAX_BYTES] dan [STUDY_MAX_PAGES]. Jalankan di background thread. */
    fun extractForStudy(context: Context, uri: Uri): PdfText {
        val size = fileSize(context, uri)
        if (size != null && size > STUDY_MAX_BYTES) {
            throw PdfTextException("PDF terlalu besar (maksimal ${STUDY_MAX_BYTES / (1024 * 1024)} MB).")
        }
        PDFBoxResourceLoader.init(context.applicationContext)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw PdfTextException("File tidak dapat dibuka.")
        var raw = ""
        var pages = 0
        try {
            stream.use { input ->
                PDDocument.load(input).use { doc ->
                    if (doc.isEncrypted) throw PdfTextException("PDF ini dilindungi kata sandi, jadi tidak bisa dibaca.")
                    pages = doc.numberOfPages
                    if (pages > STUDY_MAX_PAGES) {
                        throw PdfTextException("PDF terlalu panjang ($pages halaman, maksimal $STUDY_MAX_PAGES). Potong dulu bagian yang ingin dipelajari.")
                    }
                    raw = PDFTextStripper().apply { sortByPosition = true }.getText(doc)
                }
            }
        } catch (e: PdfTextException) {
            throw e
        } catch (e: OutOfMemoryError) {
            throw PdfTextException("PDF terlalu berat untuk dibuka di HP ini. Coba PDF yang lebih kecil.")
        } catch (e: Exception) {
            throw PdfTextException("PDF tidak dapat dibaca. Pastikan file tidak rusak.")
        }
        var text = reflow(raw)
        if (text.isBlank()) {
            throw PdfTextException("Tidak ada teks yang bisa dibaca. PDF ini mungkin hasil scan (berupa gambar).")
        }
        if (text.length > STUDY_MAX_CHARS) {
            val cut = text.lastIndexOf("\n\n", STUDY_MAX_CHARS).takeIf { it > 0 } ?: STUDY_MAX_CHARS
            text = text.substring(0, cut)
        }
        return PdfText(text, pages)
    }

    private val STOPWORDS = setOf(
        "jelaskan", "jelas", "secara", "rinci", "detail", "menggunakan", "pakai", "bahasa", "bayi", "koas",
        "yang", "dari", "pada", "bagian", "upload", "unggah", "kalau", "jika", "animasi", "kuis", "quiz",
        "tambahkan", "biar", "paham", "luar", "kepala", "dengan", "untuk", "atau", "tolong", "buatkan", "buat",
        "tentang", "materi", "file", "pdf", "dokumen", "saya", "kamu", "bisa", "tidak", "juga", "ini", "itu",
        "ada", "agar", "supaya", "contoh", "visual", "diagram", "simulasi", "interaktif", "aku", "gak", "ya"
    )

    /** Kata kunci dari pertanyaan beserta bobotnya. Istilah dalam tanda kutip dianggap topik utama. */
    internal fun studyKeywords(question: String): Map<String, Int> {
        val q = question.lowercase()
        val result = LinkedHashMap<String, Int>()
        Regex("""[“"]([^”"]{3,60})[”"]""").findAll(q).forEach { m ->
            val term = m.groupValues[1].trim()
            if (term.isNotEmpty()) result[term] = 5
        }
        if (result.isNotEmpty()) return result
        Regex("""\p{L}{4,}""").findAll(q)
            .map { it.value }
            .filter { it !in STOPWORDS }
            .distinct()
            .take(8)
            .forEach { result[it] = 1 }
        return result
    }

    private fun countOccurrences(hay: String, needle: String): Int {
        var n = 0
        var i = hay.indexOf(needle)
        while (i >= 0) { n++; i = hay.indexOf(needle, i + needle.length) }
        return n
    }

    /**
     * Pilih bagian teks PDF yang paling relevan dengan [question] (maksimal [maxChars] karakter).
     * Bagian lanjutan dari tiap bagian terbaik ikut disertakan karena satu topik sering menyambung ke paragraf berikutnya.
     */
    fun selectRelevant(text: String, question: String, maxChars: Int = STUDY_CONTEXT_CHARS): String {
        if (text.length <= maxChars) return text
        val chunks = chunk(text)
        if (chunks.isEmpty()) return text.take(maxChars)

        fun fromStart(): String {
            val sb = StringBuilder()
            for (c in chunks) {
                if (sb.length + c.length + 2 > maxChars) break
                if (sb.isNotEmpty()) sb.append("\n\n")
                sb.append(c)
            }
            return sb.toString().ifEmpty { chunks.first().take(maxChars) }
        }

        val keywords = studyKeywords(question)
        if (keywords.isEmpty()) return fromStart()
        val lowered = chunks.map { it.lowercase() }
        val scores = lowered.map { c ->
            keywords.entries.sumOf { (word, weight) -> minOf(countOccurrences(c, word), 8) * weight }
        }
        val ranked = scores.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }
        if (ranked.isEmpty()) return fromStart()

        val picked = linkedSetOf<Int>()
        var used = 0
        for (i in ranked) {
            for (j in listOf(i, i + 1)) {
                if (j !in chunks.indices || j in picked) continue
                val add = chunks[j].length + 8
                if (used + add > maxChars) continue
                picked += j
                used += add
            }
            if (used >= maxChars) break
        }
        if (picked.isEmpty()) return chunks[ranked.first()].take(maxChars)
        return picked.sorted().joinToString("\n\n…\n\n") { chunks[it] }
    }

    /** Gabungkan baris-baris hasil ekstraksi menjadi paragraf utuh. */
    internal fun reflow(raw: String): String {
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var prevLine = ""
        fun flush() {
            if (current.isNotEmpty()) { paragraphs += current.toString().trim(); current.clear() }
        }
        for (rawLine in raw.replace("\r", "").split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) { flush(); prevLine = ""; continue }
            val startsList = Regex("^([-•*–]|\\d+[.)])\\s").containsMatchIn(line)
            val joinable = current.isNotEmpty() && !startsList &&
                prevLine.length >= 45 && !prevLine.last().let { it == '.' || it == '!' || it == '?' || it == ':' }
            if (joinable) current.append(' ').append(line)
            else { flush(); current.append(line) }
            prevLine = line
        }
        flush()
        return paragraphs.joinToString("\n\n")
    }

    /** Potong teks per paragraf menjadi bagian ±[CHUNK_SIZE] karakter. */
    fun chunk(text: String): List<String> {
        val pieces = mutableListOf<String>()
        for (p in text.split("\n\n")) {
            if (p.length <= CHUNK_SIZE) { pieces += p; continue }
            val sentences = p.split(Regex("(?<=[.!?])\\s+"))
            val sb = StringBuilder()
            for (s in sentences) {
                if (sb.isNotEmpty() && sb.length + s.length + 1 > CHUNK_SIZE) { pieces += sb.toString(); sb.clear() }
                if (s.length > CHUNK_SIZE) { s.chunked(CHUNK_SIZE).forEach { pieces += it } } else {
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(s)
                }
            }
            if (sb.isNotEmpty()) pieces += sb.toString()
        }
        val chunks = mutableListOf<String>()
        val cur = StringBuilder()
        for (piece in pieces) {
            if (cur.isNotEmpty() && cur.length + piece.length + 2 > CHUNK_SIZE) { chunks += cur.toString(); cur.clear() }
            if (cur.isNotEmpty()) cur.append("\n\n")
            cur.append(piece)
        }
        if (cur.isNotEmpty()) chunks += cur.toString()
        return chunks.filter { it.isNotBlank() }
    }

    /** Tulis teks ke PDF A4 baru (otomatis berhalaman-halaman) ke [out]. */
    fun writePdf(out: OutputStream, title: String, text: String, markdown: Boolean = false) {
        val pageW = 595
        val pageH = 842
        val margin = 56
        val contentW = pageW - margin * 2
        val contentH = pageH - margin * 2

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 11f; typeface = Typeface.SERIF
        }
        val full = SpannableStringBuilder().apply {
            append(title)
            setSpan(StyleSpan(Typeface.BOLD), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(AbsoluteSizeSpan(16, false), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("\n\n")
            if (markdown) append(markdownToSpannable(text)) else append(text)
        }
        val layout = StaticLayout.Builder.obtain(full, 0, full.length, bodyPaint, contentW)
            .setLineSpacing(3f, 1f)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

        val doc = PdfDocument()
        try {
            var line = 0
            var pageNo = 1
            while (line < layout.lineCount) {
                val pageTop = layout.getLineTop(line)
                var last = line
                while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - pageTop <= contentH) last++
                val pageBottom = layout.getLineBottom(last)
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
                val canvas = page.canvas
                canvas.save()
                canvas.translate(margin.toFloat(), margin.toFloat() - pageTop)
                canvas.clipRect(0f, pageTop.toFloat(), contentW.toFloat(), pageBottom.toFloat())
                layout.draw(canvas)
                canvas.restore()
                val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GRAY; textSize = 9f; textAlign = Paint.Align.CENTER }
                canvas.drawText("$pageNo", pageW / 2f, pageH - 28f, numPaint)
                doc.finishPage(page)
                line = last + 1
                pageNo++
            }
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    fun toBytes(title: String, text: String, markdown: Boolean = false): ByteArray =
        ByteArrayOutputStream().also { writePdf(it, title, text, markdown) }.toByteArray()

    /** Judul dokumen dari jawaban AI: baris "# Judul" pertama, atau kalimat pertama (maks 60 karakter). */
    fun titleFromMarkdown(markdown: String, fallback: String = "Dokumen LN AI"): String {
        val h = markdown.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("#") }
            ?.trimStart('#')?.trim()?.replace("*", "")
        val raw = h?.takeIf { it.isNotBlank() }
            ?: markdown.lineSequence().map { it.trim().trimStart('#', '-', '*', ' ') }.firstOrNull { it.length >= 4 }?.replace("*", "")
        return (raw ?: fallback).take(60).trim().ifEmpty { fallback }
    }

    /** Nama file aman dari judul. */
    fun safeFileName(title: String): String =
        title.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "dokumen" }.take(60)

    /**
     * Ubah markdown jawaban AI (judul #, **tebal**, *miring*, `kode`, daftar, tabel, blok kode, garis ---)
     * menjadi teks berformat untuk PDF.
     */
    internal fun markdownToSpannable(md: String): CharSequence {
        val out = SpannableStringBuilder()
        var inCode = false
        val lines = md.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        fun addInline(raw: String) {
            var i = 0
            while (i < raw.length) {
                when {
                    raw.startsWith("**", i) || raw.startsWith("__", i) -> {
                        val tag = raw.substring(i, i + 2)
                        val end = raw.indexOf(tag, i + 2)
                        if (end > i + 2) {
                            val st = out.length
                            out.append(raw.substring(i + 2, end))
                            out.setSpan(StyleSpan(Typeface.BOLD), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            i = end + 2
                        } else { out.append(raw[i]); i++ }
                    }
                    raw[i] == '*' && i + 1 < raw.length && raw[i + 1] != ' ' -> {
                        val end = raw.indexOf('*', i + 1)
                        if (end > i + 1) {
                            val st = out.length
                            out.append(raw.substring(i + 1, end))
                            out.setSpan(StyleSpan(Typeface.ITALIC), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            i = end + 1
                        } else { out.append(raw[i]); i++ }
                    }
                    raw[i] == '`' -> {
                        val end = raw.indexOf('`', i + 1)
                        if (end > i + 1) {
                            val st = out.length
                            out.append(raw.substring(i + 1, end))
                            out.setSpan(TypefaceSpan("monospace"), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                            i = end + 1
                        } else { out.append(raw[i]); i++ }
                    }
                    else -> { out.append(raw[i]); i++ }
                }
            }
        }
        for (rawLine in lines) {
            val line = rawLine.trimEnd()
            val t = line.trim()
            if (t.startsWith("```")) { inCode = !inCode; continue }
            if (inCode) {
                val st = out.length
                out.append(line).append('\n')
                out.setSpan(TypefaceSpan("monospace"), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(AbsoluteSizeSpan(10, false), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                continue
            }
            val start = out.length
            when {
                t.isEmpty() -> { out.append('\n'); continue }
                Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(t) -> { out.append("────────────────────────").append('\n'); continue }
                t.startsWith("#") -> {
                    val level = t.takeWhile { it == '#' }.length.coerceIn(1, 4)
                    val size = when (level) { 1 -> 15; 2 -> 13; 3 -> 12; else -> 11 }
                    out.append('\n')
                    val st = out.length
                    addInline(t.trimStart('#').trim())
                    out.setSpan(StyleSpan(Typeface.BOLD), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(AbsoluteSizeSpan(size, false), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.append('\n')
                    continue
                }
                Regex("^[-*•]\\s+.*").matches(t) -> {
                    val indent = (line.length - line.trimStart().length) / 2 * 14
                    out.append("•  ")
                    addInline(t.drop(1).trim())
                    out.setSpan(LeadingMarginSpan.Standard(6 + indent, 20 + indent), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                Regex("^\\d+[.)]\\s+.*").matches(t) -> {
                    val num = t.substringBefore(' ')
                    out.append("$num ")
                    addInline(t.substringAfter(' ').trim())
                    out.setSpan(LeadingMarginSpan.Standard(6, 22), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                t.startsWith("|") && t.endsWith("|") -> {
                    if (Regex("^\\|[\\s:|-]+\\|$").matches(t)) continue
                    val cells = t.trim('|').split("|").map { it.trim() }
                    addInline(cells.joinToString("   |   "))
                }
                t.startsWith(">") -> {
                    addInline(t.trimStart('>').trim())
                    out.setSpan(StyleSpan(Typeface.ITALIC), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(LeadingMarginSpan.Standard(14, 14), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                else -> addInline(t)
            }
            out.append('\n')
        }
        return out
    }
}
