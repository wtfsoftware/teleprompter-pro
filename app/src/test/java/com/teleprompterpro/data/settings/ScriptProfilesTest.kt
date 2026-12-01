package com.teleprompterpro.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptProfilesTest {

    @Test
    fun `round trip survives encode and decode`() {
        val map = mapOf(1L to "Основной", 42L to "Стеклянный")
        val raw = map.entries.joinToString("\n") { "${it.key}|${it.value}" }
        assertEquals(map, decodeScriptProfiles(raw))
    }

    @Test
    fun `broken lines are dropped`() {
        assertEquals(mapOf(7L to "ok"), decodeScriptProfiles("x|broken\n7|ok\n\n9"))
    }

    @Test
    fun `null and empty raw give empty map`() {
        assertEquals(emptyMap<Long, String>(), decodeScriptProfiles(null))
        assertEquals(emptyMap<Long, String>(), decodeScriptProfiles(""))
    }
}
