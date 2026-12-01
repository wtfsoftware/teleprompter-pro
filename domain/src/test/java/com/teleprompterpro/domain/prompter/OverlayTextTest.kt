package com.teleprompterpro.domain.prompter

import com.teleprompterpro.domain.text.Segment
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayTextTest {

    private val segments = listOf(
        Segment(index = 0, text = "раз"),
        Segment(index = 1, text = "два три"),
        Segment(index = 2, text = "четыре"),
    )

    @Test
    fun `склейка через перенос строки и стартовые offsets`() {
        val (text, starts) = joinSegmentsForOverlay(segments)
        assertEquals("раз\nдва три\nчетыре", text)
        assertEquals(listOf(0, 4, 12), starts.toList())
    }

    @Test
    fun `диапазон среднего сегмента не включает перенос строки`() {
        val (_, starts) = joinSegmentsForOverlay(segments)
        // "два три" занимает [4, 11), символ '\n' на 11 — не входит.
        assertEquals(4 to 11, segmentRange(starts, 18, 1))
    }

    @Test
    fun `диапазон последнего сегмента до конца текста`() {
        val (_, starts) = joinSegmentsForOverlay(segments)
        assertEquals(12 to 18, segmentRange(starts, 18, 2))
    }

    @Test
    fun `диапазон первого сегмента`() {
        val (_, starts) = joinSegmentsForOverlay(segments)
        assertEquals(0 to 3, segmentRange(starts, 18, 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `индекс вне списка сегментов отклоняется`() {
        segmentRange(intArrayOf(0), 5, 1)
    }
}
