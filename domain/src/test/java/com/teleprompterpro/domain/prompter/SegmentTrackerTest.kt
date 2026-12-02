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
    fun `hypothesis merged across sentences anchors each segment`() {
        // Kroko (EN) не режет гипотезу на коротких паузах: фразы копятся в одной.
        // Полнострочный Левенштейн размывает сходство ниже minScore и якорь
        // пропускает сегменты — найдено харнесом 2026-12-02 (en_events.tsv).
        val segs = listOf(
            "вступление программы",
            "голосовое отслеживание следует за речью автоматически",
            "пауза в три секунды останавливает прокрутку",
            "термины из словаря распознаются лучше",
        )
        val t = SegmentTracker(segs)
        assertEquals(1, t.offer(segs[1], nowMs = 5_000))
        assertEquals(2, t.offer("${segs[1]} ${segs[2]}", nowMs = 9_000))
        assertEquals(3, t.offer("${segs[1]} ${segs[2]} ${segs[3]}", nowMs = 13_000))
    }

    @Test
    fun `resetTo reopens the window from the manual anchor`() {
        val t = tracker()
        assertEquals(2, t.offer(texts[2], nowMs = 1_000))
        t.resetTo(0)
        assertEquals(1, t.offer(texts[1], nowMs = 2_000))
    }

    @Test
    fun `hypothesis normalizing to empty does nothing`() {
        val t = tracker()
        assertEquals(null, t.offer("... !!! ,,,", nowMs = 1_000))
        assertEquals(0, t.index)
    }

    @Test
    fun `equal candidates take the nearer segment`() {
        // Ничья по score: выигрывает первый (ближайший) кандидат, не последний.
        val dupes = listOf("старт", "один и тот же текст", "один и тот же текст")
        assertEquals(1, SegmentTracker(dupes).offer("один и тот же текст", nowMs = 1_000))
    }

    @Test
    fun `five character term is kept as bias`() {
        // sim("абвге ххх","абвге ууу") = 1-3/9 = 0.667 < minScore 0.70;
        // ровно 5-буквенный термин проходит фильтр (>=5) и +0.08 решает.
        val segs = listOf("стартовый сегмент вступления", "абвге ууу")
        val t = SegmentTracker(segs, glossary = listOf("АБВГЕ"), minScore = 0.70f)
        assertEquals(1, t.offer("абвге ххх", nowMs = 1_000))
    }

    @Test
    fun `term bonus is small and cannot carry a weak match`() {
        // Бонус ровно +0.08 за вхождение, не +1/0.08: слабое сходство остаётся отвергнутым.
        val segs = listOf("стартовый сегмент вступления", "абвге очень длинный сегмент с текстом")
        val t = SegmentTracker(segs, glossary = listOf("абвге"))
        assertEquals(null, t.offer("абвге", nowMs = 1_000))
    }

    @Test
    fun `anchor at t=0 seeds the estimate on the next gap`() {
        // prevMs==0 — реальный предыдущий якорь, а не страж -1.
        val segs = listOf("один два", "три четыре", "пять шесть семь")
        val t = SegmentTracker(segs)
        assertEquals(1, t.offer("три четыре", nowMs = 0))
        assertEquals(null, t.estimatedWpm)
        assertEquals(2, t.offer("пять шесть семь", nowMs = 4_000))
        assertEquals(45, t.estimatedWpm) // 3 слова за 4 с
    }

    @Test
    fun `gap 1000ms and sample 600 accepted then ema blends`() {
        val segs = listOf(
            "первый сегмент",
            "второй сегмент лекции",
            "раз два три четыре пять шесть семь восемь девять десять",
            "один два три четыре пять",
        )
        val t = SegmentTracker(segs)
        assertEquals(1, t.offer(segs[1], nowMs = 0))
        assertEquals(2, t.offer(segs[2], nowMs = 1_000))
        assertEquals(600, t.estimatedWpm) // границы включительно: 1000 мс и 600 слов/мин
        assertEquals(3, t.offer(segs[3], nowMs = 3_000))
        // EMA 600*0.7 + 150*0.3 = 465; подмена вычитания сложением (3000+1000) даёт 442.
        assertEquals(465, t.estimatedWpm)
    }

    @Test
    fun `sample of exactly 40 words per minute is accepted`() {
        val segs = listOf("первый", "второй сегмент", "третий четвёртый")
        val t = SegmentTracker(segs)
        assertEquals(1, t.offer("второй сегмент", nowMs = 0))
        assertEquals(2, t.offer("третий четвёртый", nowMs = 3_000))
        assertEquals(40, t.estimatedWpm) // 2 слова за 3 с
    }

    @Test
    fun `move with gap under 1000 ms yields no estimate`() {
        // Пауза 500 мс отбрасывается; при подмене вычитания сложением (1000+1500) фильтр пропускал бы.
        val segs = listOf("один", "два три", "четыре пять")
        val t = SegmentTracker(segs)
        assertEquals(1, t.offer("два три", nowMs = 1_000))
        assertEquals(2, t.offer("четыре пять", nowMs = 1_500))
        assertEquals(null, t.estimatedWpm)
    }

    @Test
    fun `offers past the last segment do not overflow the window`() {
        val t = tracker()
        assertEquals(3, t.offer(texts[3], nowMs = 1_000))
        assertEquals(null, t.offer(texts[3], nowMs = 2_000)) // окно за последним сегментом пусто
    }
}
