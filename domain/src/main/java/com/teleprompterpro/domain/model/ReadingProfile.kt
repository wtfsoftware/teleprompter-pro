package com.teleprompterpro.domain.model

enum class MirrorMode { NONE, X, Y, XY }

/** Именованный набор параметров чтения (AGENTS.md §2 «Профили чтения»). */
data class ReadingProfile(
    val name: String,
    val fontFamily: String = "sans",
    val fontSizeSp: Float = 28f,
    val lineSpacing: Float = 1.25f,
    val mirror: MirrorMode = MirrorMode.NONE,
    val wpm: Int = 130,
    val invert: Boolean = false,
    /** Высота линии фокуса — доля высоты окна (под разную геометрию стекла). */
    val cueLine: Float = 0.30f,
    /** Дыхательная пауза на концах предложений, мс (если нет тега [ПАУЗА]). */
    val breathMs: Int = 400,
)
