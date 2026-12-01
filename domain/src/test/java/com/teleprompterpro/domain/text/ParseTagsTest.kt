package com.teleprompterpro.domain.text

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseTagsTest {

    @Test
    fun `splits sentences on punctuation`() {
        val segments = ParseTags.parse("Привет мир. Как дела? Хорошо!")
        assertEquals(
            listOf("Привет мир.", "Как дела?", "Хорошо!"),
            segments.map { it.text },
        )
        assertEquals(listOf(0, 0, 0), segments.map { it.pauseBeforeMs })
        assertEquals(listOf(1f, 1f, 1f), segments.map { it.speedFactor })
    }

    @Test
    fun `pause tag applies to next sentence only`() {
        val segments = ParseTags.parse("[ПАУЗА 3с] Первый. Второй.")
        assertEquals(3000, segments[0].pauseBeforeMs)
        assertEquals(0, segments[1].pauseBeforeMs)
        assertEquals("Первый.", segments[0].text)
    }

    @Test
    fun `pause supports decimal comma and default value`() {
        assertEquals(1500, ParseTags.parse("[ПАУЗА 1,5с] Текст.")[0].pauseBeforeMs)
        assertEquals(1500, ParseTags.parse("[ПАУЗА 1.5 сек] Текст.")[0].pauseBeforeMs)
        assertEquals(
            ParseTags.DefaultPauseMs,
            ParseTags.parse("[ПАУЗА] Текст.")[0].pauseBeforeMs,
        )
    }

    @Test
    fun `speed tags set factor of next sentence`() {
        val segments = ParseTags.parse("[УСКОРИТЬ] Быстро. Обычном. [ЗАМЕДЛИТЬ] Медленно.")
        assertEquals(ParseTags.FastFactor, segments[0].speedFactor)
        assertEquals(1f, segments[1].speedFactor)
        assertEquals(ParseTags.SlowFactor, segments[2].speedFactor)
    }

    @Test
    fun `multiple tags stack before one sentence`() {
        val segment = ParseTags.parse("[ПАУЗА 2с][ЗАМЕДЛИТЬ] Фраза.")[0]
        assertEquals(2000, segment.pauseBeforeMs)
        assertEquals(ParseTags.SlowFactor, segment.speedFactor)
    }

    @Test
    fun `tags are stripped from text`() {
        val text = ParseTags.parse("Начало. [ПАУЗА 1с] Конец.")[1].text
        assertEquals("Конец.", text)
    }

    @Test
    fun `blank line forces segment boundary`() {
        val segments = ParseTags.parse("Один\nДва\n\nТри.")
        assertEquals(2, segments.size)
        assertEquals("Один\nДва", segments[0].text)
        assertEquals("Три.", segments[1].text)
    }

    @Test
    fun `abbreviation inside sentence does not split`() {
        val segments = ParseTags.parse("Слово и.т.д внутри.")
        assertEquals(1, segments.size)
    }

    @Test
    fun `empty body gives no segments`() {
        assertEquals(0, ParseTags.parse("   \n\n ").size)
    }

    @Test
    fun `dangling trailing tag is dropped`() {
        val segments = ParseTags.parse("Текст. [ПАУЗА 5с]")
        assertEquals(1, segments.size)
        assertEquals(0, segments[0].pauseBeforeMs)
    }

    @Test
    fun `unparseable pause number falls back to default`() {
        // «1.2.3» проходит числовую часть тега, но не парсится в число -> дефолт, не 0.
        assertEquals(ParseTags.DefaultPauseMs, ParseTags.parse("[ПАУЗА 1.2.3с] Текст.")[0].pauseBeforeMs)
    }

    @Test
    fun `pause tag accepted in every ui language`() {
        assertEquals(3000, ParseTags.parse("[PAUSE 3s] Text.")[0].pauseBeforeMs)
        assertEquals(2500, ParseTags.parse("[Pause 2.5 seconds] Text.")[0].pauseBeforeMs)
        assertEquals(3000, ParseTags.parse("[PAUSA 3 s] Texto.")[0].pauseBeforeMs)
        assertEquals(3000, ParseTags.parse("[PAUSE 3 Sekunden] Text.")[0].pauseBeforeMs)
        assertEquals(1500, ParseTags.parse("[暂停1,5秒] 文本。")[0].pauseBeforeMs)
    }

    @Test
    fun `speed tags accepted in every ui language`() {
        assertEquals(ParseTags.FastFactor, ParseTags.parse("[SPEED UP] Go.")[0].speedFactor)
        assertEquals(ParseTags.SlowFactor, ParseTags.parse("[slow down] Go.")[0].speedFactor)
        assertEquals(ParseTags.FastFactor, ParseTags.parse("[ACELERAR] Texto.")[0].speedFactor)
        assertEquals(ParseTags.SlowFactor, ParseTags.parse("[DESACELERAR] Texto.")[0].speedFactor)
        assertEquals(ParseTags.FastFactor, ParseTags.parse("[ACCÉLÉRER] Texte.")[0].speedFactor)
        assertEquals(ParseTags.SlowFactor, ParseTags.parse("[RALENTIR] Texte.")[0].speedFactor)
        assertEquals(ParseTags.FastFactor, ParseTags.parse("[BESCHLEUNIGEN] Text.")[0].speedFactor)
        assertEquals(ParseTags.SlowFactor, ParseTags.parse("[VERLANGSAMEN] Text.")[0].speedFactor)
        assertEquals(ParseTags.FastFactor, ParseTags.parse("[加速] 前进。")[0].speedFactor)
        assertEquals(ParseTags.SlowFactor, ParseTags.parse("[减速] 前进。")[0].speedFactor)
    }
}
