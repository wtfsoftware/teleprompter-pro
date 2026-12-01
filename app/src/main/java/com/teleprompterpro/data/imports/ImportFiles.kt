package com.teleprompterpro.data.imports

import java.io.InputStream

/** Dispatch импорта по имени/MIME: docx -> мини-парсер, остальное -> plain text. */
object ImportFiles {

    const val MaxTextBytes = 10L * 1024 * 1024
    private const val DocxMime =
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    fun isDocx(fileName: String?, mime: String?): Boolean =
        fileName?.endsWith(".docx", ignoreCase = true) == true || mime == DocxMime

    fun read(fileName: String?, mime: String?, input: InputStream): String {
        if (isDocx(fileName, mime)) return DocxParser.parse(input)
        val bytes = input.readBytes()
        require(bytes.size <= MaxTextBytes) { "файл больше лимита ${MaxTextBytes / 1024 / 1024} МБ" }
        return bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
    }
}
