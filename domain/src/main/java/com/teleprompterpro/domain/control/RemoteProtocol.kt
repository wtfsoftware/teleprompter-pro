package com.teleprompterpro.domain.control

/**
 * Контент веб-пульта. Текст сценария на панель НЕ отдаётся (§2): только номера
 * сегментов и их первые слова. Все функции чистые — тестируются на JVM.
 */
object RemoteProtocol {

    /** Метка сегмента для прыжка: первые слова в пределах maxLen. */
    fun segmentLabel(text: String, maxLen: Int = 28): String {
        val trimmed = text.trim()
        if (trimmed.length <= maxLen) return trimmed
        val cut = trimmed.take(maxLen + 1)
        val lastSpace = cut.lastIndexOf(' ')
        return (if (lastSpace > maxLen / 2) cut.take(lastSpace) else cut.take(maxLen)).trimEnd() + '…'
    }

    fun stateJson(playing: Boolean, wpm: Int, active: Int, labels: List<String>): String =
        buildString {
            append("{\"playing\":").append(playing)
                .append(",\"wpm\":").append(wpm)
                .append(",\"active\":").append(active)
                .append(",\"labels\":[")
            labels.forEachIndexed { i, label ->
                if (i > 0) append(',')
                append('"').append(jsonEscape(label)).append('"')
            }
            append("]}")
        }

    fun jsonEscape(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u").append(c.code.toString(16).padStart(4, '0')) else append(c)
        }
    }
}
