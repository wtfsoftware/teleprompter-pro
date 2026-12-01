package com.teleprompterpro.domain.text

/**
 * Строит безопасный FTS4-запрос из пользовательского ввода: только буквенно-цифровые
 * токены, каждый в кавычках (нейтрализует OR/AND/NOT). Пустая строка -> null.
 * shortcut: точные токены без '*': на unisoc ROM (API 30) `"tok"*` молча игнорирует
 * звёздочку (проверено на планшете: "scrip"* не нашло script), префиксный индекс
 * prefix= Room в @Fts4 задать не умеет — апгрейд при миграции схемы.
 */
object FtsQuery {

    private const val MaxTokens = 10

    fun build(raw: String): String? {
        val tokens = raw.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        return tokens.take(MaxTokens).joinToString(" ") { "\"$it\"" }
    }
}
