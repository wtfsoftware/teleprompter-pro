package com.teleprompterpro.data.settings

import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileCodecTest {

    @Test
    fun `round trip preserves all fields`() {
        val profile = ReadingProfile(
            name = "Сцена",
            fontFamily = "serif",
            fontSizeSp = 32.5f,
            lineSpacing = 1.5f,
            mirror = MirrorMode.XY,
            wpm = 160,
            invert = true,
            cueLine = 0.45f,
            breathMs = 900,
        )
        assertEquals(profile, ProfileCodec.decode(ProfileCodec.encode(profile)))
    }

    @Test
    fun `legacy 7-field line decodes with defaults for new fields`() {
        val legacy = "а|b|20|1.0|NONE|100|false"
        val decoded = ProfileCodec.decode(legacy)!!
        assertEquals(0.30f, decoded.cueLine)
        assertEquals(400, decoded.breathMs)
    }

    @Test
    fun `broken lines decode to null`() {
        assertNull(ProfileCodec.decode("только|имя"))
        assertNull(ProfileCodec.decode("а|b|не-число|1.0|NONE|100|false"))
        assertNull(ProfileCodec.decode("а|b|20|1.0|ТАКОГО_НЕТ|100|false"))
        assertNull(ProfileCodec.decode("а|b|20|1.0|NONE|100|может_быть"))
        assertNull(ProfileCodec.decode("а|b|20|1.0|NONE|100|false|0.3|400|лишнее"))
    }
}
