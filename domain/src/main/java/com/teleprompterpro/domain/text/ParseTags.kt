package com.teleprompterpro.domain.text

import java.util.regex.Pattern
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
 * Название тега и единица времени принимаются на шести языках интерфейса
 * (каноны — в подсказке редактора `body_hint`), RU-синтаксис сохранён без изменений.
 */
object ParseTags {

    const val DefaultPauseMs = 1_000
    const val FastFactor = 1.5f
    const val SlowFactor = 0.7f

    // Названия тегов по шести языкам интерфейса (AGENTS.md §2). CJK — escape'ами,
    // 暂停 pause, 加速 speed up, 减速 slow down (AGENTS: look-alike-safe запись).
    private const val PauseWords = "ПАУЗА|PAUSE|PAUSA|\u6682\u505c"
    private const val FastWords = "УСКОРИТЬ|SPEED\\s+UP|ACELERAR|ACC\u00C9L\u00C9RER|BESCHLEUNIGEN|\u52a0\u901f"
    private const val SlowWords = "ЗАМЕДЛИТЬ|SLOW\\s+DOWN|DESACELERAR|RALENTIR|VERLANGSAMEN|\u51cf\u901f"

    // Единицы времени в теге [ПАУЗА]; с —秒 — тоже escape, 秒 seconds.
    private const val UnitWords =
        "секунд|сек|с|seconds|second|sekunden|sekunde|segundos|segundo|secs|sec|s|\u79d2"

    // Pattern напрямую: UNICODE_CASE (акценты, кириллица в нижнем регистре) нет в RegexOption.
    private const val FLAGS = Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE

    private val AnyTag: Pattern = Pattern.compile(
        """\[\s*(?:(?:$PauseWords)(?:\s*[\d.,]+\s*(?:$UnitWords))?|$FastWords|$SlowWords)\s*]""",
        FLAGS,
    )
    private val PauseNumber: Pattern = Pattern.compile("""([\d.,]+)\s*(?:$UnitWords)""", FLAGS)
    private val FastTag: Pattern = Pattern.compile("""\[\s*(?:$FastWords)\s*]""", FLAGS)
    private val SlowTag: Pattern = Pattern.compile("""\[\s*(?:$SlowWords)\s*]""", FLAGS)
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
                val match = AnyTag.matcher(rest)
                if (!match.find()) break
                flush(rest.substring(0, match.start()))
                val tag = match.group()
                when {
                    FastTag.matcher(tag).matches() -> pendingFactor = FastFactor
                    SlowTag.matcher(tag).matches() -> pendingFactor = SlowFactor
                    else -> pendingPauseMs = pauseValue(tag)
                }
                rest = rest.substring(match.end())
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
        val match = PauseNumber.matcher(tag)
        if (!match.find()) return DefaultPauseMs
        val seconds = match.group(1)!!.replace(',', '.').toDoubleOrNull() ?: return DefaultPauseMs
        return (seconds * 1000).roundToInt()
    }
}
