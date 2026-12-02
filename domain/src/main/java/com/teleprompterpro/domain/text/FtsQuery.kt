package com.teleprompterpro.domain.text

/**
 * Строит безопасный FTS5-запрос из пользовательского ввода: только буквенно-цифровые
 * токены, каждый — префиксная фраза в кавычках (нейтрализует OR/AND/NOT, 'звёздочка'
 * работает: на FTS5 это синтаксис prefix-поиска, индекс prefix='2 3' задан в таблице).
 * Пустая строка -> null.
 */
object FtsQuery {

    private const val MaxTokens = 10

    fun build(raw: String): String? {
        val tokens = raw.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.take(MaxTokens).joinToString(" ") { "\"$it\"*" }
    }
}
