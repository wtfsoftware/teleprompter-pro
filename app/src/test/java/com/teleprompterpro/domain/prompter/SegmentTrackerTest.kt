package com.teleprompterpro.domain.prompter

import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentTrackerTest {

    private val texts = listOf(
        "вступительное слово ведущего к лекции",
        "сегодня мы подробно разберем один вопрос",
        "второй раздел лекции содержит примеры",
        "заключительные выводы и спасибо за внимание",
    )

    private fun tracker(glossary: List<String> = emptyList()) =
        SegmentTracker(texts, glossary)

    @Test
    fun `exact utterances advance the anchor in order`() {
        val t = tracker()
        assertEquals(1, t.offer(texts[1], nowMs = 1_000))
        assertEquals(2, t.offer(texts[2], nowMs = 9_000))
    }

    @Test
    fun `case punctuation and ё do not matter`() {
        val t = tracker()
        assertEquals(1, t.offer("СЕГОДНЯ, мы подробно... разберём ОДИН вопрос!", nowMs = 1_000))
    }

    @Test
    fun `garbage does not move the anchor`() {
        val t = tracker()
        assertEquals(null, t.offer("щщщ щщ-щщ", nowMs = 1_000))
        assertEquals(0, t.index)
    }

    @Test
    fun `anchor never moves back`() {
        val t = tracker()
        t.offer(texts[2], nowMs = 1_000)
        assertEquals(2, t.index)
        assertEquals(null, t.offer(texts[0], nowMs = 2_000))
        assertEquals(null, t.offer(texts[1], nowMs = 3_000))
        assertEquals(2, t.index)
    }

    @Test
    fun `glossary term rescues a short utterance below threshold`() {
        // "гравитация" vs "термин гравитация в физике": sim 0.385 < 0.40, +0.08 за термин -> принято.
        val segs = listOf("вступление к лекции про историю", "термин гравитация в физике")
        val without = SegmentTracker(segs)
        val with = SegmentTracker(segs, glossary = listOf("Гравитация"))
        assertEquals(null, without.offer("гравитация", nowMs = 1_000))
        assertEquals(1, with.offer("гравитация", nowMs = 1_000))
    }

    @Test
    fun `window limits how far the anchor can jump`() {
        val t = SegmentTracker(texts, window = 2)
        // Из индекса 0 видно только 1..2; текст сегмента 3 вне окна.
        assertEquals(null, t.offer(texts[3], nowMs = 1_000))
        assertEquals(2, t.offer(texts[2], nowMs = 2_000))
    }

    @Test
    fun `wpm estimated from anchor transitions`() {
        val segs = listOf(
            "первый сегмент",
            "второй сегмент лекции",
            "раз два три четыре пять шесть семь восемь девять десять",
        )
        val t = SegmentTracker(segs)
        assertEquals(null, t.offer(segs[1], nowMs = 1_000)?.let { t.estimatedWpm })
        // Якорь 1->2: 10 слов за 12 с => 50 слов/мин.
        assertEquals(2, t.offer(segs[2], nowMs = 13_000))
        assertEquals(50, t.estimatedWpm)
    }

    @Test
    fun `resetTo reopens the window from the manual anchor`() {
        val t = tracker()
        assertEquals(2, t.offer(texts[2], nowMs = 1_000))
        t.resetTo(0)
        assertEquals(1, t.offer(texts[1], nowMs = 2_000))
    }
}
