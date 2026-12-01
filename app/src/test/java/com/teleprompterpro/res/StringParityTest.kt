package com.teleprompterpro.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Все словари values и values-<locale>/strings.xml обязаны иметь одинаковый набор
 * ключей: пропущенный перевод молча откатывается на английский и незаметен до выхода языка.
 */
class StringParityTest {

    private fun keys(dir: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(dir, "strings.xml"))
        return (0 until doc.documentElement.childNodes.length)
            .map { doc.documentElement.childNodes.item(it) }
            .filter { it.nodeName == "string" }
            .map { it.attributes.getNamedItem("name").nodeValue }
            .toSet()
    }

    @Test
    fun `all locales have the same string keys`() {
        val res = File("src/main/res")
        val base = keys(File(res, "values"))
        assertTrue(base.isNotEmpty())
        val locales = res.listFiles { f: File -> f.isDirectory && f.name.startsWith("values-") }.orEmpty()
        assertTrue("locales expected", locales.isNotEmpty())
        for (dir in locales.sortedBy { it.name }) {
            assertEquals("keys in ${dir.name}", base, keys(dir))
        }
    }
}
