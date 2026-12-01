package com.teleprompterpro.domain.text

import kotlin.math.roundToInt

/**
 * Сегмент-предложение — единица навигации/подсветки/матчинга (AGENTS.md §4).
 * [pauseBeforeMs] и [speedFactor] заданы тегами, стоявшими перед предложением.
 */
data class Segment(
    val index: Int,
    val text: String,
    val pauseBeforeMs: Int = 0,
    val speedFactor: Float = 1f,
)

/**
 * Парсер тела сценария: plain text + управляющие теги.
 * Теги действуют на ближайшее следующее предложение; несколько тегов накапливаются.
 * `[ПАУЗА]` без значения — [DefaultPauseMs]. Пустая строка — принудительная граница
 * сегмента. Висящие в конце текста теги отбрасываются (следующего предложения нет).
 */
object ParseTags {

    const val DefaultPauseMs = 1_000
    const val FastFactor = 1.5f
    const val SlowFactor = 0.7f

    private val FLAGS = RegexOption.IGNORE_CASE
    private val AnyTag = Regex(
        """\[\s*(?:ПАУЗА(?:\s*[\d.,]+\s*(?:секунд|сек|с))?|УСКОРИТЬ|ЗАМЕДЛИТЬ)\s*]""",
        FLAGS,
    )
    private val PauseNumber = Regex("""([\d.,]+)\s*(?:секунд|сек|с)""", FLAGS)
    private val FastTag = Regex("""\[\s*УСКОРИТЬ\s*]""", FLAGS)
    private val SlowTag = Regex("""\[\s*ЗАМЕДЛИТЬ\s*]""", FLAGS)
    private val SentenceEnd = Regex("""[.!?…]+["»)]*""")

    fun parse(body: String): List<Segment> {
        val normalized = body.replace("\r\n", "\n").replace('\r', '\n')
        val segments = mutableListOf<Segment>()
        var pendingPauseMs = 0
        var pendingFactor = 1f

        fun flush(chunk: String) {
            for (sentence in sentenceRanges(chunk)) {
                segments += Segment(segments.size, sentence, pendingPauseMs, pendingFactor)
                pendingPauseMs = 0
                pendingFactor = 1f
            }
        }

        for (paragraph in normalized.split(Regex("\n{2,}"))) {
            var rest = paragraph
            while (true) {
                val match = AnyTag.find(rest) ?: break
                flush(rest.substring(0, match.range.first))
                val tag = match.value
                when {
                    FastTag.matches(tag) -> pendingFactor = FastFactor
                    SlowTag.matches(tag) -> pendingFactor = SlowFactor
                    else -> pendingPauseMs = pauseValue(tag)
                }
                rest = rest.substring(match.range.last + 1)
            }
            flush(rest)
        }
        return segments
    }

    /**
     * Разбивает кусок текста на предложения: граница — [.!?…] (+закрывающие кавычки/скобки),
     * после которой пробел/пере перенос/конец строки; «в.т.ч.» не режется.
     */
    private fun sentenceRanges(chunk: String): List<String> {
        val result = mutableListOf<String>()
        var start = 0
        for (m in SentenceEnd.findAll(chunk)) {
            val after = chunk.getOrNull(m.range.last + 1)
            if (after == null || after.isWhitespace()) {
                result += chunk.substring(start, m.range.last + 1)
                start = m.range.last + 1
            }
        }
        result += chunk.substring(start)
        return result.map(String::trim).filter(String::isNotEmpty)
    }

    private fun pauseValue(tag: String): Int {
        val number = PauseNumber.find(tag)?.groupValues?.get(1) ?: return DefaultPauseMs
        val seconds = number.replace(',', '.').toDoubleOrNull() ?: return DefaultPauseMs
        return (seconds * 1000).roundToInt()
    }
}
