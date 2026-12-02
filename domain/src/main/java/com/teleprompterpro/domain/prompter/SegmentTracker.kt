package com.teleprompterpro.domain.prompter

import kotlin.math.roundToInt

/**
 * Голосовой якорь (§4): sliding-window fuzzy match гипотезы распознавания
 * по нормализованным сегментам. Якорь двигается только вперёд — откат назад
 * даёт только ручной тап. Словарь терминов добавляет вес сегментам, где
 * распознанный термин есть и в гипотезе (bias поверх ASR-hotwords).
 * Оценка темпа (EMA по переходам якоря) подстраивает WPM в голосовом режиме.
 */
class SegmentTracker(
    texts: List<String>,
    glossary: List<String> = emptyList(),
    private val window: Int = 8,
    private val minScore: Float = 0.40f,
) {
    private val normalized = texts.map(::normalizeForMatch)
    private val words = texts.map { wordCount(it) }
    // Термины сравниваются по префиксу (7 симв.) — ASR и текст расходятся в окончаниях.
    private val glossaryTerms = glossary
        .map(::normalizeForMatch)
        .filter { it.length >= 5 }
        .map { it.take(7) }
        .distinct()

    var index = 0
        private set

    /** Оценка реального темпа речи, слов/мин; null пока нет ни одного перехода. */
    var estimatedWpm: Int? = null
        private set

    private var lastAnchor = 0
    private var lastAnchorMs = -1L

    /** Ручное вмешательство (тап по сегменту, seek) — окно считается заново от [segmentIndex]. */
    fun resetTo(segmentIndex: Int) {
        index = segmentIndex.coerceIn(0, normalized.lastIndex)
        lastAnchor = index
        lastAnchorMs = -1L
    }

    /**
     * Очередная гипотеза (частичная или финальная) в момент [nowMs].
     * @return новый индекс якоря или null — движения нет.
     */
    fun offer(hypothesis: String, nowMs: Long): Int? {
        val norm = normalizeForMatch(hypothesis)
        if (norm.isEmpty()) return null
        var best = -1
        var bestScore = minScore
        for (j in (index + 1)..minOf(index + window, normalized.lastIndex)) {
            val target = normalized[j]
            // Речевой поток живёт дольше эндпоинта: модель склеивает соседние фразы в одну
            // гипотезу, префикс предыдущей размывает полнострочный Левенштейн. Сравниваем
            // хвост гипотезы (длина сегмента + 50% на перелёт речи во фразу следующую).
            val w = target.length + target.length / 2
            val spoken = if (norm.length > w) norm.substring(norm.length - w) else norm
            var score = similarity(spoken, target)
            if (glossaryTerms.isNotEmpty()) {
                score += glossaryTerms.count { norm.contains(it) && normalized[j].contains(it) } * 0.08f
            }
            if (score > bestScore) {
                bestScore = score
                best = j
            }
        }
        if (best < 0) return null
        index = best
        estimateWpm(best, nowMs)
        return best
    }

    private fun estimateWpm(anchor: Int, nowMs: Long) {
        val spokenWords = (lastAnchor + 1..anchor).sumOf { words[it] }
        val prevMs = lastAnchorMs
        lastAnchor = anchor
        lastAnchorMs = nowMs
        if (prevMs < 0 || spokenWords == 0 || nowMs - prevMs < 1_000) return
        val sample = spokenWords * 60_000.0 / (nowMs - prevMs)
        if (sample < 40 || sample > 600) return
        val prev = estimatedWpm
        estimatedWpm = if (prev == null) sample.roundToInt() else (prev * 0.7 + sample * 0.3).roundToInt()
    }
}
