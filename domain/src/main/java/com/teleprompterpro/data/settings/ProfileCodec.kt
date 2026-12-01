package com.teleprompterpro.data.settings

import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile

/**
 * Сериализация профиля в одну строку
 * `name|fontFamily|fontSizeSp|lineSpacing|mirror|wpm|invert|cueLine|breathMs`
 * для хранения в DataStore (без JSON-библиотек). Строки старых версий (7 полей)
 * читаются с дефолтами новых полей — expand без миграции.
 */
object ProfileCodec {

    fun encode(profile: ReadingProfile): String = listOf(
        profile.name,
        profile.fontFamily,
        profile.fontSizeSp.toString(),
        profile.lineSpacing.toString(),
        profile.mirror.name,
        profile.wpm.toString(),
        profile.invert.toString(),
        profile.cueLine.toString(),
        profile.breathMs.toString(),
    ).joinToString("|")

    /** Возвращает null для битой строки — такие строки молча отбрасываются при загрузке. */
    fun decode(line: String): ReadingProfile? {
        val parts = line.split('|')
        if (parts.size !in 7..9) return null
        val mirror = MirrorMode.entries.firstOrNull { it.name == parts[4] } ?: return null
        val fontSize = parts[2].toFloatOrNull() ?: return null
        val lineSpacing = parts[3].toFloatOrNull() ?: return null
        val wpm = parts[5].toIntOrNull() ?: return null
        val invert = parts[6].toBooleanStrictOrNull() ?: return null
        val default = ReadingProfile(name = "")
        val cueLine = parts.getOrNull(7)?.toFloatOrNull() ?: default.cueLine
        val breath = parts.getOrNull(8)?.toIntOrNull() ?: default.breathMs
        return ReadingProfile(
            name = parts[0],
            fontFamily = parts[1],
            fontSizeSp = fontSize,
            lineSpacing = lineSpacing,
            mirror = mirror,
            wpm = wpm,
            invert = invert,
            cueLine = cueLine,
            breathMs = breath,
        )
    }
}
