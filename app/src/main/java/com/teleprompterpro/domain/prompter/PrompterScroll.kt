package com.teleprompterpro.domain.prompter

/**
 * Чистый степпер scroll-движка (AGENTS.md §4): позиция, текущий сегмент,
 * паузы на границах (теговая или дыхательная), завершение.
 * Позиция [pos] — пиксели от верха текста; сегмент i «достигнут», когда pos >= tops[i].
 * UI вызывает [advance] раз в кадр и читает pos/index/finished.
 */
class PrompterScroll(
    private val tops: List<Float>,
    private val heights: List<Float>,
    private val words: List<Int>,
    private val pauseBeforeMs: List<Int>,
    private val speedFactors: List<Float>,
    private val contentHeight: Float,
    private val breathMs: Int = 400,
) {
    enum class Tick { MOVED, PAUSED, SEGMENT, FINISHED }

    init {
        require(tops.isNotEmpty()) { "нужен хотя бы один сегмент" }
        require(
            tops.size == heights.size && tops.size == words.size &&
                tops.size == pauseBeforeMs.size && tops.size == speedFactors.size,
        ) { "все списки сегментов должны быть одной длины" }
        require(breathMs >= 0)
    }

    var pos = 0f
        private set
    var index = 0
        private set
    var finished = false
        private set
    private var pauseLeftMs = 0f

    /** Прыжок к сегменту (ручной якорь, рестарт, продолжение с позиции). */
    fun seek(segmentIndex: Int) {
        index = segmentIndex.coerceIn(0, tops.lastIndex)
        pos = tops[index]
        finished = false
        pauseLeftMs = 0f
    }

    /** Один кадр: dtMs — миллисекунд с прошлого кадра, wpm — базовая скорость профиля. */
    fun advance(dtMs: Float, wpm: Int): Tick {
        if (finished) return Tick.FINISHED
        if (pauseLeftMs > 0f) {
            pauseLeftMs -= dtMs
            return Tick.PAUSED
        }
        if (dtMs > 0f) {
            val pxPerWord = if (heights[index] > 0f) {
                heights[index] / words[index].coerceAtLeast(1)
            } else {
                0f
            }
            val pxPerSec = (wpm.coerceAtLeast(1) * speedFactors[index] / 60f) * pxPerWord
            pos += pxPerSec * dtMs / 1000f
        }
        if (index < tops.lastIndex && pos >= tops[index + 1]) {
            index += 1
            pauseLeftMs = (if (pauseBeforeMs[index] > 0) pauseBeforeMs[index] else breathMs).toFloat()
            return Tick.SEGMENT
        }
        if (pos >= contentHeight) {
            finished = true
            return Tick.FINISHED
        }
        return Tick.MOVED
    }
}

private val WordSplit = Regex("\\s+")

fun wordCount(text: String): Int {
    val trimmed = text.trim()
    return if (trimmed.isEmpty()) 0 else trimmed.split(WordSplit).size
}
