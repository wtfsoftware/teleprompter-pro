package com.teleprompterpro.data.backup

import com.teleprompterpro.data.settings.ProfileCodec
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.KeyMapCodec
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.model.Script
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Библиотека, прочитанная из резервной копии; отсутствующие части — null. */
data class BackupLibrary(
    val scripts: List<Script>,
    val profiles: List<ReadingProfile>?,
    val activeProfileName: String?,
    val glossary: List<String>?,
    val keyMap: Map<KeyAction, Int>?,
)

/**
 * Резервная копия библиотеки: zip без внешних зависимостей —
 * `library.tsv` (индекс\tзаголовок) + `scripts/NNN.txt` (тело) + настройки
 * в тех же форматах, что DataStore (ProfileCodec/KeyMapCodec, построчно).
 * Профиль на сценарий в копию не кладётся: id после импорта новые, старые ссылки бессмысленны.
 */
object Backup {

    private const val MANIFEST = "library.tsv"
    private const val PROFILES = "settings/profiles.txt"
    private const val ACTIVE = "settings/active.txt"
    private const val GLOSSARY = "settings/glossary.txt"
    private const val KEYMAP = "settings/keymap.txt"

    fun write(
        out: OutputStream,
        scripts: List<Script>,
        profiles: List<ReadingProfile>,
        activeProfileName: String,
        glossary: List<String>,
        keyMap: Map<KeyAction, Int>,
    ) {
        ZipOutputStream(out.buffered()).use { zip ->
            // closeEntry не зовём: putNextEntry и finish закрывают предыдущую запись сами.
            zip.putNextEntry(ZipEntry(MANIFEST))
            scripts.forEachIndexed { i, s ->
                zip.write("$i\t${s.title.replace('\t', ' ').replace('\n', ' ')}\n".toByteArray())
            }
            scripts.forEachIndexed { i, s ->
                zip.putNextEntry(ZipEntry("scripts/$i.txt"))
                zip.write(s.body.toByteArray())
            }
            putText(zip, PROFILES, profiles.joinToString("\n", transform = ProfileCodec::encode))
            putText(zip, ACTIVE, activeProfileName)
            putText(zip, GLOSSARY, glossary.joinToString("\n"))
            putText(zip, KEYMAP, KeyMapCodec.encode(keyMap))
        }
    }

    /** Бросает IllegalArgumentException, если это не zip-копия этого формата. */
    fun read(input: InputStream): BackupLibrary {
        val manifest = LinkedHashMap<String, String>()
        val bodies = LinkedHashMap<String, String>()
        var profiles: String? = null
        var active: String? = null
        var glossary: String? = null
        var keyMap: String? = null
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val text = zip.readBytes().toString(Charsets.UTF_8)
                when {
                    entry.name == MANIFEST -> manifest.putAll(
                        text.lineSequence().filter { it.isNotBlank() }
                            .mapNotNull { line ->
                                val parts = line.split('\t', limit = 2)
                                parts.getOrNull(0)?.let { it to (parts.getOrNull(1) ?: "") }
                            },
                    )
                    entry.name.startsWith("scripts/") -> bodies[entry.name] = text
                    entry.name == PROFILES -> profiles = text
                    entry.name == ACTIVE -> active = text
                    entry.name == GLOSSARY -> glossary = text
                    entry.name == KEYMAP -> keyMap = text
                }
                // nextEntry закрывает предыдущую запись сам — явного closeEntry не нужно.
            }
        }
        require(manifest.isNotEmpty() || bodies.isNotEmpty()) { "не резервная копия суфлёра" }
        val scripts = if (manifest.isNotEmpty()) {
            manifest.mapNotNull { (index, title) ->
                bodies["scripts/$index.txt"]?.let { Script(title = title.ifBlank { "Сценарий" }, body = it) }
            }
        } else {
            // Копия без манифеста (правился вручную): заголовок — имя файла.
            bodies.map { (name, body) ->
                Script(title = name.removePrefix("scripts/").removeSuffix(".txt"), body = body)
            }
        }
        return BackupLibrary(
            scripts = scripts,
            profiles = profiles?.lineSequence()
                ?.mapNotNull(ProfileCodec::decode)?.toList()?.ifEmpty { null },
            activeProfileName = active?.trim()?.takeIf { it.isNotEmpty() },
            glossary = glossary?.lineSequence()?.map(String::trim)?.filter(String::isNotEmpty)
                ?.toList()?.ifEmpty { null },
            keyMap = KeyMapCodec.decode(keyMap),
        )
    }

    private fun putText(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray())
    }
}
