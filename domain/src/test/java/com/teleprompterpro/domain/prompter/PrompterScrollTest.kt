package com.teleprompterpro.domain.prompter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrompterScrollTest {

    // tops: 0, 100, 200; высоты 100px, 10 слов => 10 px/слово; contentHeight 300.
    private fun scroll(
        pauses: List<Int> = listOf(0, 0, 0),
        factors: List<Float> = listOf(1f, 1f, 1f),
        breathMs: Int = 0,
    ) = PrompterScroll(
        tops = listOf(0f, 100f, 200f),
        heights = listOf(100f, 100f, 100f),
        words = listOf(10, 10, 10),
        pauseBeforeMs = pauses,
        speedFactors = factors,
        contentHeight = 300f,
        breathMs = breathMs,
    )

    @Test
    fun `moves proportionally to wpm`() {
        val s = scroll()
        // 120 wpm = 2 слова/с, 10 px/слово => 20 px/с.
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(1_000f, 120))
        assertEquals(20f, s.pos, 1e-4f)
    }

    @Test
    fun `speed factor scales movement`() {
        val fast = scroll(factors = listOf(1.5f, 1f, 1f))
        fast.advance(1_000f, 120)
        assertEquals(30f, fast.pos, 1e-4f)
    }

    @Test
    fun `segment boundary stops and resumes after tag pause`() {
        val s = scroll(pauses = listOf(0, 1_500, 0))
        s.advance(6_000f, 120) // pos=120 >= tops[1]=100
        assertEquals(1, s.index)
        val posAtBoundary = s.pos
        assertEquals(PrompterScroll.Tick.PAUSED, s.advance(1_000f, 120))
        assertEquals(posAtBoundary, s.pos, 1e-4f)
        assertEquals(PrompterScroll.Tick.PAUSED, s.advance(500f, 120))
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(600f, 120))
        assertTrue(s.pos > posAtBoundary)
    }

    @Test
    fun `breath pause applies when tag pause absent`() {
        val s = scroll(breathMs = 400)
        s.advance(6_000f, 120) // пересечение tops[1]
        assertEquals(PrompterScroll.Tick.PAUSED, s.advance(400f, 120))
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(100f, 120))
    }

    @Test
    fun `tag pause overrides breath and lasts its full length`() {
        val s = scroll(pauses = listOf(0, 1_000, 0), breathMs = 400)
        s.advance(6_000f, 120)
        repeat(4) { assertEquals(PrompterScroll.Tick.PAUSED, s.advance(200f, 120)) }
        // 4*200=800 < 1000 — всё ещё пауза; на 1000-й мс пауза заканчивается.
        assertEquals(PrompterScroll.Tick.PAUSED, s.advance(200f, 120))
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(200f, 120))
    }

    @Test
    fun `seek positions at segment top and clears state`() {
        val s = scroll()
        s.advance(6_000f, 120)
        s.seek(0)
        assertEquals(0f, s.pos, 1e-4f)
        assertEquals(0, s.index)
        assertFalse(s.finished)
        s.seek(2)
        assertEquals(200f, s.pos, 1e-4f)
        s.seek(99) // кламп к последнему
        assertEquals(2, s.index)
    }

    @Test
    fun `finish at content end and stays finished`() {
        val s = scroll()
        s.seek(2) // pos=200
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(3_000f, 120)) // +60 => 260
        assertEquals(PrompterScroll.Tick.FINISHED, s.advance(3_000f, 120)) // 320 >= 300
        assertTrue(s.finished)
        val pos = s.pos
        assertEquals(PrompterScroll.Tick.FINISHED, s.advance(1_000f, 120))
        assertEquals(pos, s.pos, 1e-4f)
    }

    @Test
    fun `segment tick fires exactly at segment top`() {
        val s = scroll()
        // 20 px/с: на 5000-й мс pos == tops[1] == 100 ровно, не «чуть больше».
        assertEquals(PrompterScroll.Tick.SEGMENT, s.advance(5_000f, 120))
        assertEquals(1, s.index)
    }

    @Test
    fun `content height reached exactly finishes`() {
        val s = scroll()
        s.seek(2) // pos=200
        assertEquals(PrompterScroll.Tick.FINISHED, s.advance(5_000f, 120)) // +100 => ровно 300
        assertTrue(s.finished)
    }

    @Test
    fun `zero height and zero wpm never produce NaN`() {
        val s = PrompterScroll(
            tops = listOf(0f, 100f),
            heights = listOf(0f, 100f),
            words = listOf(0, 10),
            pauseBeforeMs = listOf(0, 0),
            speedFactors = listOf(1f, 1f),
            contentHeight = 200f,
        )
        s.advance(16f, 0)
        assertEquals(0f, s.pos, 1e-4f)
        assertFalse(s.finished)
    }

    @Test
    fun `wordCount counts words not spaces`() {
        assertEquals(0, wordCount("   \n "))
        assertEquals(3, wordCount(" раз  два \t три\n"))
        // CJK без пробелов: 6 иероглифов = 3 слова (chars/2); до фикса zh-сегмент = «1 слово»
        assertEquals(3, wordCount("今天天气很好"))
        assertEquals(3, wordCount("今天 hello 天气"))
    }

    @Test
    fun `voice target chases at boost speed then reverts to normal`() {
        val s = scroll()
        s.setVoiceTarget(2)
        // Норма 20 px/с; в догонке 2.5x => 50 px/с.
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(1_000f, 120))
        assertEquals(50f, s.pos, 1e-4f)
        s.advance(3_000f, 120) // pos=200 — цель достигнута
        val atTarget = s.pos
        s.advance(1_000f, 120)
        assertEquals(atTarget + 20f, s.pos, 1e-4f)
    }

    @Test
    fun `chase skips pauses at segment boundaries`() {
        val s = scroll(pauses = listOf(0, 1_500, 0))
        s.setVoiceTarget(2)
        assertEquals(PrompterScroll.Tick.SEGMENT, s.advance(3_000f, 120)) // pos=150 >= 100
        assertEquals(1, s.index)
        assertEquals(PrompterScroll.Tick.MOVED, s.advance(100f, 120)) // без PAUSED
    }

    @Test
    fun `voice target at current position is a no-op`() {
        val s = scroll()
        s.setVoiceTarget(0) // tops[0]=0, pos>=0 -> цель снимается на первом кадре
        s.advance(1_000f, 120)
        assertEquals(20f, s.pos, 1e-4f)
    }

    @Test
    fun `seek clears the voice target`() {
        val s = scroll()
        s.setVoiceTarget(2)
        s.seek(2)
        s.advance(1_000f, 120)
        assertEquals(220f, s.pos, 1e-4f) // обычная скорость, не 2.5x
    }

    @Test
    fun `voice target behind jumps back to the anchor segment`() {
        val s = scroll()
        s.seek(2) // pos=200
        s.setVoiceTarget(1) // спикер перечитывает — обратный переход прыжком
        assertEquals(1, s.index)
        assertEquals(100f, s.pos, 1e-4f)
        assertFalse(s.finished)
        // после прыжка — обычная вперёд-ходьба, погонки назад нет
        s.advance(1_000f, 120)
        assertEquals(120f, s.pos, 1e-4f)
    }

    @Test
    fun `voice target behind last anchor clamps and jumps to first`() {
        val s = scroll()
        s.seek(1)
        s.setVoiceTarget(-5) // кламп к 0
        assertEquals(0, s.index)
        assertEquals(0f, s.pos, 1e-4f)
    }

    @Test
    fun `clearing the voice target stops the chase`() {
        val s = scroll()
        s.setVoiceTarget(2)
        s.clearVoiceTarget()
        s.advance(1_000f, 120)
        assertEquals(20f, s.pos, 1e-4f) // обычная скорость, не 2.5x
    }
}
