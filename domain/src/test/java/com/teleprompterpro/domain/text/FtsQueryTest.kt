package com.teleprompterpro.domain.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQueryTest {

    @Test
    fun `tokens become quoted exact phrases`() {
        // Точные токены: на ROM планшета префиксный '*' после кавычки игнорируется (проверено e2e).
        assertEquals("\"привет\" \"мир\"", FtsQuery.build("привет мир"))
    }

    @Test
    fun `fts operators are neutralized by quoting`() {
        assertEquals("\"мир\" \"OR\" \"зло\"", FtsQuery.build("мир OR зло"))
        assertEquals("\"слово\"", FtsQuery.build("\"слово\""))
    }

    @Test
    fun `blank input gives null`() {
        assertNull(FtsQuery.build("   ...! "))
    }

    @Test
    fun `token count is capped`() {
        val query = FtsQuery.build(List(15) { "токен$it" }.joinToString(" "))!!
        assertEquals(10, query.split(" ").size)
    }
}
