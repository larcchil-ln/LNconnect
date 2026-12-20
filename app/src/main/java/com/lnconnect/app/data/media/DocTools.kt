package com.lnconnect.app.data.media

import android.content.Context
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipFile

/** Teks hasil baca satu file. [info] ringkasan untuk label di aplikasi, mis. "12 halaman", "8 slide", "3 lembar" (boleh kosong). */
data class DocContent(val text: String, val info: String, val index: String = "")

/**
 * Pembaca file untuk lampiran LN AI: PDF, Word (.docx), PowerPoint (.pptx), Excel (.xlsx),
 * OpenDocument (.odt/.ods/.odp), RTF, dan berbagai file teks (txt, md, csv, json, html, kode, dll).
 * Semua dibaca di HP; hanya potongan yang relevan yang dikirim ke server. Jalankan di background thread.
 */
object DocTools {
    private const val MAX_ENTRY_BYTES = 60L * 1024 * 1024
    private const val ROWS_PER_BLOCK = 25
    private const val MAX_ROWS_PER_SHEET = 20_000
    private const val ZIP_MAX_ENTRIES = 5_000
    private const val ZIP_MAX_FILE_BYTES = 400_000
    private const val ZIP_MAX_TOTAL_BYTES = 60L * 1024 * 1024
    private const val ZIP_BLOCK_CHARS = 1_800
    private const val ZIP_INDEX_MAX = 120
    private val ZIP_SKIP_DIRS = setOf(
        ".git", "node_modules", "build", ".gradle", ".idea", "__MACOSX", "__pycache__", ".venv", "venv", ".dart_tool", "Pods"
    )
    private val ZIP_SKIP_NAMES = setOf(
        ".ds_store", "package-lock.json", "yarn.lock", "pnpm-lock.yaml", "gradlew", "gradlew.bat", "thumbs.db"
    )
    private val ZIP_SECRET_EXT = setOf("pem", "key", "p12", "pfx", "jks", "keystore")
    private val ZIP_BINARY_EXT = setOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "mp3", "mp4", "mkv", "avi", "mov", "wav", "ogg", "m4a",
        "zip", "jar", "apk", "aab", "so", "dll", "exe", "class", "dex", "ttf", "otf", "woff", "woff2",
        "pdf", "docx", "xlsx", "pptx", "odt", "ods", "odp", "db", "sqlite", "bin", "7z", "rar", "gz", "tar"
    )

    private val TEXT_EXT = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm", "log", "ini", "yaml", "yml", "toml",
        "srt", "vtt", "tex", "sql", "sh", "bat", "css", "js", "ts", "jsx", "tsx", "kt", "kts", "java", "py", "c", "h",
        "cpp", "hpp", "cs", "go", "rs", "php", "rb", "swift", "dart", "lua", "r", "gradle", "properties", "env", "conf",
        "vue", "svelte", "scss", "less", "ps1", "proto", "cmake", "aidl", "cfg", "gitignore", "scala", "groovy", "ex", "exs", "hs", "jl", "cshtml"
    )
    private val TEXT_MIME = setOf("application/json", "application/xml", "application/javascript", "application/x-sh", "application/sql")

    fun extension(fileName: String): String = fileName.substringAfterLast('.', "").lowercase()

    fun extract(context: Context, uri: Uri, fileName: String): DocContent {
        val size = PdfTools.fileSize(context, uri)
        if (size != null && size > PdfTools.STUDY_MAX_BYTES) {
            throw PdfTextException("File terlalu besar (maksimal ${PdfTools.STUDY_MAX_BYTES / (1024 * 1024)} MB).")
        }
        val ext = extension(fileName)
        val mime = context.contentResolver.getType(uri).orEmpty()
        val raw: DocContent = when {
            ext == "pdf" || mime == "application/pdf" -> {
                val pdf = PdfTools.extractForStudy(context, uri)
                return DocContent(pdf.text, "${pdf.pageCount} halaman")
            }
            ext == "docx" || ext == "docm" -> withZip(context, uri) { DocContent(docxText(it), "") }
            ext == "pptx" || ext == "pptm" -> withZip(context, uri) { pptxText(it) }
            ext == "xlsx" || ext == "xlsm" -> withZip(context, uri) { xlsxText(it) }
            ext == "odt" || ext == "ods" || ext == "odp" -> withZip(context, uri) { odfText(it, ext) }
            ext == "zip" || mime == "application/zip" || mime == "application/x-zip-compressed" -> {
                val z = withZip(context, uri) { zipText(it) }
                var zt = z.text
                if (zt.length > PdfTools.STUDY_MAX_CHARS) {
                    val cut = zt.lastIndexOf("\n\n", PdfTools.STUDY_MAX_CHARS).takeIf { it > 0 } ?: PdfTools.STUDY_MAX_CHARS
                    zt = zt.substring(0, cut)
                }
                return DocContent(zt, z.info, z.index)
            }
            ext == "doc" || ext == "xls" || ext == "ppt" ->
                throw PdfTextException("Format .$ext versi lama belum bisa dibaca. Simpan ulang sebagai .${ext}x atau PDF, lalu lampirkan lagi.")
            ext == "rtf" -> DocContent(rtfText(readAll(context, uri)), "")
            ext in TEXT_EXT || mime.startsWith("text/") || mime in TEXT_MIME -> plainText(readAll(context, uri), ext)
            else -> throw PdfTextException(
                if (ext.isEmpty()) "Format file ini belum didukung. Coba PDF, Word, Excel, PowerPoint, atau file teks."
                else "Format .$ext belum didukung. Coba PDF, Word, Excel, PowerPoint, atau file teks."
            )
        }
        var text = normalize(raw.text)
        if (text.isBlank()) throw PdfTextException("Tidak ada teks yang bisa dibaca di file ini.")
        if (text.length > PdfTools.STUDY_MAX_CHARS) {
            val cut = text.lastIndexOf("\n\n", PdfTools.STUDY_MAX_CHARS).takeIf { it > 0 } ?: PdfTools.STUDY_MAX_CHARS
            text = text.substring(0, cut)
        }
        return DocContent(text, raw.info)
    }

    // ---------- Umum ----------
    private fun readAll(context: Context, uri: Uri): ByteArray {
        val stream = context.contentResolver.openInputStream(uri) ?: throw PdfTextException("File tidak dapat dibuka.")
        return stream.use { it.readBytes() }
    }

    private fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val broken = utf8.count { it == '\uFFFD' }
        return if (broken > bytes.size / 200 + 2) String(bytes, Charsets.ISO_8859_1) else utf8
    }

    /** Rapikan spasi/baris agar bisa dipotong per paragraf ("\n\n") oleh PdfTools.chunk. */
    private fun normalize(raw: String): String {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split("\n").map { it.trimEnd() }
        val joined = lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
        // Paragraf yang sangat panjang (kode, JSON, tabel) dipecah per kelompok baris supaya mudah dipilih per bagian.
        return joined.split("\n\n").joinToString("\n\n") { para ->
            if (para.length <= 2500) para else splitByLines(para, 2000)
        }
    }

    private fun splitByLines(block: String, limit: Int): String {
        val out = StringBuilder()
        var size = 0
        for (line in block.split("\n")) {
            if (size > 0 && size + line.length + 1 > limit) { out.append("\n\n"); size = 0 }
            else if (size > 0) { out.append('\n'); size += 1 }
            out.append(line)
            size += line.length
        }
        return out.toString()
    }

    // ---------- File teks ----------
    private fun plainText(bytes: ByteArray, ext: String): DocContent {
        val text = decode(bytes)
        return when (ext) {
            "html", "htm" -> DocContent(htmlToText(text), "")
            "csv" -> DocContent(delimitedBlocks(text, ','), "")
            "tsv" -> DocContent(delimitedBlocks(text, '\t'), "")
            else -> DocContent(text, "")
        }
    }

    private fun htmlToText(html: String): String =
        html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</(p|div|h[1-6]|li|tr|table|section|article)>"), "\n\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
            .replace(Regex("[ \t]+"), " ")

    /** CSV/TSV: kelompokkan baris dan ulangi baris judul di tiap kelompok supaya kolomnya tetap jelas. */
    private fun delimitedBlocks(text: String, sep: Char): String {
        val rows = text.replace("\r\n", "\n").split("\n").filter { it.isNotBlank() }
        if (rows.size <= ROWS_PER_BLOCK) return rows.joinToString("\n")
        val header = rows.first().replace(sep, '|')
        val body = rows.drop(1).take(MAX_ROWS_PER_SHEET).map { it.replace(sep, '|') }
        return tableBlocks(header, body)
    }

    private fun tableBlocks(header: String, body: List<String>): String {
        val sb = StringBuilder(header)
        body.chunked(ROWS_PER_BLOCK).forEachIndexed { i, group ->
            sb.append(if (i == 0) "\n" else "\n\n$header\n")
            sb.append(group.joinToString("\n"))
        }
        return sb.toString()
    }

    private fun rtfText(bytes: ByteArray): String {
        val src = String(bytes, Charsets.ISO_8859_1)
        return src.replace(Regex("\\\\par[d]?"), "\n")
            .replace(Regex("\\\\'([0-9a-fA-F]{2})")) { m -> m.groupValues[1].toInt(16).toChar().toString() }
            .replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
            .replace(Regex("[{}]"), "")
    }

    // ---------- ZIP + XML ----------
    private fun <T> withZip(context: Context, uri: Uri, block: (ZipFile) -> T): T {
        val tmp = File.createTempFile("doc_", ".zip", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw PdfTextException("File tidak dapat dibuka.")
            input.use { src -> tmp.outputStream().use { dst -> src.copyTo(dst) } }
            val zip = try { ZipFile(tmp) } catch (e: Exception) {
                throw PdfTextException("File tidak dapat dibaca. Pastikan tidak rusak dan tidak dikunci kata sandi.")
            }
            return zip.use(block)
        } finally {
            tmp.delete()
        }
    }

    private fun ZipFile.readEntry(name: String): ByteArray? {
        val entry = getEntry(name) ?: return null
        if (entry.size > MAX_ENTRY_BYTES) throw PdfTextException("Isi file terlalu besar untuk dibaca di HP ini.")
        return getInputStream(entry).use { it.readBytes() }
    }

    private fun walk(bytes: ByteArray, handler: (XmlPullParser, Int) -> Unit) {
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(ByteArrayInputStream(bytes), null)
            var type = parser.eventType
            while (type != XmlPullParser.END_DOCUMENT) {
                handler(parser, type)
                type = parser.next()
            }
        } catch (e: PdfTextException) {
            throw e
        } catch (e: Exception) {
            throw PdfTextException("Isi file tidak dapat dibaca. File mungkin rusak.")
        }
    }

    // ---------- ZIP (kode & teks) ----------
    private fun hasNul(bytes: ByteArray): Boolean {
        val n = minOf(bytes.size, 4096)
        for (i in 0 until n) if (bytes[i] == 0.toByte()) return true
        return false
    }

    private fun zipSkipReason(path: String): Int {
        // 0 = dibaca, 1 = dilewati biasa (folder build, lock, dll), 2 = dilewati karena mungkin rahasia
        val parts = path.split('/')
        val name = parts.last()
        val lower = name.lowercase()
        if (parts.dropLast(1).any { it in ZIP_SKIP_DIRS }) return 1
        if (lower in ZIP_SKIP_NAMES || lower.endsWith(".min.js") || lower.endsWith(".min.css")) return 1
        if (lower.startsWith(".env") || lower == "local.properties" || extension(lower) in ZIP_SECRET_EXT) return 2
        return 0
    }

    private fun zipLooksText(name: String, bytes: ByteArray): Boolean {
        val ext = extension(name)
        if (ext in ZIP_BINARY_EXT || hasNul(bytes)) return false
        return true
    }

    private fun readLimited(zip: ZipFile, entry: java.util.zip.ZipEntry): ByteArray? {
        if (entry.size > ZIP_MAX_FILE_BYTES) return null
        zip.getInputStream(entry).use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > ZIP_MAX_FILE_BYTES) return null
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        }
    }

    /**
     * Baca semua file teks/kode di dalam zip. Tiap file dipotong jadi blok ±[ZIP_BLOCK_CHARS] karakter yang
     * masing-masing diawali "[path]" supaya potongan yang dipilih per pertanyaan tetap jelas asal filenya.
     * Isi zip TIDAK diekstrak ke penyimpanan; file biner, folder build, dan file rahasia (.env, kunci) dilewati.
     */
    private fun zipText(zip: ZipFile): DocContent {
        val sb = StringBuilder()
        val paths = mutableListOf<String>()
        var skipped = 0
        var secrets = 0
        var scanned = 0
        var totalBytes = 0L
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (e.isDirectory) continue
            scanned++
            val path = e.name.replace('\\', '/').removePrefix("./").trimStart('/')
            if (scanned > ZIP_MAX_ENTRIES || totalBytes > ZIP_MAX_TOTAL_BYTES || sb.length >= PdfTools.STUDY_MAX_CHARS) { skipped++; continue }
            when (zipSkipReason(path)) {
                1 -> { skipped++; continue }
                2 -> { secrets++; continue }
            }
            val bytes = try { readLimited(zip, e) } catch (ex: Exception) { null }
            if (bytes == null) { skipped++; continue }
            totalBytes += bytes.size
            if (!zipLooksText(path.substringAfterLast('/'), bytes)) { skipped++; continue }
            val rows = decode(bytes).replace("\r\n", "\n").replace('\r', '\n').split("\n").filter { it.isNotBlank() }.map { it.trimEnd() }
            if (rows.isEmpty()) continue
            if (bytes.size > 20_000 && bytes.size / rows.size > 300) { skipped++; continue }
            val blocks = mutableListOf<String>()
            val cur = StringBuilder()
            for (row in rows) {
                val line = if (row.length > 1_500) row.take(1_500) + "…" else row
                if (cur.isNotEmpty() && cur.length + line.length + 1 > ZIP_BLOCK_CHARS) { blocks += cur.toString(); cur.clear() }
                if (cur.isNotEmpty()) cur.append('\n')
                cur.append(line)
            }
            if (cur.isNotEmpty()) blocks += cur.toString()
            blocks.forEachIndexed { i, block ->
                sb.append('[').append(path).append(']')
                if (blocks.size > 1) sb.append(" bagian ").append(i + 1).append('/').append(blocks.size)
                sb.append('\n').append(block).append("\n\n")
            }
            paths += path
        }
        if (paths.isEmpty()) {
            throw PdfTextException("Tidak ada file teks atau kode yang bisa dibaca di zip ini. Zip yang dikunci kata sandi juga belum didukung.")
        }
        val idx = StringBuilder("Daftar file teks di dalam zip (${paths.size} file):")
        paths.take(ZIP_INDEX_MAX).forEach { idx.append("\n- ").append(it) }
        if (paths.size > ZIP_INDEX_MAX) idx.append("\n(+${paths.size - ZIP_INDEX_MAX} file lain)")
        if (skipped > 0) idx.append("\nDilewati: $skipped file (gambar/biner, folder build, atau terlalu besar).")
        if (secrets > 0) idx.append("\nFile rahasia ($secrets file, mis. .env atau kunci) sengaja tidak dibaca.")
        return DocContent(sb.toString(), "${paths.size} file", idx.toString())
    }

    // ---------- Word (.docx) ----------
    private fun docxText(zip: ZipFile): String {
        val bytes = zip.readEntry("word/document.xml") ?: throw PdfTextException("File Word ini tidak valid.")
        val sb = StringBuilder()
        var inText = false
        var tableDepth = 0
        walk(bytes) { p, type ->
            if (type == XmlPullParser.START_TAG) {
                when (p.name) {
                    "w:t" -> inText = true
                    "w:tab" -> sb.append('\t')
                    "w:br", "w:cr" -> sb.append('\n')
                    "w:tbl" -> tableDepth++
                    else -> {}
                }
            } else if (type == XmlPullParser.TEXT) {
                if (inText) sb.append(p.text)
            } else if (type == XmlPullParser.END_TAG) {
                when (p.name) {
                    "w:t" -> inText = false
                    "w:p" -> sb.append(if (tableDepth > 0) " " else "\n\n")
                    "w:tc" -> sb.append(" | ")
                    "w:tr" -> sb.append('\n')
                    "w:tbl" -> { tableDepth--; sb.append("\n\n") }
                    else -> {}
                }
            }
        }
        return sb.toString()
    }

    // ---------- PowerPoint (.pptx) ----------
    private fun slideNumber(name: String): Int? =
        Regex("ppt/slides/slide(\\d+)\\.xml").matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

    private fun drawingText(bytes: ByteArray): String {
        val sb = StringBuilder()
        var inText = false
        walk(bytes) { p, type ->
            if (type == XmlPullParser.START_TAG) {
                if (p.name == "a:t") inText = true
            } else if (type == XmlPullParser.TEXT) {
                if (inText) sb.append(p.text)
            } else if (type == XmlPullParser.END_TAG) {
                if (p.name == "a:t") inText = false
                else if (p.name == "a:p") sb.append('\n')
            }
        }
        return sb.toString().trim()
    }

    private fun pptxText(zip: ZipFile): DocContent {
        val slides = zip.entries().asSequence().mapNotNull { e -> slideNumber(e.name)?.let { it to e.name } }.sortedBy { it.first }.toList()
        if (slides.isEmpty()) throw PdfTextException("File PowerPoint ini tidak valid.")
        val sb = StringBuilder()
        for ((number, name) in slides) {
            val body = drawingText(zip.readEntry(name) ?: continue)
            sb.append("## Slide ").append(number).append('\n').append(body)
            // Catatan pembicara (kalau ada) dicari lewat relasi slide -> notesSlide.
            val rels = zip.readEntry("ppt/slides/_rels/slide$number.xml.rels")?.let { String(it, Charsets.UTF_8) }.orEmpty()
            val notesName = Regex("Target=\"\\.\\./notesSlides/(notesSlide\\d+\\.xml)\"").find(rels)?.groupValues?.get(1)
            val notes = notesName?.let { zip.readEntry("ppt/notesSlides/$it") }?.let { drawingText(it) }.orEmpty()
            if (notes.isNotBlank()) sb.append("\nCatatan pembicara: ").append(notes.replace(Regex("^\\d+$", RegexOption.MULTILINE), "").trim())
            sb.append("\n\n")
        }
        return DocContent(sb.toString(), "${slides.size} slide")
    }

    // ---------- Excel (.xlsx) ----------
    private fun columnIndex(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1) else break
        }
        return (n - 1).coerceAtLeast(0)
    }

    private fun sharedStrings(zip: ZipFile): List<String> {
        val bytes = zip.readEntry("xl/sharedStrings.xml") ?: return emptyList()
        val list = ArrayList<String>()
        var current = StringBuilder()
        var inText = false
        var phonetic = 0
        walk(bytes) { p, type ->
            if (type == XmlPullParser.START_TAG) {
                when (p.name) {
                    "si" -> current = StringBuilder()
                    "rPh" -> phonetic++
                    "t" -> inText = phonetic == 0
                    else -> {}
                }
            } else if (type == XmlPullParser.TEXT) {
                if (inText) current.append(p.text)
            } else if (type == XmlPullParser.END_TAG) {
                when (p.name) {
                    "t" -> inText = false
                    "rPh" -> phonetic--
                    "si" -> list.add(current.toString())
                    else -> {}
                }
            }
        }
        return list
    }

    private fun xlsxText(zip: ZipFile): DocContent {
        val shared = sharedStrings(zip)
        val sheets = ArrayList<Pair<String, String>>() // nama lembar -> id relasi
        val workbook = zip.readEntry("xl/workbook.xml") ?: throw PdfTextException("File Excel ini tidak valid.")
        walk(workbook) { p, type ->
            if (type == XmlPullParser.START_TAG && p.name == "sheet") {
                sheets.add((p.getAttributeValue(null, "name") ?: "Lembar") to (p.getAttributeValue(null, "r:id") ?: ""))
            }
        }
        val targets = HashMap<String, String>()
        zip.readEntry("xl/_rels/workbook.xml.rels")?.let { rels ->
            walk(rels) { p, type ->
                if (type == XmlPullParser.START_TAG && p.name == "Relationship") {
                    val id = p.getAttributeValue(null, "Id")
                    val target = p.getAttributeValue(null, "Target")
                    if (id != null && target != null) targets[id] = target
                }
            }
        }
        val sb = StringBuilder()
        for ((index, sheet) in sheets.withIndex()) {
            val (name, rid) = sheet
            val target = targets[rid] ?: "worksheets/sheet${index + 1}.xml"
            val path = if (target.startsWith("/")) target.removePrefix("/") else "xl/$target"
            val bytes = zip.readEntry(path) ?: continue
            val rows = sheetRows(bytes, shared)
            if (rows.isEmpty()) continue
            sb.append("## Lembar: ").append(name).append(" (").append(rows.size).append(" baris)\n")
            sb.append(tableBlocks(rows.first(), rows.drop(1))).append("\n\n")
        }
        return DocContent(sb.toString(), "${sheets.size} lembar")
    }

    private fun sheetRows(bytes: ByteArray, shared: List<String>): List<String> {
        val rows = ArrayList<String>()
        var cells = java.util.TreeMap<Int, String>()
        var col = 0
        var cellType = ""
        var value = StringBuilder()
        var inValue = false
        var inInline = false
        walk(bytes) { p, type ->
            if (type == XmlPullParser.START_TAG) {
                when (p.name) {
                    "row" -> cells = java.util.TreeMap()
                    "c" -> {
                        col = columnIndex(p.getAttributeValue(null, "r") ?: "")
                        cellType = p.getAttributeValue(null, "t") ?: ""
                        value = StringBuilder()
                    }
                    "v" -> inValue = true
                    "is" -> inInline = true
                    "t" -> if (inInline) inValue = true
                    else -> {}
                }
            } else if (type == XmlPullParser.TEXT) {
                if (inValue) value.append(p.text)
            } else if (type == XmlPullParser.END_TAG) {
                when (p.name) {
                    "v" -> inValue = false
                    "t" -> if (inInline) inValue = false
                    "is" -> inInline = false
                    "c" -> {
                        val raw = value.toString().trim()
                        val shown = when (cellType) {
                            "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
                            "b" -> if (raw == "1") "TRUE" else "FALSE"
                            else -> raw
                        }
                        if (shown.isNotEmpty()) cells[col] = shown.replace('\n', ' ')
                    }
                    "row" -> {
                        if (cells.isNotEmpty() && rows.size < MAX_ROWS_PER_SHEET) {
                            val last = cells.lastKey()
                            rows.add((0..last).joinToString(" | ") { cells[it].orEmpty() })
                        }
                    }
                    else -> {}
                }
            }
        }
        return rows
    }

    // ---------- OpenDocument (.odt/.ods/.odp) ----------
    private fun odfText(zip: ZipFile, ext: String): DocContent {
        val bytes = zip.readEntry("content.xml") ?: throw PdfTextException("File ini tidak valid.")
        val sb = StringBuilder()
        var paragraphDepth = 0
        var tableDepth = 0
        var units = 0
        walk(bytes) { p, type ->
            if (type == XmlPullParser.START_TAG) {
                when (p.name) {
                    "text:p", "text:h" -> paragraphDepth++
                    "text:s" -> sb.append(' ')
                    "text:tab" -> sb.append('\t')
                    "text:line-break" -> sb.append('\n')
                    "table:table" -> { tableDepth++; if (ext == "ods") { units++; sb.append("## Lembar: ").append(p.getAttributeValue(null, "table:name") ?: units.toString()).append('\n') } }
                    "draw:page" -> { if (ext == "odp") { units++; sb.append("## Slide ").append(units).append('\n') } }
                    else -> {}
                }
            } else if (type == XmlPullParser.TEXT) {
                if (paragraphDepth > 0) sb.append(p.text)
            } else if (type == XmlPullParser.END_TAG) {
                when (p.name) {
                    "text:p", "text:h" -> { paragraphDepth--; sb.append(if (tableDepth > 0) " " else "\n\n") }
                    "table:table-cell" -> sb.append(" | ")
                    "table:table-row" -> sb.append('\n')
                    "table:table" -> { tableDepth--; sb.append("\n\n") }
                    else -> {}
                }
            }
        }
        val info = when (ext) { "ods" -> "$units lembar"; "odp" -> "$units slide"; else -> "" }
        return DocContent(sb.toString(), info)
    }
}
