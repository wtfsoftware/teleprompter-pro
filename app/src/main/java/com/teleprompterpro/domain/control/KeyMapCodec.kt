package com.teleprompterpro.domain.control

/**
 * Хранение маппинга клавиш одной строкой «ACTION=keyCode;…» (в datastore-preferences
 * нет списков, тот же приём, что у профилей). Битые пары отбрасываются, дубликат
 * клавиши у второго действия — тоже (одна клавиша = одно действие).
 */
object KeyMapCodec {

    fun encode(map: Map<KeyAction, Int>): String =
        map.entries.joinToString(";") { "${it.key.name}=${it.value}" }

    fun decode(stored: String?): Map<KeyAction, Int> {
        if (stored.isNullOrEmpty()) return defaultKeyMap
        val result = LinkedHashMap(defaultKeyMap)
        for (pair in stored.split(';')) {
            val parts = pair.split('=', limit = 2)
            if (parts.size != 2) continue
            val action = KeyAction.entries.firstOrNull { it.name == parts[0] } ?: continue
            val keyCode = parts[1].toIntOrNull()?.takeIf { it in 1..1000 } ?: continue
            // Одна клавиша — одно действие: занятый чужой клавишу пропускаем.
            if (result.values.any { it == keyCode } && result[action] != keyCode) continue
            result[action] = keyCode
        }
        return result
    }
}
