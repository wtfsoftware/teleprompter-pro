package com.teleprompterpro.data.asr

import org.junit.Assert.assertEquals
import org.junit.Test

class AsrPackManifestTest {

    @Test
    fun `every pack has a real sha256 and positive size`() {
        for (pack in AsrPackManifest.packs) {
            assertEquals("sha256 of ${pack.lang} must be 64 hex chars", true, pack.sha256.matches(Regex("^[0-9a-f]{64}$")))
            // Тот же предикат, что требует download(): sha с буквами обязана проходить
            // (e2e на планшете: count(isDigit)==64 отклонял любой реальный sha256).
            assertEquals("download predicate must accept hex sha of ${pack.lang}", true, AsrPackManifest.Sha256Hex.matches(pack.sha256))
            assertEquals("size of ${pack.lang} must be pinned", true, pack.sizeBytes > 1_000_000L)
        }
    }

    @Test
    fun `sha256 predicate rejects incomplete values`() {
        assertEquals(false, AsrPackManifest.Sha256Hex.matches("66f9c830"))
        assertEquals(false, AsrPackManifest.Sha256Hex.matches(""))
        assertEquals(false, AsrPackManifest.Sha256Hex.matches("g".repeat(64)))
    }

    @Test
    fun `url points at own release asset per language`() {
        assertEquals(
            "https://github.com/wtfsoftware/teleprompter-pro/releases/download/asr-models-v1/teleprompter-asr-de.zip",
            AsrPackManifest.forLang("de")!!.url,
        )
    }

    @Test
    fun `saved choice wins over device language`() {
        assertEquals("en", resolveAsrLang("en", listOf("ru")))
    }

    @Test
    fun `device language is used when nothing saved`() {
        assertEquals("de", resolveAsrLang(null, listOf("de", "ru")))
    }

    @Test
    fun `unknown saved or unsupported device language falls back to ru`() {
        assertEquals("ru", resolveAsrLang("it", listOf("ru")))
        assertEquals("ru", resolveAsrLang(null, listOf("it", "pt")))
    }
}
