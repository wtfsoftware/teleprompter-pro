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
)
