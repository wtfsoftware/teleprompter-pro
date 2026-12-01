package com.teleprompterpro.data.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ImportFilesTest {

    @Test
    fun `docx detected by name and mime`() {
        assertTrue(ImportFiles.isDocx("Сценарий.DOCX", null))
        assertTrue(
            ImportFiles.isDocx(
                null,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            ),
        )
        assertFalse(ImportFiles.isDocx("текст.txt", "text/plain"))
    }

    @Test
    fun `txt read strips bom`() {
        val bytes = ("\uFEFF" + "привет").toByteArray(Charsets.UTF_8)
        assertEquals("привет", ImportFiles.read("a.txt", "text/plain", ByteArrayInputStream(bytes)))
    }

    @Test
    fun `text at exact size limit is accepted`() {
        val bytes = ByteArray(ImportFiles.MaxTextBytes.toInt())
        // Ровно на лимита не се хвърля; съдържанието тук е без значение (decoding на нули).
        assertEquals(ImportFiles.MaxTextBytes.toInt(), ImportFiles.read("big.txt", null, ByteArrayInputStream(bytes)).length)
    }

    @Test
    fun `docx dispatches to parser by file name`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write("<w:p><w:r><w:t>из docx</w:t></w:r></w:p>".toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        assertEquals("из docx", ImportFiles.read("ф.docx", null, ByteArrayInputStream(out.toByteArray())))
    }
}
