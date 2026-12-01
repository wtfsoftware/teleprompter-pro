package com.teleprompterpro.domain.text

/**
 * Строит безопасный FTS4-запрос из пользовательского ввода: только буквенно-цифровые
 * токены, префиксный поиск по каждому. Пустая строка -> null (поиск не выполняется).
 */
object FtsQuery {

    private const val MaxTokens = 10

    fun build(raw: String): String? {
        val tokens = raw.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.take(MaxTokens).joinToString(" ") { "\"$it\"*" }
    }
}
