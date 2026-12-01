package com.teleprompterpro.data.imports

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Мини-парсер .docx без внешних зависимостей (AGENTS.md §2): zip -> word/document.xml ->
 * текст абзацев. Разбор регэкспами по сериализованному XML — external entities/DTD
 * физически не резолвятся (защита от XXE). Ограничение размера — от zip-бомбы.
 */
object DocxParser {

    class DocxException(message: String) : Exception(message)

    private const val EntryName = "word/document.xml"
    const val MaxDocumentBytes = 32L * 1024 * 1024

    private val ResourceToken = Regex(
        """<w:t(?:\s[^>]*)?>([^<]*)</w:t>|<w:br\s*/>|<w:tab\s*/>""",
    )
    private val NumericEntity = Regex("""&#(x?[0-9a-fA-F]+);""")

    fun parse(input: InputStream, maxBytes: Long = MaxDocumentBytes): String {
        val xml = readDocument(input, maxBytes)
        val paragraphs = xml.split("</w:p>")
            .map { paragraphText(it) }
            .filter { it.isNotBlank() }
        return paragraphs.joinToString("\n\n") { it.trim() }
    }

    private fun readDocument(input: InputStream, maxBytes: Long): String {
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: throw DocxException("в docx нет $EntryName")
                if (entry.name == EntryName) {
                    val bytes = zip.readNBytes((maxBytes + 1).toInt())
                    if (bytes.size > maxBytes) throw DocxException("document.xml больше лимита")
                    return bytes.toString(Charsets.UTF_8)
                }
            }
        }
    }

    private fun paragraphText(paragraphXml: String): String {
        val sb = StringBuilder()
        for (m in ResourceToken.findAll(paragraphXml)) {
            when {
                m.value.startsWith("<w:br") -> sb.append('\n')
                m.value.startsWith("<w:tab") -> sb.append('\t')
                else -> sb.append(unescapeXml(m.groupValues[1]))
            }
        }
        return sb.toString()
    }

    private fun unescapeXml(value: String): String {
        val withoutTags = value
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        // &amp; разворачиваем последним: "&amp;lt;" должен остаться литералом "&lt;".
        return NumericEntity.replace(withoutTags) { m ->
            val g = m.groupValues[1]
            val cp = if (g.startsWith("x") || g.startsWith("X")) {
                g.substring(1).toInt(16)
            } else {
                g.toInt()
            }
            String(Character.toChars(cp))
        }.replace("&amp;", "&")
    }
}
