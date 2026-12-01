package com.teleprompterpro.data.settings

import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile

/**
 * Сериализация профиля в одну строку `name|fontFamily|fontSizeSp|lineSpacing|mirror|wpm|invert`
 * для хранения в DataStore stringList (без JSON-библиотек).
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
    ).joinToString("|")

    /** Возвращает null для битой строки — такие строки молча отбрасываются при загрузке. */
    fun decode(line: String): ReadingProfile? {
        val parts = line.split('|')
        if (parts.size != 7) return null
        val mirror = MirrorMode.entries.firstOrNull { it.name == parts[4] } ?: return null
        val fontSize = parts[2].toFloatOrNull() ?: return null
        val lineSpacing = parts[3].toFloatOrNull() ?: return null
        val wpm = parts[5].toIntOrNull() ?: return null
        val invert = parts[6].toBooleanStrictOrNull() ?: return null
        return ReadingProfile(
            name = parts[0],
            fontFamily = parts[1],
            fontSizeSp = fontSize,
            lineSpacing = lineSpacing,
            mirror = mirror,
            wpm = wpm,
            invert = invert,
        )
    }
}
