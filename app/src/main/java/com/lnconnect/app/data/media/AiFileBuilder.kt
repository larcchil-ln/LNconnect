package com.lnconnect.app.data.media

import com.lnconnect.app.data.media.AiFileKinds.Kind

/** Membuat isi file (byte) dari blok ln-file yang ditulis LN AI, sesuai ekstensi nama file. */
object AiFileBuilder {
    fun build(name: String, content: String): ByteArray = when (AiFileKinds.kind(name)) {
        Kind.PDF -> {
            // Baris "# Judul" pertama jadi judul PDF (tidak diulang di isi).
            val lines = content.replace("\r\n", "\n").lines()
            val h = lines.indexOfFirst { it.trim().startsWith("# ") }
            val fallback = name.substringBeforeLast('.')
            if (h in 0..3) {
                val title = lines[h].trim().removePrefix("# ").replace("*", "").trim().ifEmpty { fallback }
                val body = lines.filterIndexed { i, _ -> i != h }.joinToString("\n").trim()
                PdfTools.toBytes(title, body, markdown = true)
            } else {
                PdfTools.toBytes(PdfTools.titleFromMarkdown(content, fallback), content, markdown = true)
            }
        }
        Kind.DOCX -> OfficeFiles.docx(content)
        Kind.XLSX -> OfficeFiles.xlsx(content)
        Kind.PPTX -> OfficeFiles.pptx(content)
        Kind.TEXT -> AiFileKinds.unwrapFence(content).trim('\n').plus("\n").toByteArray(Charsets.UTF_8)
    }
}
