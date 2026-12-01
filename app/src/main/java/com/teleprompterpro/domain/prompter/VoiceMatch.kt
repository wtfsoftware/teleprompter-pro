package com.teleprompterpro.domain.prompter

import kotlin.math.max

/**
 * Нормализация для fuzzy match (§4): нижний регистр, ё→е,
 * остаются только буквы/цифры, разделённые одиночным пробелом.
 */
fun normalizeForMatch(text: String): String = buildString(text.length) {
    var pendingSpace = false
    for (ch in text.lowercase()) {
        val c = if (ch == 'ё') 'е' else ch
        if (c.isLetterOrDigit()) {
            if (pendingSpace && isNotEmpty()) append(' ')
            append(c)
            pendingSpace = false
        } else {
            pendingSpace = true
        }
    }
}

/** Левенштейн, O(min(m,n)) памяти (строка a — внешняя, b — катится по строкам). */
fun levenshtein(a: String, b: String): Int {
    if (a.length < b.length) return levenshtein(b, a)
    if (b.isEmpty()) return a.length
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = minOf(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
        }
        val t = prev; prev = curr; curr = t
    }
    return prev[b.length]
}

/** [0..1]: 1 — совпадение; лишняя/пропущенная часть штрафуется длиной. */
fun similarity(a: String, b: String): Float {
    if (a.isEmpty() && b.isEmpty()) return 1f
    return 1f - levenshtein(a, b).toFloat() / max(a.length, b.length)
}
