package com.teleprompterpro.data.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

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
}
