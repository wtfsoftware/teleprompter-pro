package com.teleprompterpro.data.backup

import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.defaultKeyMap
import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.model.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupTest {

    private val scripts = listOf(
        Script(id = 5, title = "Привет\tмир\nвторая", body = "Первый абзац.\nВторой."),
        Script(id = 9, title = "Empty", body = ""),
    )
    private val profiles = listOf(
        ReadingProfile(name = "Основной"),
        ReadingProfile(name = "Сцена", mirror = MirrorMode.X, wpm = 170, cueLine = 0.4f, breathMs = 700),
    )

    @Test
    fun `round trip preserves scripts and settings`() {
        val keyMap = defaultKeyMap + (KeyAction.SPEED_UP to 123)
        val out = ByteArrayOutputStream()
        Backup.write(out, scripts, profiles, "Сцена", listOf("Термин", "Имя"), keyMap)

        val read = Backup.read(ByteArrayInputStream(out.toByteArray()))
        // id при импорте новые — сравниваем заголовок (с табуляцией/переносом в теле имени) и тело.
        assertEquals(
            listOf("Привет мир вторая" to "Первый абзац.\nВторой.", "Empty" to ""),
            read.scripts.map { it.title to it.body },
        )
        assertEquals(profiles, read.profiles)
        assertEquals("Сцена", read.activeProfileName)
        assertEquals(listOf("Термин", "Имя"), read.glossary)
        assertEquals(123, read.keyMap?.get(KeyAction.SPEED_UP))
    }

    @Test
    fun `foreign zip is rejected`() {
        val empty = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(empty).apply { putNextEntry(java.util.zip.ZipEntry("readme.txt")); closeEntry() }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.read(ByteArrayInputStream(empty.toByteArray()))
        }
    }

    @Test
    fun `blank-only manifest is not a backup`() {
        // Пустые строки в library.tsv не должны «оживить» манифест: иначе копия-пустышка пройдёт require.
        val zip = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(zip).use {
            it.putNextEntry(java.util.zip.ZipEntry("library.tsv"))
            it.write("\n \n".toByteArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.read(ByteArrayInputStream(zip.toByteArray()))
        }
    }

    @Test
    fun `blank settings entries are dropped`() {
        val out = ByteArrayOutputStream()
        Backup.write(out, scripts, profiles, "", listOf("Альфа", "", "Бета"), defaultKeyMap)
        val read = Backup.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(null, read.activeProfileName)
        assertEquals(listOf("Альфа", "Бета"), read.glossary)
    }
}
