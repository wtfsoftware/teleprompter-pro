package com.teleprompterpro.data.asr

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Статус языка в списке настроек. */
enum class PackState { NotInstalled, Downloading, Installed }

/**
 * Догрузка языковых пакетов ASR по требованию (дистрибутив не держит модели в APK;
 * пользователю нужен обычно один язык). Скачивание в .part, проверка sha256 из
 * манифеста, распаковка в staging, публикация переименованием — при любой ошибке
 * старый пакет цел, мусор удалён.
 */
@Singleton
class AsrPackStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val root = File(context.filesDir, "asr")

    private val _states = MutableStateFlow<Map<String, PackState>>(emptyMap())
    val states: StateFlow<Map<String, PackState>> = _states.asStateFlow()

    /** Активное скачивание: язык и доля 0..1 (неизвестная доля — null). */
    private val _progress = MutableStateFlow<Pair<String, Float>?>(null)
    val progress: StateFlow<Pair<String, Float>?> = _progress.asStateFlow()

    fun dirFor(lang: String): File = File(root, lang)

    /** Канонические имена файлов внутри пакета (их пинит tools/build-asr-packs.ps1). */
    private fun modelFiles(pack: AsrPack): List<String> =
        listOf("encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt") +
            listOfNotNull("bpe.model".takeIf { pack.needsBpe })

    fun isInstalled(pack: AsrPack): Boolean {
        val d = dirFor(pack.lang)
        return modelFiles(pack).all { File(d, it).length() > 0 }
    }

    fun stateOf(pack: AsrPack): PackState =
        _states.value[pack.lang] ?: if (isInstalled(pack)) PackState.Installed else PackState.NotInstalled

    suspend fun install(pack: AsrPack): Result<Unit> = withContext(Dispatchers.IO) {
        if (_states.value[pack.lang] == PackState.Downloading) {
            return@withContext Result.failure(IllegalStateException("already downloading"))
        }
        _states.update { it + (pack.lang to PackState.Downloading) }
        _progress.value = pack.lang to 0f
        val part = File(root, pack.lang + ".part")
        val staging = File(root, pack.lang + ".staging")
        runCatching {
            root.mkdirs()
            download(pack, part) { frac -> _progress.value = pack.lang to frac }
            verify(pack, part)
            unpack(pack, part, staging)
            publish(pack, staging)
        }.onFailure {
            dirFor(pack.lang).let { if (!isInstalled(pack)) it.deleteRecursively() }
        }.also {
            part.delete()
            staging.deleteRecursively()
            _progress.value = null
            _states.update { m -> m + (pack.lang to if (isInstalled(pack)) PackState.Installed else PackState.NotInstalled) }
        }
    }

    fun uninstall(pack: AsrPack) {
        dirFor(pack.lang).deleteRecursively()
        _states.update { it + (pack.lang to PackState.NotInstalled) }
    }

    private fun download(pack: AsrPack, into: File, onProgress: (Float) -> Unit) {
        require(AsrPackManifest.Sha256Hex.matches(pack.sha256)) { "manifest incomplete for ${pack.lang}" }
        val conn = URI(pack.url).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            // Источник — свой GitHub-релиз; целостность проверяется sha256 после скачивания.
            val cap = pack.sizeBytes + (pack.sizeBytes shr 4) + 4_000_000L
            conn.inputStream.use { input ->
                into.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= cap) { "download exceeds manifest size" }
                        out.write(buf, 0, n)
                        if (pack.sizeBytes > 0) onProgress(total.toFloat() / pack.sizeBytes)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun verify(pack: AsrPack, file: File) {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        val got = md.digest().joinToString("") { "%02x".format(it) }
        require(got == pack.sha256.lowercase()) { "sha256 mismatch: got $got" }
    }

    private fun unpack(pack: AsrPack, zip: File, staging: File) {
        staging.deleteRecursively()
        staging.mkdirs()
        val allowed = modelFiles(pack).toSet()
        ZipInputStream(zip.inputStream()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                // Имена пакетов канонические и плоские: всё с путём или вне списка — игнор.
                if (!entry.isDirectory && entry.name in allowed) {
                    File(staging, entry.name).outputStream().use { zis.copyTo(it) }
                }
                zis.closeEntry()
            }
        }
    }

    private fun publish(pack: AsrPack, staging: File) {
        val missing = modelFiles(pack).filter { File(staging, it).length() == 0L }
        require(missing.isEmpty()) { "pack missing $missing" }
        val target = dirFor(pack.lang)
        val old = File(root, pack.lang + ".old")
        old.deleteRecursively()
        if (target.exists() && !target.renameTo(old)) error("cannot move old pack aside")
        if (!staging.renameTo(target)) {
            old.renameTo(target) // откат: старый пакет возвращаем на место
            error("cannot publish new pack")
        }
        old.deleteRecursively()
    }
}
