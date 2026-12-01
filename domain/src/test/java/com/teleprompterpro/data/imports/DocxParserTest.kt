package com.teleprompterpro.data.imports

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocxParserTest {

    private fun docxBytes(documentXml: String?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            if (documentXml != null) {
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write(documentXml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write("x".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    @Test
    fun `extracts paragraphs entities br and tab`() {
        val xml = "<w:document><w:body>" +
            "<w:p><w:r><w:t>Привет &amp; &lt;мир&gt;</w:t></w:r>" +
            "<w:r><w:tab/></w:r><w:r><w:t>конец</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t>вторая &#8364;</w:t></w:r></w:p>" +
            "</w:body></w:document>"
        val text = DocxParser.parse(ByteArrayInputStream(docxBytes(xml)))
        assertEquals("Привет & <мир>\tконец\n\nвторая €", text)
    }

    @Test
    fun `w-br becomes line break`() {
        val xml = "<w:p><w:r><w:t>а</w:t><w:br/><w:t>б</w:t></w:r></w:p>"
        assertEquals(
            "а\nб",
            DocxParser.parse(ByteArrayInputStream(docxBytes(xml))),
        )
    }

    @Test(expected = DocxParser.DocxException::class)
    fun `missing document xml throws`() {
        DocxParser.parse(ByteArrayInputStream(docxBytes(null)))
    }

    @Test(expected = DocxParser.DocxException::class)
    fun `document over size limit throws`() {
        val xml = "<w:p><w:r><w:t>${"длинный ".repeat(100)}</w:t></w:r></w:p>"
        DocxParser.parse(ByteArrayInputStream(docxBytes(xml)), maxBytes = 64)
    }

    @Test
    fun `document at exact size limit is accepted`() {
        val xml = "<w:p><w:r><w:t>текст</w:t></w:r></w:p>"
        val size = xml.toByteArray(Charsets.UTF_8).size.toLong()
        assertEquals("текст", DocxParser.parse(ByteArrayInputStream(docxBytes(xml)), maxBytes = size))
    }
}
