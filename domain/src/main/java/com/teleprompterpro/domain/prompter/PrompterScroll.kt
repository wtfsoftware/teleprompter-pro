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
    private var voiceTarget = -1

    /** Прыжок к сегменту (ручной якорь, рестарт, продолжение с позиции). */
    fun seek(segmentIndex: Int) {
        index = segmentIndex.coerceIn(0, tops.lastIndex)
        pos = tops[index]
        finished = false
        pauseLeftMs = 0f
        voiceTarget = -1
    }

    /**
     * Голосовой режим: цель — сегмент якоря. Текст догоняет её ускоренно
     * без телепорта; дыхательные паузы пропускаются (ведущий говорит).
     * Якорь позади (спикер перечитывает) — обратный переход прыжком:
     * догонять назад на той же скорости нельзя, текст должен встать на слово.
     */
    fun setVoiceTarget(segmentIndex: Int) {
        val target = segmentIndex.coerceIn(0, tops.lastIndex)
        if (target < index) {
            seek(target)
            return
        }
        voiceTarget = target
    }

    /** Голосовой режим выключили — погонка прекращается немедленно. */
    fun clearVoiceTarget() {
        voiceTarget = -1
    }

    /** Один кадр: dtMs — миллисекунд с прошлого кадра, wpm — базовая скорость профиля. */
    fun advance(dtMs: Float, wpm: Int): Tick {
        if (finished) return Tick.FINISHED
        if (voiceTarget in tops.indices && pos >= tops[voiceTarget]) voiceTarget = -1
        val chasing = voiceTarget in tops.indices
        if (pauseLeftMs > 0f && !chasing) {
            pauseLeftMs -= dtMs
            return Tick.PAUSED
        }
        if (dtMs > 0f) {
            val pxPerWord = if (heights[index] > 0f) {
                heights[index] / words[index].coerceAtLeast(1)
            } else {
                0f
            }
            var pxPerSec = (wpm.coerceAtLeast(1) * speedFactors[index] / 60f) * pxPerWord
            if (chasing) pxPerSec *= ChaseFactor
            pos += pxPerSec * dtMs / 1000f
        }
        if (index < tops.lastIndex && pos >= tops[index + 1]) {
            index += 1
            pauseLeftMs = if (chasing) {
                0f
            } else {
                (if (pauseBeforeMs[index] > 0) pauseBeforeMs[index] else breathMs).toFloat()
            }
            return Tick.SEGMENT
        }
        if (pos >= contentHeight) {
            finished = true
            return Tick.FINISHED
        }
        return Tick.MOVED
    }
}

/** Множитель скорости при догонке голосового якоря. */
private const val ChaseFactor = 2.5f

private val WordSplit = Regex("\\s+")

// CJK-текст печатается без пробелов: среднее китайское слово ~2 символа,
// chars/2 — стандартный word-equivalent подсчёт (иначе zh-сегмент = «1 слово»).
private val CjkChar = Regex("[\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF]")

fun wordCount(text: String): Int {
    val cjk = CjkChar.findAll(text).count()
    val rest = CjkChar.replace(text, " ").trim()
    val latin = if (rest.isEmpty()) 0 else rest.split(WordSplit).size
    return (cjk + 1) / 2 + latin
}
