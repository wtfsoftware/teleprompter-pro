package com.teleprompterpro.domain.prompter

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceMatchTest {

    @Test
    fun `normalize lowercases ё fixes punctuation and spaces`() {
        assertEquals("привет мир елка", normalizeForMatch("Привет,  Мир! ЁЛКА"))
        assertEquals("а б в 1 2 3", normalizeForMatch("...А..Б..В 1-2-3!!!"))
        assertEquals("", normalizeForMatch("   ...,,, "))
    }

    @Test
    fun `levenshtein basic distances`() {
        assertEquals(0, levenshtein("", ""))
        assertEquals(3, levenshtein("кот", ""))
        assertEquals(1, levenshtein("кот", "код"))
        assertEquals(4, levenshtein("кот", "котофей"))
        assertEquals(levenshtein("abc", "кот"), levenshtein("кот", "abc"))
    }

    @Test
    fun `similarity is 1 for equal and penalizes length gap`() {
        assertEquals(1f, similarity("одинаково", "одинаково"), 1e-6f)
        assertEquals(1f, similarity("", ""), 1e-6f)
        // "гравитация"(10) — точное вхождение в сегмент из 26 символов: 1 - 16/26.
        assertEquals(0.3846f, similarity("гравитация", "термин гравитация в физике"), 1e-4f)
    }
}
