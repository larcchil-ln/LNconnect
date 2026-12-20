package com.lnconnect.app.data.media

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Jenis file yang bisa dibuat LN AI dan penentuan nama, tipe MIME, serta ikonnya. */
object AiFileKinds {
    enum class Kind { PDF, DOCX, XLSX, PPTX, TEXT }

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun kind(name: String): Kind = when (extension(name)) {
        "pdf" -> Kind.PDF
        "docx", "doc" -> Kind.DOCX
        "xlsx", "xls" -> Kind.XLSX
        "pptx", "ppt" -> Kind.PPTX
        else -> Kind.TEXT
    }

    /** Nama file aman (tanpa karakter terlarang) dan selalu punya ekstensi. */
    fun sanitize(name: String): String {
        var n = name.trim().trim('"', '\'', '`').substringAfterLast('/').substringAfterLast('\\')
        n = n.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").trim().trim('.')
        if (n.isEmpty()) n = "dokumen.txt"
        if (!n.contains('.')) n += ".txt"
        // .doc/.xls/.ppt lama tidak bisa dibuat; simpan sebagai format modern.
        val ext = extension(n)
        val fixed = when (ext) { "doc" -> "docx"; "xls" -> "xlsx"; "ppt" -> "pptx"; else -> ext }
        if (fixed != ext) n = n.dropLast(ext.length) + fixed
        return n.take(80)
    }

    fun mime(name: String): String = when (extension(name)) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "html", "htm" -> "text/html"
        "csv" -> "text/csv"
        "md", "markdown" -> "text/markdown"
        "json" -> "application/json"
        "xml" -> "text/xml"
        "css" -> "text/css"
        "js" -> "text/javascript"
        else -> "text/plain"
    }

    fun label(name: String): String = when (kind(name)) {
        Kind.PDF -> "Dokumen PDF"
        Kind.DOCX -> "Dokumen Word"
        Kind.XLSX -> "Lembar kerja Excel"
        Kind.PPTX -> "Presentasi PowerPoint"
        Kind.TEXT -> when (extension(name)) {
            "html", "htm" -> "Halaman HTML"
            "csv" -> "Tabel CSV"
            "json" -> "File JSON"
            "md", "markdown" -> "Dokumen Markdown"
            "txt" -> "File teks"
            else -> "File ${extension(name).uppercase()}"
        }
    }

    /** Buang pagar ``` yang kadang dipasang model di sekeliling isi file teks. */
    fun unwrapFence(content: String): String {
        val t = content.trim()
        if (!t.startsWith("```")) return content
        val lines = t.lines()
        if (lines.size < 2) return content
        val last = lines.last().trim()
        if (last != "```") return content
        return lines.drop(1).dropLast(1).joinToString("\n")
    }
}

/**
 * Pembuat file Word (.docx), Excel (.xlsx), dan PowerPoint (.pptx) sederhana tanpa pustaka tambahan:
 * file Office hanyalah ZIP berisi XML. Murni JVM (tidak memakai kelas Android) sehingga bisa diuji.
 *
 * Masukan:
 * - docx / pptx: markdown (# judul, **tebal**, daftar, tabel).
 * - xlsx: CSV atau tabel markdown; baris "## Nama" memulai lembar baru; sel diawali "=" menjadi rumus.
 */
object OfficeFiles {
    private const val NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val NS_CT = "http://schemas.openxmlformats.org/package/2006/content-types"
    private const val NS_A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val NS_P = "http://schemas.openxmlformats.org/presentationml/2006/main"
    private const val NS_S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL_DOC = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
    private const val XML = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

    // ---------- Umum ----------
    internal fun esc(s: String): String {
        val sb = StringBuilder(s.length + 16)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            val ok = cp == 9 || cp == 10 || cp == 13 || cp in 0x20..0xD7FF || cp in 0xE000..0xFFFD || cp in 0x10000..0x10FFFF
            if (!ok) continue
            when (cp) {
                '&'.code -> sb.append("&amp;")
                '<'.code -> sb.append("&lt;")
                '>'.code -> sb.append("&gt;")
                '"'.code -> sb.append("&quot;")
                else -> sb.appendCodePoint(cp)
            }
        }
        return sb.toString()
    }

    private fun zip(entries: List<Pair<String, String>>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, body) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(body.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun rels(vararg r: Triple<String, String, String>): String =
        XML + "<Relationships xmlns=\"$NS_REL\">" +
            r.joinToString("") { (id, type, target) -> "<Relationship Id=\"$id\" Type=\"$type\" Target=\"$target\"/>" } +
            "</Relationships>"

    // ---------- Markdown ----------
    internal data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

    internal sealed interface Block {
        data class Heading(val level: Int, val text: String) : Block
        data class Bullet(val level: Int, val text: String) : Block
        data class Numbered(val level: Int, val num: Int, val text: String) : Block
        data class Para(val text: String) : Block
        data class Quote(val text: String) : Block
        data class Code(val lines: List<String>) : Block
        data class Table(val rows: List<List<String>>) : Block
        data object Rule : Block
    }

    private val linkRegex = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")
    private val tableSep = Regex("^\\|?[\\s:|-]+\\|?$")

    internal fun cleanInline(raw: String): String =
        raw.replace(linkRegex) { "${it.groupValues[1]} (${it.groupValues[2]})" }
            .replace(Regex("(?i)<br\\s*/?>"), " ")

    internal fun inlineRuns(rawText: String): List<Run> {
        val raw = cleanInline(rawText)
        val runs = mutableListOf<Run>()
        val buf = StringBuilder()
        fun flush() { if (buf.isNotEmpty()) { runs += Run(buf.toString()); buf.clear() } }
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if ((c == '*' || c == '_') && raw.startsWith("$c$c", i)) {
                val tag = "$c$c"
                val end = raw.indexOf(tag, i + 2)
                if (end > i + 2) {
                    flush()
                    runs += Run(raw.substring(i + 2, end), bold = true)
                    i = end + 2
                    continue
                }
            }
            if (c == '*' && i + 1 < raw.length && raw[i + 1] != ' ' && raw[i + 1] != '*') {
                val end = raw.indexOf('*', i + 1)
                if (end > i + 1 && raw[end - 1] != ' ') {
                    flush()
                    runs += Run(raw.substring(i + 1, end), italic = true)
                    i = end + 1
                    continue
                }
            }
            if (c == '`') {
                val end = raw.indexOf('`', i + 1)
                if (end > i + 1) {
                    flush()
                    runs += Run(raw.substring(i + 1, end), code = true)
                    i = end + 1
                    continue
                }
            }
            buf.append(c)
            i++
        }
        flush()
        return runs
    }

    internal fun splitRow(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

    internal fun parseBlocks(md: String): List<Block> {
        val out = mutableListOf<Block>()
        val lines = md.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trimEnd()
            val t = line.trim()
            when {
                t.isEmpty() -> i++
                t.startsWith("```") -> {
                    val code = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) { code += lines[i].trimEnd(); i++ }
                    i++
                    out += Block.Code(code)
                }
                t.startsWith("|") -> {
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size && lines[i].trim().startsWith("|")) {
                        val row = lines[i].trim()
                        if (!tableSep.matches(row)) rows += splitRow(row)
                        i++
                    }
                    if (rows.isNotEmpty()) out += Block.Table(rows)
                }
                Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(t) -> { out += Block.Rule; i++ }
                t.startsWith("#") -> {
                    val level = t.takeWhile { it == '#' }.length.coerceIn(1, 6)
                    val text = t.trimStart('#').trim()
                    if (text.isNotEmpty()) out += Block.Heading(level, text)
                    i++
                }
                Regex("^[-*•+]\\s+.+").matches(t) -> {
                    val indent = line.length - line.trimStart().length
                    out += Block.Bullet((indent / 2).coerceIn(0, 3), t.substring(1).trim())
                    i++
                }
                Regex("^\\d{1,3}[.)]\\s+.+").matches(t) -> {
                    val indent = line.length - line.trimStart().length
                    val num = t.takeWhile { it.isDigit() }.toInt()
                    out += Block.Numbered((indent / 2).coerceIn(0, 3), num, t.substringAfter(' ').trim())
                    i++
                }
                t.startsWith(">") -> { out += Block.Quote(t.trimStart('>').trim()); i++ }
                else -> { out += Block.Para(t); i++ }
            }
        }
        return out
    }

    // ================= DOCX =================
    private fun wRuns(runs: List<Run>, extraBold: Boolean = false, size: Int? = null): String {
        val sb = StringBuilder()
        for (r in runs) {
            if (r.text.isEmpty()) continue
            val pr = StringBuilder()
            if (r.code) pr.append("<w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\" w:cs=\"Consolas\"/>")
            if (r.bold || extraBold) pr.append("<w:b/>")
            if (r.italic) pr.append("<w:i/>")
            if (r.code) pr.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"EEEEEE\"/>")
            if (size != null) pr.append("<w:sz w:val=\"$size\"/>")
            sb.append("<w:r>")
            if (pr.isNotEmpty()) sb.append("<w:rPr>").append(pr).append("</w:rPr>")
            sb.append("<w:t xml:space=\"preserve\">").append(esc(r.text)).append("</w:t></w:r>")
        }
        return sb.toString()
    }

    private fun wPara(style: String?, content: String, ppr: String = ""): String {
        val head = (if (style != null) "<w:pStyle w:val=\"$style\"/>" else "") + ppr
        return "<w:p>" + (if (head.isNotEmpty()) "<w:pPr>$head</w:pPr>" else "") + content + "</w:p>"
    }

    fun docx(markdown: String): ByteArray {
        val body = StringBuilder()
        for (b in parseBlocks(markdown)) {
            when (b) {
                is Block.Heading -> body.append(wPara("Heading${b.level.coerceIn(1, 3)}", wRuns(inlineRuns(b.text))))
                is Block.Bullet -> body.append(
                    wPara(null, "<w:r><w:t>•</w:t></w:r><w:r><w:tab/></w:r>" + wRuns(inlineRuns(b.text)),
                        "<w:spacing w:after=\"60\"/><w:ind w:left=\"${360 + b.level * 360}\" w:hanging=\"360\"/>")
                )
                is Block.Numbered -> body.append(
                    wPara(null, "<w:r><w:t>${b.num}.</w:t></w:r><w:r><w:tab/></w:r>" + wRuns(inlineRuns(b.text)),
                        "<w:spacing w:after=\"60\"/><w:ind w:left=\"${360 + b.level * 360}\" w:hanging=\"360\"/>")
                )
                is Block.Quote -> body.append(
                    wPara(null, wRuns(inlineRuns(b.text).map { it.copy(italic = true) }),
                        "<w:pBdr><w:left w:val=\"single\" w:sz=\"18\" w:space=\"8\" w:color=\"9AA5A0\"/></w:pBdr><w:ind w:left=\"360\"/>")
                )
                is Block.Code -> for (l in b.lines) body.append(wPara("Code", wRuns(listOf(Run(l.ifEmpty { " " })))))
                is Block.Rule -> body.append(wPara(null, "", "<w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"1\" w:color=\"B0B8B4\"/></w:pBdr>"))
                is Block.Para -> body.append(wPara(null, wRuns(inlineRuns(b.text))))
                is Block.Table -> {
                    val cols = b.rows.maxOf { it.size }.coerceAtLeast(1)
                    val w = 9026 / cols
                    body.append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/><w:tblW w:w=\"9026\" w:type=\"dxa\"/></w:tblPr><w:tblGrid>")
                    repeat(cols) { body.append("<w:gridCol w:w=\"$w\"/>") }
                    body.append("</w:tblGrid>")
                    b.rows.forEachIndexed { ri, row ->
                        body.append("<w:tr>")
                        if (ri == 0) body.append("<w:trPr><w:tblHeader/></w:trPr>")
                        for (ci in 0 until cols) {
                            val cell = row.getOrNull(ci).orEmpty()
                            body.append("<w:tc><w:tcPr><w:tcW w:w=\"$w\" w:type=\"dxa\"/>")
                            if (ri == 0) body.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"DDEFE6\"/>")
                            body.append("</w:tcPr>")
                            body.append(wPara(null, wRuns(inlineRuns(cell), extraBold = ri == 0), "<w:spacing w:after=\"40\"/>"))
                            body.append("</w:tc>")
                        }
                        body.append("</w:tr>")
                    }
                    body.append("</w:tbl>")
                    body.append(wPara(null, ""))
                }
            }
        }
        if (body.isEmpty()) body.append(wPara(null, ""))
        val document = XML + "<w:document xmlns:w=\"$NS_W\" xmlns:r=\"$NS_R\"><w:body>$body" +
            "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/>" +
            "<w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>" +
            "</w:sectPr></w:body></w:document>"
        val contentTypes = XML + "<Types xmlns=\"$NS_CT\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
            "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
            "</Types>"
        return zip(
            listOf(
                "[Content_Types].xml" to contentTypes,
                "_rels/.rels" to rels(Triple("rId1", REL_DOC, "word/document.xml")),
                "word/document.xml" to document,
                "word/_rels/document.xml.rels" to rels(
                    Triple("rId1", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles", "styles.xml")
                ),
                "word/styles.xml" to docxStyles()
            )
        )
    }

    private fun docxHeading(id: String, name: String, size: Int, before: Int, lvl: Int, color: String): String =
        "<w:style w:type=\"paragraph\" w:styleId=\"$id\"><w:name w:val=\"$name\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>" +
            "<w:pPr><w:keepNext/><w:spacing w:before=\"$before\" w:after=\"120\"/><w:outlineLvl w:val=\"$lvl\"/></w:pPr>" +
            "<w:rPr><w:b/><w:color w:val=\"$color\"/><w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/></w:rPr></w:style>"

    private fun docxStyles(): String =
        XML + "<w:styles xmlns:w=\"$NS_W\">" +
            "<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\" w:eastAsia=\"Calibri\" w:cs=\"Calibri\"/>" +
            "<w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/><w:lang w:val=\"id-ID\"/></w:rPr></w:rPrDefault>" +
            "<w:pPrDefault><w:pPr><w:spacing w:after=\"120\" w:line=\"276\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>" +
            docxHeading("Heading1", "heading 1", 36, 360, 0, "0B5D45") +
            docxHeading("Heading2", "heading 2", 30, 280, 1, "0B5D45") +
            docxHeading("Heading3", "heading 3", 26, 200, 2, "1F3D33") +
            "<w:style w:type=\"paragraph\" w:customStyle=\"1\" w:styleId=\"Code\"><w:name w:val=\"Code\"/><w:basedOn w:val=\"Normal\"/><w:qFormat/>" +
            "<w:pPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F2F2F2\"/><w:spacing w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>" +
            "<w:rPr><w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\" w:cs=\"Consolas\"/><w:sz w:val=\"19\"/><w:szCs w:val=\"19\"/></w:rPr></w:style>" +
            "<w:style w:type=\"table\" w:default=\"1\" w:styleId=\"TableNormal\"><w:name w:val=\"Normal Table\"/><w:uiPriority w:val=\"99\"/><w:semiHidden/>" +
            "<w:tblPr><w:tblInd w:w=\"0\" w:type=\"dxa\"/><w:tblCellMar><w:top w:w=\"0\" w:type=\"dxa\"/><w:left w:w=\"108\" w:type=\"dxa\"/>" +
            "<w:bottom w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"108\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr></w:style>" +
            "<w:style w:type=\"table\" w:styleId=\"TableGrid\"><w:name w:val=\"Table Grid\"/><w:basedOn w:val=\"TableNormal\"/><w:uiPriority w:val=\"59\"/>" +
            "<w:tblPr><w:tblBorders>" +
            listOf("top", "left", "bottom", "right", "insideH", "insideV")
                .joinToString("") { "<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"A6B3AD\"/>" } +
            "</w:tblBorders></w:tblPr></w:style></w:styles>"

    // ================= XLSX =================
    private fun colName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }
        return sb.toString()
    }

    internal fun parseCsvLine(line: String, delim: Char): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQ = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQ && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> inQ = !inQ
                c == delim && !inQ -> { cells += cur.toString().trim(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        cells += cur.toString().trim()
        return cells
    }

    internal data class Sheet(val name: String, val rows: MutableList<List<String>> = mutableListOf())

    private fun sheetName(raw: String, used: Set<String>): String {
        var n = raw.replace(Regex("^(?i)(sheet|lembar)\\s*[:\\-]\\s*"), "").replace(Regex("[\\[\\]:*?/\\\\]"), " ").trim().trim('\'')
        if (n.isEmpty()) n = "Sheet${used.size + 1}"
        n = n.take(31)
        var candidate = n
        var k = 2
        while (used.any { it.equals(candidate, ignoreCase = true) }) {
            val suffix = " ($k)"
            candidate = n.take(31 - suffix.length) + suffix
            k++
        }
        return candidate
    }

    internal fun parseSheets(textIn: String): List<Sheet> {
        val text = AiFileKinds.unwrapFence(textIn).replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split("\n").filter { it.isNotBlank() && !it.trim().startsWith("```") }
        val firstData = lines.firstOrNull { !it.trim().startsWith("#") && !it.trim().startsWith("|") }
        val delim = when {
            firstData == null -> ','
            firstData.contains('\t') -> '\t'
            firstData.count { it == ';' } > firstData.count { it == ',' } -> ';'
            else -> ','
        }
        val sheets = mutableListOf<Sheet>()
        var current: Sheet? = null
        var pendingName: String? = null
        for (raw in lines) {
            val t = raw.trim()
            if (t.startsWith("#")) {
                val name = t.trimStart('#').trim()
                if (current != null && current.rows.isEmpty()) {
                    sheets.remove(current)
                }
                current = Sheet(sheetName(name, sheets.map { it.name }.toSet())).also { sheets += it }
                pendingName = null
                continue
            }
            if (current == null) current = Sheet(sheetName(pendingName ?: "Sheet1", sheets.map { it.name }.toSet())).also { sheets += it }
            if (t.startsWith("|")) {
                if (tableSep.matches(t)) continue
                current.rows += splitRow(t)
            } else {
                current.rows += parseCsvLine(raw, delim)
            }
        }
        return sheets.filter { it.rows.isNotEmpty() }.ifEmpty { listOf(Sheet("Sheet1", mutableListOf(listOf("")))) }
    }

    private val numberRegex = Regex("^-?\\d{1,15}(\\.\\d+)?$")

    private fun cellXml(ref: String, value: String, header: Boolean): String {
        val s = if (header) " s=\"1\"" else ""
        val v = value.trim()
        return when {
            v.isEmpty() -> ""
            v.startsWith("=") && v.length > 1 -> "<c r=\"$ref\"$s><f>${esc(v.substring(1))}</f></c>"
            numberRegex.matches(v) && !(v.length > 1 && v.startsWith("0") && !v.startsWith("0.")) && !header ->
                "<c r=\"$ref\"><v>$v</v></c>"
            else -> "<c r=\"$ref\"$s t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(value)}</t></is></c>"
        }
    }

    fun xlsx(text: String): ByteArray {
        val sheets = parseSheets(text)
        val entries = mutableListOf<Pair<String, String>>()
        val ct = StringBuilder(XML + "<Types xmlns=\"$NS_CT\">")
        ct.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        ct.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        ct.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        ct.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        sheets.indices.forEach { i ->
            ct.append("<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        }
        ct.append("</Types>")
        entries += "[Content_Types].xml" to ct.toString()
        entries += "_rels/.rels" to rels(Triple("rId1", REL_DOC, "xl/workbook.xml"))

        val wsRel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet"
        val workbook = StringBuilder(XML + "<workbook xmlns=\"$NS_S\" xmlns:r=\"$NS_R\"><sheets>")
        sheets.forEachIndexed { i, sh -> workbook.append("<sheet name=\"${esc(sh.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>") }
        workbook.append("</sheets><calcPr calcId=\"191029\" fullCalcOnLoad=\"1\"/></workbook>")
        entries += "xl/workbook.xml" to workbook.toString()
        val relList = sheets.indices.map { Triple("rId${it + 1}", wsRel, "worksheets/sheet${it + 1}.xml") } +
            Triple("rId${sheets.size + 1}", "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles", "styles.xml")
        entries += "xl/_rels/workbook.xml.rels" to rels(*relList.toTypedArray())
        entries += "xl/styles.xml" to XML + "<styleSheet xmlns=\"$NS_S\">" +
            "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>" +
            "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
            "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFDDEFE6\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>" +
            "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
            "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\"/></cellXfs>" +
            "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>"

        sheets.forEachIndexed { si, sh ->
            val cols = sh.rows.maxOf { it.size }.coerceAtLeast(1)
            val sb = StringBuilder(XML + "<worksheet xmlns=\"$NS_S\" xmlns:r=\"$NS_R\">")
            sb.append("<sheetViews><sheetView workbookViewId=\"0\"")
            if (si == 0) sb.append(" tabSelected=\"1\"")
            sb.append(">")
            if (sh.rows.size > 1) sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
            sb.append("</sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/><cols>")
            for (c in 0 until cols) {
                val longest = sh.rows.maxOf { it.getOrNull(c)?.let { s -> if (s.startsWith("=")) 12 else s.length } ?: 0 }
                val width = (longest + 3).coerceIn(10, 60)
                sb.append("<col min=\"${c + 1}\" max=\"${c + 1}\" width=\"$width\" customWidth=\"1\"/>")
            }
            sb.append("</cols><sheetData>")
            sh.rows.forEachIndexed { r, row ->
                val cells = StringBuilder()
                row.forEachIndexed { c, v -> cells.append(cellXml("${colName(c)}${r + 1}", v, header = r == 0)) }
                sb.append("<row r=\"${r + 1}\">").append(cells).append("</row>")
            }
            sb.append("</sheetData></worksheet>")
            entries += "xl/worksheets/sheet${si + 1}.xml" to sb.toString()
        }
        return zip(entries)
    }

    // ================= PPTX =================
    private class SlideData(val title: String, val body: List<Block>, val isTitle: Boolean)

    private fun lineEstimate(b: Block): Int = when (b) {
        is Block.Bullet -> (b.text.length / 70) + 1
        is Block.Numbered -> (b.text.length / 70) + 1
        is Block.Para -> (b.text.length / 75) + 1
        is Block.Quote -> (b.text.length / 70) + 1
        is Block.Heading -> (b.text.length / 70) + 1
        is Block.Code -> b.lines.size
        is Block.Table -> b.rows.size
        is Block.Rule -> 0
    }

    private fun buildSlides(markdown: String): List<SlideData> {
        val blocks = parseBlocks(markdown).filter { it !is Block.Rule }
        val h1 = blocks.count { it is Block.Heading && it.level == 1 }
        val h2 = blocks.count { it is Block.Heading && it.level == 2 }
        val slideLevel = if (h1 <= 1 && h2 >= 1) 2 else 1
        val raw = mutableListOf<Triple<String, MutableList<Block>, Boolean>>()
        var cur: Triple<String, MutableList<Block>, Boolean>? = null
        var first = true
        for (b in blocks) {
            val isSplit = b is Block.Heading && (b.level == slideLevel || (slideLevel == 2 && b.level == 1 && first))
            if (isSplit) {
                val h = b as Block.Heading
                cur = Triple(h.text, mutableListOf(), slideLevel == 2 && h.level == 1)
                raw += cur
                first = false
            } else {
                if (cur == null) { cur = Triple("", mutableListOf(), false); raw += cur; first = false }
                cur.second += if (b is Block.Heading) Block.Para("**${b.text}**") else b
            }
        }
        if (raw.isEmpty()) raw += Triple("Presentasi", mutableListOf(), true)
        val slides = mutableListOf<SlideData>()
        raw.forEachIndexed { idx, (title, body, explicitTitle) ->
            val onlyPlain = body.all { it is Block.Para }
            val isTitle = explicitTitle || (idx == 0 && onlyPlain && body.size <= 2 && title.isNotBlank())
            if (isTitle) { slides += SlideData(title, body, true); return@forEachIndexed }
            // Bagi slide yang terlalu panjang.
            var page = mutableListOf<Block>()
            var lines = 0
            var part = 1
            fun flush() {
                val t = if (part == 1) title else "$title (lanjutan)"
                slides += SlideData(t.ifBlank { "Slide ${slides.size + 1}" }, page, false)
                page = mutableListOf(); lines = 0; part++
            }
            for (b in body) {
                val l = lineEstimate(b)
                if (lines + l > 11 && page.isNotEmpty()) flush()
                page += b; lines += l
            }
            if (page.isNotEmpty() || part == 1) flush()
        }
        return slides.take(40)
    }

    private fun aRuns(runs: List<Run>, sz: Int, forceBold: Boolean = false, forceItalic: Boolean = false): String {
        val sb = StringBuilder()
        for (r in runs) {
            if (r.text.isEmpty()) continue
            sb.append("<a:r><a:rPr lang=\"id-ID\" sz=\"$sz\"")
            if (r.bold || forceBold) sb.append(" b=\"1\"")
            if (r.italic || forceItalic) sb.append(" i=\"1\"")
            sb.append(" dirty=\"0\">")
            if (r.code) sb.append("<a:latin typeface=\"Consolas\"/><a:cs typeface=\"Consolas\"/>")
            sb.append("</a:rPr><a:t>").append(esc(r.text)).append("</a:t></a:r>")
        }
        return sb.toString()
    }

    private fun slidePara(b: Block, sz: Int): String = when (b) {
        is Block.Bullet -> "<a:p>" + (if (b.level > 0) "<a:pPr lvl=\"${b.level.coerceAtMost(3)}\"/>" else "") + aRuns(inlineRuns(b.text), sz) + "</a:p>"
        is Block.Numbered -> "<a:p><a:pPr marL=\"${342900 + b.level * 342900}\" indent=\"-342900\"><a:buFont typeface=\"+mj-lt\"/>" +
            "<a:buAutoNum type=\"arabicPeriod\" startAt=\"${b.num.coerceAtLeast(1)}\"/></a:pPr>" + aRuns(inlineRuns(b.text), sz) + "</a:p>"
        is Block.Para -> "<a:p><a:pPr marL=\"0\" indent=\"0\"><a:buNone/></a:pPr>" + aRuns(inlineRuns(b.text), sz) + "</a:p>"
        is Block.Quote -> "<a:p><a:pPr marL=\"0\" indent=\"0\"><a:buNone/></a:pPr>" + aRuns(inlineRuns(b.text), sz, forceItalic = true) + "</a:p>"
        is Block.Code -> b.lines.joinToString("") { l ->
            "<a:p><a:pPr marL=\"0\" indent=\"0\"><a:buNone/></a:pPr>" + aRuns(listOf(Run(l.ifEmpty { " " }, code = true)), (sz * 0.8).toInt()) + "</a:p>"
        }
        is Block.Table -> b.rows.joinToString("") { row ->
            "<a:p><a:pPr marL=\"0\" indent=\"0\"><a:buNone/></a:pPr>" + aRuns(listOf(Run(row.joinToString("  |  "))), sz) + "</a:p>"
        }
        is Block.Heading -> "<a:p><a:pPr marL=\"0\" indent=\"0\"><a:buNone/></a:pPr>" + aRuns(inlineRuns(b.text), sz, forceBold = true) + "</a:p>"
        is Block.Rule -> ""
    }

    private const val GRP = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>" +
        "<p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>"
    private const val NS_ALL = "xmlns:a=\"$NS_A\" xmlns:r=\"$NS_R\" xmlns:p=\"$NS_P\""

    private fun slideXml(s: SlideData): String {
        val sb = StringBuilder(XML + "<p:sld $NS_ALL><p:cSld><p:spTree>$GRP")
        val titleXfrm = if (s.isTitle)
            "<a:xfrm><a:off x=\"1066800\" y=\"2057400\"/><a:ext cx=\"10058400\" cy=\"1371600\"/></a:xfrm>" else ""
        val titleSz = if (s.isTitle) 4800 else if (s.title.length > 60) 2800 else 3600
        sb.append("<p:sp><p:nvSpPr><p:cNvPr id=\"2\" name=\"Title 1\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr><p:ph type=\"title\"/></p:nvPr></p:nvSpPr>")
        sb.append("<p:spPr>$titleXfrm</p:spPr><p:txBody><a:bodyPr><a:normAutofit/></a:bodyPr><a:lstStyle/>")
        sb.append("<a:p>")
        if (s.isTitle) sb.append("<a:pPr algn=\"ctr\"/>")
        sb.append(aRuns(listOf(Run(s.title.ifBlank { " " })), titleSz))
        sb.append("</a:p></p:txBody></p:sp>")
        if (s.body.isNotEmpty()) {
            val total = s.body.sumOf { lineEstimate(it) }
            val sz = when { s.isTitle -> 2400; total <= 6 -> 2400; total <= 9 -> 2000; else -> 1800 }
            val xfrm = if (s.isTitle)
                "<a:xfrm><a:off x=\"1066800\" y=\"3581400\"/><a:ext cx=\"10058400\" cy=\"1143000\"/></a:xfrm>" else ""
            sb.append("<p:sp><p:nvSpPr><p:cNvPr id=\"3\" name=\"Content 2\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr><p:ph idx=\"1\"/></p:nvPr></p:nvSpPr>")
            sb.append("<p:spPr>$xfrm</p:spPr><p:txBody><a:bodyPr><a:normAutofit/></a:bodyPr><a:lstStyle/>")
            if (s.isTitle) {
                sb.append(s.body.joinToString("") { b ->
                    val text = if (b is Block.Para) b.text else ""
                    "<a:p><a:pPr marL=\"0\" indent=\"0\" algn=\"ctr\"><a:buNone/></a:pPr>" + aRuns(inlineRuns(text), sz) + "</a:p>"
                })
            } else {
                sb.append(s.body.joinToString("") { slidePara(it, sz) })
            }
            sb.append("</p:txBody></p:sp>")
        }
        sb.append("</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>")
        return sb.toString()
    }

    private fun lvlStyle(n: Int, sz: Int): String {
        val marL = 342900 + (n - 1) * 342900
        val ch = if (n % 2 == 1) "•" else "–"
        return "<a:lvl${n}pPr marL=\"$marL\" indent=\"-342900\" algn=\"l\" defTabSz=\"914400\" rtl=\"0\" eaLnBrk=\"1\" latinLnBrk=\"0\" hangingPunct=\"1\">" +
            "<a:lnSpc><a:spcPct val=\"100000\"/></a:lnSpc><a:spcBef><a:spcPts val=\"900\"/></a:spcBef>" +
            "<a:buClr><a:schemeClr val=\"accent1\"/></a:buClr><a:buFont typeface=\"Arial\"/><a:buChar char=\"$ch\"/>" +
            "<a:defRPr sz=\"$sz\" kern=\"1200\"><a:solidFill><a:schemeClr val=\"tx1\"/></a:solidFill>" +
            "<a:latin typeface=\"+mn-lt\"/><a:ea typeface=\"+mn-ea\"/><a:cs typeface=\"+mn-cs\"/></a:defRPr></a:lvl${n}pPr>"
    }

    private fun placeholder(id: Int, name: String, ph: String, xfrm: String?, prompt: String): String =
        "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$name\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr>$ph</p:nvPr></p:nvSpPr>" +
            "<p:spPr>" + (xfrm ?: "") + (if (xfrm != null) "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>" else "") + "</p:spPr>" +
            "<p:txBody><a:bodyPr vert=\"horz\" lIns=\"91440\" tIns=\"45720\" rIns=\"91440\" bIns=\"45720\" rtlCol=\"0\" anchor=\"${if (ph.contains("title")) "ctr" else "t"}\"><a:normAutofit/></a:bodyPr>" +
            "<a:lstStyle/><a:p><a:r><a:rPr lang=\"id-ID\"/><a:t>$prompt</a:t></a:r></a:p></p:txBody></p:sp>"

    private fun pptxMaster(): String {
        val titleXfrm = "<a:xfrm><a:off x=\"838200\" y=\"365125\"/><a:ext cx=\"10515600\" cy=\"1100000\"/></a:xfrm>"
        val bodyXfrm = "<a:xfrm><a:off x=\"838200\" y=\"1690688\"/><a:ext cx=\"10515600\" cy=\"4486275\"/></a:xfrm>"
        val accent = "<p:sp><p:nvSpPr><p:cNvPr id=\"4\" name=\"Accent Bar\"/><p:cNvSpPr/><p:nvPr userDrawn=\"1\"/></p:nvSpPr>" +
            "<p:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"228600\" cy=\"6858000\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>" +
            "<a:solidFill><a:schemeClr val=\"accent1\"/></a:solidFill><a:ln><a:noFill/></a:ln></p:spPr>" +
            "<p:txBody><a:bodyPr rtlCol=\"0\" anchor=\"ctr\"/><a:lstStyle/><a:p><a:endParaRPr lang=\"id-ID\"/></a:p></p:txBody></p:sp>"
        val bodyStyle = (1..5).joinToString("") { lvlStyle(it, when (it) { 1 -> 2400; 2 -> 2000; else -> 1800 }) }
        return XML + "<p:sldMaster $NS_ALL><p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg><p:spTree>$GRP" +
            accent +
            placeholder(2, "Title Placeholder 1", "<p:ph type=\"title\"/>", titleXfrm, "Klik untuk mengubah judul") +
            placeholder(3, "Text Placeholder 2", "<p:ph type=\"body\" idx=\"1\"/>", bodyXfrm, "Klik untuk mengubah teks") +
            "</p:spTree></p:cSld>" +
            "<p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>" +
            "<p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst>" +
            "<p:txStyles><p:titleStyle><a:lvl1pPr algn=\"l\" defTabSz=\"914400\" rtl=\"0\" eaLnBrk=\"1\" latinLnBrk=\"0\" hangingPunct=\"1\">" +
            "<a:lnSpc><a:spcPct val=\"90000\"/></a:lnSpc><a:spcBef><a:spcPct val=\"0\"/></a:spcBef><a:buNone/>" +
            "<a:defRPr sz=\"3600\" b=\"1\" kern=\"1200\"><a:solidFill><a:schemeClr val=\"tx2\"/></a:solidFill>" +
            "<a:latin typeface=\"+mj-lt\"/><a:ea typeface=\"+mj-ea\"/><a:cs typeface=\"+mj-cs\"/></a:defRPr></a:lvl1pPr></p:titleStyle>" +
            "<p:bodyStyle>$bodyStyle</p:bodyStyle>" +
            "<p:otherStyle><a:defPPr><a:defRPr lang=\"id-ID\"/></a:defPPr></p:otherStyle></p:txStyles></p:sldMaster>"
    }

    private fun pptxLayout(): String =
        XML + "<p:sldLayout $NS_ALL type=\"obj\" preserve=\"1\"><p:cSld name=\"Judul dan Konten\"><p:spTree>$GRP" +
            placeholder(2, "Title 1", "<p:ph type=\"title\"/>", null, "Klik untuk mengubah judul") +
            placeholder(3, "Content Placeholder 2", "<p:ph idx=\"1\"/>", null, "Klik untuk mengubah teks") +
            "</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"

    private fun pptxTheme(): String {
        val fills = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>".repeat(3)
        val lns = listOf(6350, 12700, 19050).joinToString("") {
            "<a:ln w=\"$it\" cap=\"flat\" cmpd=\"sng\" algn=\"ctr\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:prstDash val=\"solid\"/></a:ln>"
        }
        val effects = "<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)
        fun font(tag: String) = "<a:$tag><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:$tag>"
        return XML + "<a:theme xmlns:a=\"$NS_A\" name=\"LNConnect\"><a:themeElements>" +
            "<a:clrScheme name=\"LNConnect\">" +
            "<a:dk1><a:srgbClr val=\"1A1A1A\"/></a:dk1><a:lt1><a:srgbClr val=\"FFFFFF\"/></a:lt1>" +
            "<a:dk2><a:srgbClr val=\"0B5D45\"/></a:dk2><a:lt2><a:srgbClr val=\"EAF4EF\"/></a:lt2>" +
            "<a:accent1><a:srgbClr val=\"0E8A64\"/></a:accent1><a:accent2><a:srgbClr val=\"2F6DB5\"/></a:accent2>" +
            "<a:accent3><a:srgbClr val=\"E39B1B\"/></a:accent3><a:accent4><a:srgbClr val=\"C8452F\"/></a:accent4>" +
            "<a:accent5><a:srgbClr val=\"7B5EA7\"/></a:accent5><a:accent6><a:srgbClr val=\"5C6B66\"/></a:accent6>" +
            "<a:hlink><a:srgbClr val=\"0B63CE\"/></a:hlink><a:folHlink><a:srgbClr val=\"6B4E9B\"/></a:folHlink></a:clrScheme>" +
            "<a:fontScheme name=\"LNConnect\">${font("majorFont")}${font("minorFont")}</a:fontScheme>" +
            "<a:fmtScheme name=\"LNConnect\"><a:fillStyleLst>$fills</a:fillStyleLst><a:lnStyleLst>$lns</a:lnStyleLst>" +
            "<a:effectStyleLst>$effects</a:effectStyleLst><a:bgFillStyleLst>$fills</a:bgFillStyleLst></a:fmtScheme>" +
            "</a:themeElements></a:theme>"
    }

    fun pptx(markdown: String): ByteArray {
        val slides = buildSlides(markdown)
        val ct = StringBuilder(XML + "<Types xmlns=\"$NS_CT\">")
        ct.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        ct.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        ct.append("<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>")
        ct.append("<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>")
        ct.append("<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>")
        ct.append("<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>")
        slides.indices.forEach { i ->
            ct.append("<Override PartName=\"/ppt/slides/slide${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
        }
        ct.append("</Types>")

        val relBase = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val pres = StringBuilder(XML + "<p:presentation $NS_ALL saveSubsetFonts=\"1\">")
        pres.append("<p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>")
        slides.indices.forEach { i -> pres.append("<p:sldId id=\"${256 + i}\" r:id=\"rId${i + 2}\"/>") }
        pres.append("</p:sldIdLst><p:sldSz cx=\"12192000\" cy=\"6858000\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>")

        val presRels = listOf(Triple("rId1", "$relBase/slideMaster", "slideMasters/slideMaster1.xml")) +
            slides.indices.map { Triple("rId${it + 2}", "$relBase/slide", "slides/slide${it + 1}.xml") } +
            Triple("rId${slides.size + 2}", "$relBase/theme", "theme/theme1.xml")

        val entries = mutableListOf<Pair<String, String>>()
        entries += "[Content_Types].xml" to ct.toString()
        entries += "_rels/.rels" to rels(Triple("rId1", REL_DOC, "ppt/presentation.xml"))
        entries += "ppt/presentation.xml" to pres.toString()
        entries += "ppt/_rels/presentation.xml.rels" to rels(*presRels.toTypedArray())
        entries += "ppt/slideMasters/slideMaster1.xml" to pptxMaster()
        entries += "ppt/slideMasters/_rels/slideMaster1.xml.rels" to rels(
            Triple("rId1", "$relBase/slideLayout", "../slideLayouts/slideLayout1.xml"),
            Triple("rId2", "$relBase/theme", "../theme/theme1.xml")
        )
        entries += "ppt/slideLayouts/slideLayout1.xml" to pptxLayout()
        entries += "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to rels(Triple("rId1", "$relBase/slideMaster", "../slideMasters/slideMaster1.xml"))
        entries += "ppt/theme/theme1.xml" to pptxTheme()
        slides.forEachIndexed { i, s ->
            entries += "ppt/slides/slide${i + 1}.xml" to slideXml(s)
            entries += "ppt/slides/_rels/slide${i + 1}.xml.rels" to rels(Triple("rId1", "$relBase/slideLayout", "../slideLayouts/slideLayout1.xml"))
        }
        return zip(entries)
    }
}
