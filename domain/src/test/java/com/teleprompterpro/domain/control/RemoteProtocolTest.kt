package com.teleprompterpro.domain.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteProtocolTest {

    @Test
    fun `short label is untouched`() {
        assertEquals("первый сегмент вступления", RemoteProtocol.segmentLabel("  первый сегмент вступления "))
    }

    @Test
    fun `long label cuts at word boundary with ellipsis`() {
        val text = "сегодня мы подробно разберём очень длинный вопрос повестки дня"
        // maxLen=20: «сегодня мы подробно» = 19 симв., граница слова ровно в лимите.
        assertEquals("сегодня мы подробно…", RemoteProtocol.segmentLabel(text, maxLen = 20))
    }

    @Test
    fun `label without spaces cuts hard at maxLen`() {
        assertEquals("абвгдежз…", RemoteProtocol.segmentLabel("абвгдежзиклмно", maxLen = 8))
    }

    @Test
    fun `label of exactly maxLen is untouched`() {
        val text = "а".repeat(20)
        assertEquals(text, RemoteProtocol.segmentLabel(text, maxLen = 20))
    }

    @Test
    fun `space at half cuts hard, space above half cuts by word`() {
        // Пробел ровно на maxLen/2 — не «достаточно далеко», режем жёстко по maxLen.
        assertEquals("0123456789 abcdefghi…", RemoteProtocol.segmentLabel("0123456789 abcdefghijklmnop", maxLen = 20))
        // Пробел выше половины — режем по слову; подмена /2 на *2 прорезала бы лишние буквы.
        assertEquals("0123456789012…", RemoteProtocol.segmentLabel("0123456789012 остальной текст", maxLen = 20))
    }

    @Test
    fun `state json has exact keys and escapes`() {
        val json = RemoteProtocol.stateJson(
            playing = true,
            wpm = 140,
            active = 1,
            labels = listOf("привет \"мир\"", "раз\nдва"),
        )
        assertEquals(
            """{"playing":true,"wpm":140,"active":1,"labels":["привет \"мир\"","раз\nдва"]}""",
            json,
        )
    }

    @Test
    fun `parse commands including jump validation`() {
        assertEquals(RemoteCommand.TogglePlay, parseRemoteCmd("toggle", null))
        assertEquals(RemoteCommand.SpeedUp, parseRemoteCmd("up", null))
        assertEquals(RemoteCommand.SpeedDown, parseRemoteCmd("down", null))
        assertEquals(RemoteCommand.Restart, parseRemoteCmd("restart", null))
        assertEquals(RemoteCommand.Prev, parseRemoteCmd("prev", null))
        assertEquals(RemoteCommand.Next, parseRemoteCmd("next", null))
        assertEquals(RemoteCommand.Jump(4), parseRemoteCmd("jump", "4"))
        assertEquals(RemoteCommand.Jump(0), parseRemoteCmd("jump", "0")) // ноль валиден
        assertNull(parseRemoteCmd("jump", null))
        assertNull(parseRemoteCmd("jump", "-1"))
        assertNull(parseRemoteCmd("jump", "abc"))
        assertNull(parseRemoteCmd("shutdown", null))
    }
}
