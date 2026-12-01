package com.teleprompterpro.domain.control

import org.junit.Assert.assertEquals
import org.junit.Test

class KeyMapCodecTest {

    @Test
    fun `null and empty give defaults`() {
        assertEquals(defaultKeyMap, KeyMapCodec.decode(null))
        assertEquals(defaultKeyMap, KeyMapCodec.decode(""))
    }

    @Test
    fun `round trip preserves map`() {
        val map = defaultKeyMap + (KeyAction.RESTART to 66)
        assertEquals(map, KeyMapCodec.decode(KeyMapCodec.encode(map)))
    }

    @Test
    fun `garbage pairs are dropped, valid ones applied`() {
        val decoded = KeyMapCodec.decode("PLAY_PAUSE=;NO_SUCH=99;RESTART=abc;NEXT_SEGMENT=160")
        assertEquals(defaultKeyMap[KeyAction.PLAY_PAUSE], decoded[KeyAction.PLAY_PAUSE])
        assertEquals(160, decoded[KeyAction.NEXT_SEGMENT])
        assertEquals(defaultKeyMap[KeyAction.RESTART], decoded[KeyAction.RESTART])
    }

    @Test
    fun `key occupied by another action is rejected`() {
        // 19 уже у SPEED_UP: переназначение SPEED_DOWN на него не проходит.
        val decoded = KeyMapCodec.decode("SPEED_DOWN=19")
        assertEquals(defaultKeyMap[KeyAction.SPEED_DOWN], decoded[KeyAction.SPEED_DOWN])
    }

    @Test
    fun `codes out of range are rejected`() {
        val decoded = KeyMapCodec.decode("PLAY_PAUSE=0;SPEED_UP=1001")
        assertEquals(defaultKeyMap, decoded)
    }

    @Test
    fun `boundary codes 1 and 1000 are accepted`() {
        val decoded = KeyMapCodec.decode("PLAY_PAUSE=1;RESTART=1000")
        assertEquals(1, decoded[KeyAction.PLAY_PAUSE])
        assertEquals(1000, decoded[KeyAction.RESTART])
    }
}
