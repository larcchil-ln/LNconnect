package com.lnconnect.app

import com.lnconnect.app.data.media.AiFileKinds
import com.lnconnect.app.data.media.OfficeFiles
import com.lnconnect.app.ui.screens.ai.LnAiRich
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeFilesTest {
    private fun unzip(bytes: ByteArray): Map<String, String> {
        val out = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) { out[e.name] = z.readBytes().toString(Charsets.UTF_8); e = z.nextEntry }
        }
        return out
    }

    @Test
    fun docx_hasDocumentAndEscapesText() {
        val parts = unzip(OfficeFiles.docx("# Judul\n\nIsi **tebal** & <aman>\n\n- satu\n- dua"))
        assertEquals("[Content_Types].xml", parts.keys.first())
        val doc = parts.getValue("word/document.xml")
        assertTrue(doc.contains("Heading1"))
        assertTrue(doc.contains("&amp; &lt;aman&gt;"))
        assertTrue(doc.contains("<w:b/>"))
        assertTrue(parts.containsKey("word/styles.xml"))
    }

    @Test
    fun xlsx_numbersFormulasAndSheets() {
        val parts = unzip(OfficeFiles.xlsx("## Data\nNama,Qty,Total\nKopi,10,=B2*2\nKode,0812,x\n## Ringkas\nA\n1"))
        assertTrue(parts.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(parts.containsKey("xl/worksheets/sheet2.xml"))
        val s1 = parts.getValue("xl/worksheets/sheet1.xml")
        assertTrue(s1.contains("<f>B2*2</f>"))
        assertTrue(s1.contains("<c r=\"B2\"><v>10</v></c>"))
        // angka berawalan nol (kode/telepon) tetap teks
        assertTrue(s1.contains("t=\"inlineStr\"><is><t xml:space=\"preserve\">0812</t>"))
        assertTrue(parts.getValue("xl/workbook.xml").contains("name=\"Ringkas\""))
    }

    @Test
    fun xlsx_quotedCommaStaysInOneCell() {
        val sheets = OfficeFiles.parseSheets("Nama,Harga\n\"Teh, hijau\",12000")
        assertEquals(listOf("Teh, hijau", "12000"), sheets.first().rows[1])
    }

    @Test
    fun pptx_splitsSlidesPerHeading() {
        val parts = unzip(OfficeFiles.pptx("# Deck\nSubjudul\n\n## Satu\n- a\n- b\n\n## Dua\n1. x\n2. y"))
        assertTrue(parts.containsKey("ppt/slides/slide1.xml"))
        assertTrue(parts.containsKey("ppt/slides/slide3.xml"))
        assertFalse(parts.containsKey("ppt/slides/slide4.xml"))
        assertTrue(parts.getValue("ppt/presentation.xml").contains("sldId id=\"258\""))
    }

    @Test
    fun fileKinds_sanitizeAndMime() {
        assertEquals("laporan.docx", AiFileKinds.sanitize("laporan.doc"))
        assertEquals("a_b.txt", AiFileKinds.sanitize("a?b"))
        assertEquals("application/pdf", AiFileKinds.mime("x.pdf"))
        assertEquals("text/html", AiFileKinds.mime("index.html"))
        assertEquals(AiFileKinds.Kind.XLSX, AiFileKinds.kind("data.XLSX"))
    }

    @Test
    fun parse_findsFileBlockWithNestedCodeFence() {
        val fence = "`".repeat(4)
        val text = "Ini filenya:\n\n${fence}ln-file catatan.md\n# Judul\n```kotlin\nfun a()\n```\n${fence}\n\nSelesai."
        val parts = LnAiRich.parse(text)
        val file = parts.filterIsInstance<LnAiRich.Part.File>().single()
        assertEquals("catatan.md", file.name)
        assertTrue(file.complete)
        assertTrue(file.content.contains("fun a()"))
        assertEquals(2, parts.filterIsInstance<LnAiRich.Part.Text>().size)
    }
}
