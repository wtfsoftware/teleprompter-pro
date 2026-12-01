package com.teleprompterpro.domain.prompter

import com.teleprompterpro.domain.text.Segment

/**
 * Склеивание сегментов в один текст для единственного TextView в overlay-окне:
 * [second] — старый символьный offset каждого сегмента (для замера строк Layout
 * и подсветки активного сегмента span'ом).
 */
fun joinSegmentsForOverlay(segments: List<Segment>): Pair<String, IntArray> {
    val sb = StringBuilder()
    val starts = IntArray(segments.size)
    segments.forEachIndexed { i, s ->
        starts[i] = sb.length
        sb.append(s.text)
        if (i != segments.lastIndex) sb.append('\n')
    }
    return sb.toString() to starts
}

/** Символьный диапазон сегмента [index] как [start, end) — конец исключительный, прямо для setSpan. */
fun segmentRange(starts: IntArray, textLength: Int, index: Int): Pair<Int, Int> {
    require(index in starts.indices) { "сегмент $index вне диапазона ${starts.indices}" }
    return starts[index] to if (index == starts.lastIndex) textLength else starts[index + 1] - 1
}
