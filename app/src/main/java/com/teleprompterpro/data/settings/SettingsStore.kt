package com.teleprompterpro.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.teleprompterpro.R
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.KeyMapCodec
import com.teleprompterpro.domain.model.ReadingProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class AppSettings(
    val profiles: List<ReadingProfile>,
    val activeProfileName: String,
    /** Глобальный словарь терминов — bias распознавания и вес fuzzy match. */
    val glossary: List<String>,
    /** Маппинг клавиш BT-пульта (HID) на действия. */
    val keyMap: Map<KeyAction, Int> = com.teleprompterpro.domain.control.defaultKeyMap,
    /** Переопределение профиля по сценарию: id сценария -> имя профиля. */
    val scriptProfiles: Map<Long, String> = emptyMap(),
    /** Язык голосового режима (из загружаемых пакетов); null — авто по языку устройства. */
    val asrLang: String? = null,
)

/**
 * Preferences DataStore: профили, активный профиль, словарь (AGENTS.md §3 — не Proto).
 * В datastore-preferences 1.3.0 нет stringList-ключей (проверено по классам библиотеки),
 * поэтому списки лежат одной строкой, склеенной по '\n'.
 */
@Singleton
class SettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationContext private val context: Context,
) {

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val profiles = prefs[KEY_PROFILES].orEmpty()
            .lineSequence()
            .mapNotNull(ProfileCodec::decode)
            .toList()
            .ifEmpty { listOf(ReadingProfile(name = context.getString(R.string.profile_default))) }
        AppSettings(
            profiles = profiles,
            activeProfileName = prefs[KEY_ACTIVE]
                ?.takeIf { name -> profiles.any { it.name == name } }
                ?: profiles.first().name,
            glossary = prefs[KEY_GLOSSARY].orEmpty()
                .lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .toList(),
            keyMap = KeyMapCodec.decode(prefs[KEY_KEYMAP]),
            scriptProfiles = decodeScriptProfiles(prefs[KEY_SCRIPT_PROFILES]),
            asrLang = prefs[KEY_ASR_LANG],
        )
    }

    suspend fun saveProfiles(profiles: List<ReadingProfile>) {
        require(profiles.isNotEmpty()) { context.getString(R.string.err_profile_required) }
        dataStore.edit { it[KEY_PROFILES] = profiles.joinToString("\n", transform = ProfileCodec::encode) }
    }

    suspend fun setActiveProfile(name: String) {
        dataStore.edit { it[KEY_ACTIVE] = name }
    }

    suspend fun setGlossary(terms: List<String>) {
        dataStore.edit { it[KEY_GLOSSARY] = terms.filter { it.isNotBlank() }.joinToString("\n") }
    }

    suspend fun setKeyMap(map: Map<KeyAction, Int>) {
        dataStore.edit { it[KEY_KEYMAP] = KeyMapCodec.encode(map) }
    }

    suspend fun setAsrLang(lang: String?) {
        dataStore.edit { prefs ->
            if (lang == null) prefs.remove(KEY_ASR_LANG) else prefs[KEY_ASR_LANG] = lang
        }
    }

    suspend fun setScriptProfile(scriptId: Long, profileName: String) {
        dataStore.edit { prefs ->
            val map = decodeScriptProfiles(prefs[KEY_SCRIPT_PROFILES]) + (scriptId to profileName)
            prefs[KEY_SCRIPT_PROFILES] = map.entries.joinToString("\n") { "${it.key}|${it.value}" }
        }
    }

    /** Последний открытый сценарий — для запуска overlay из Quick Settings. */
    suspend fun setLastScript(id: Long) {
        dataStore.edit { it[KEY_LAST_SCRIPT] = id }
    }

    suspend fun lastScript(): Long? = dataStore.data.first()[KEY_LAST_SCRIPT]

    private companion object {
        val KEY_PROFILES = stringPreferencesKey("profiles")
        val KEY_ACTIVE = stringPreferencesKey("activeProfile")
        val KEY_GLOSSARY = stringPreferencesKey("glossary")
        val KEY_KEYMAP = stringPreferencesKey("keyMap")
        val KEY_SCRIPT_PROFILES = stringPreferencesKey("scriptProfiles")
        val KEY_ASR_LANG = stringPreferencesKey("asrLang")
        val KEY_LAST_SCRIPT = longPreferencesKey("lastScript")
    }
}

/** Строки "id|имя профиля"; битые строки молча отбрасываются (повреждённый кэш не должен ломать загрузку). */
internal fun decodeScriptProfiles(raw: String?): Map<Long, String> =
    raw.orEmpty().lineSequence().mapNotNull { line ->
        val parts = line.split('|')
        val name = parts.getOrNull(1) ?: return@mapNotNull null
        parts[0].toLongOrNull()?.let { it to name }
    }.toMap()
