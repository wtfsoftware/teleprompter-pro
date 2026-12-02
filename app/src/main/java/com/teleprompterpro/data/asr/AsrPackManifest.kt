package com.teleprompterpro.data.asr

/**
 * Манифест загружаемых языковых пакетов ASR. Пакет — zip из канонически переименованных
 * файлов модели (encoder.onnx, decoder.onnx, joiner.onnx, tokens.txt [+ bpe.model]),
 * собранных из официальных моделей sherpa-onnx (int8-варианты, где есть). Хостинг —
 * ассеты GitHub-релиза нашего репозитория; sha256 и размер зафиксированы сборкой пакета,
 * скачивается только язык, который реально нужен пользователю.
 */
data class AsrPack(
    val lang: String,
    val nativeName: String,
    val sizeBytes: Long,
    val sha256: String,
    /** Модель BPE и понимает hotwords (bias словарём); остальные — без bpe.model. */
    val needsBpe: Boolean,
) {
    val url: String get() = "$ReleaseBase/$AssetPrefix$lang.zip"

    private companion object {
        const val ReleaseBase =
            "https://github.com/wtfsoftware/teleprompter-pro/releases/download/asr-models-v1"
        const val AssetPrefix = "teleprompter-asr-"
    }
}

object AsrPackManifest {

    // Один предикат целости sha256 для манифеста (тест) и download(): два места — разойдутся.
    internal val Sha256Hex = Regex("^[0-9a-f]{64}$")

    // sizeBytes/sha256 пинит скрипт сборки пакетов (tools/build-asr-packs.ps1):
    // RU — модель из прежних assets, EN/ES/FR/DE — Kroko-2025, ZH — zipformer-14M.
    val packs: List<AsrPack> = listOf(
        AsrPack("ru", "Русский", 22_982_921L, "66f9c830efd28a5ebbe1931b73c2519b67e0aca17db9a32b54a1d42c601c0e12", true),
        AsrPack("en", "English", 54_878_395L, "97672c0cbbff7ca680ee8741e2f41af671cbba6111debb0179dadf55a1034f1d", false),
        AsrPack("es", "Español", 119_581_757L, "ed028aa76eb913c7961b7881c0cac6204ef13148a9df6911db9fe03dcd102fe4", false),
        AsrPack("fr", "Français", 54_801_798L, "bf440bd029a0ae141ecc083e286e46090dc0ecd02d86cc0a0c9612d162ca315e", false),
        AsrPack("de", "Deutsch", 55_197_195L, "2d6bb50ae7d7b1c074842eded53a2ff232ab9c34e8df7df3c379f3993ab77753", false),
        AsrPack("zh", "中文", 20_945_462L, "93f5e3976442674a643179bafe0aabda55f812f5b39abfcd4dfe46610d2367dd", false),
    )

    fun forLang(lang: String): AsrPack? = packs.firstOrNull { it.lang == lang }
}

/**
 * Язык голосового режима: сохранённый выбор пользователя важнее; иначе — язык устройства,
 * если под него есть пакет; иначе ru (продукт RU-первый).
 */
fun resolveAsrLang(saved: String?, deviceLanguages: List<String>): String =
    saved?.takeIf { AsrPackManifest.forLang(it) != null }
        ?: deviceLanguages.firstOrNull { AsrPackManifest.forLang(it) != null }
        ?: "ru"
