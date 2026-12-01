package com.teleprompterpro.domain.model

import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.RemoteCommand
import com.teleprompterpro.domain.text.Segment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Геттеры дата-классов PIT видит только через property-доступ (equals читает поля
 * напрямую) — пиним каждый ненулевыми значениями, иначе NO_COVERAGE-мутанты бессмертны.
 */
class ModelsTest {

    @Test
    fun `script fields`() {
        val s = Script(id = 7L, folderId = 3L, title = "Заголовок", body = "Тело", lastSegmentIndex = 2, updatedAt = 9L)
        assertEquals(7L, s.id)
        assertEquals(3L, s.folderId)
        assertEquals("Заголовок", s.title)
        assertEquals("Тело", s.body)
        assertEquals(2, s.lastSegmentIndex)
        assertEquals(9L, s.updatedAt)
    }

    @Test
    fun `folder fields`() {
        val f = Folder(id = 4L, name = "Папка")
        assertEquals(4L, f.id)
        assertEquals("Папка", f.name)
    }

    @Test
    fun `segment and jump carry their index`() {
        assertEquals(5, Segment(index = 5, text = "текст").index)
        assertEquals(3, RemoteCommand.Jump(index = 3).index)
    }

    @Test
    fun `key action label is set`() {
        assertEquals("Пуск/пауза", KeyAction.PLAY_PAUSE.label)
    }

    @Test
    fun `profile invert defaults to false`() {
        assertFalse(ReadingProfile(name = "p").invert)
        assertTrue(ReadingProfile(name = "p", invert = true).invert)
    }
}
