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
    fun writePdf(out: OutputStream, title: String, text: String) {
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
            append(text)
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

    fun toBytes(title: String, text: String): ByteArray =
        ByteArrayOutputStream().also { writePdf(it, title, text) }.toByteArray()
}
