package com.teleprompterpro.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.KeyMapCodec
import com.teleprompterpro.domain.model.ReadingProfile
import kotlinx.coroutines.flow.Flow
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
)

/**
 * Preferences DataStore: профили, активный профиль, словарь (AGENTS.md §3 — не Proto).
 * В datastore-preferences 1.3.0 нет stringList-ключей (проверено по классам библиотеки),
 * поэтому списки лежат одной строкой, склеенной по '\n'.
 */
@Singleton
class SettingsStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val profiles = prefs[KEY_PROFILES].orEmpty()
            .lineSequence()
            .mapNotNull(ProfileCodec::decode)
            .toList()
            .ifEmpty { DefaultProfiles }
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
        )
    }

    suspend fun saveProfiles(profiles: List<ReadingProfile>) {
        require(profiles.isNotEmpty()) { "должен остаться хотя бы один профиль" }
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

    private companion object {
        val KEY_PROFILES = stringPreferencesKey("profiles")
        val KEY_ACTIVE = stringPreferencesKey("activeProfile")
        val KEY_GLOSSARY = stringPreferencesKey("glossary")
        val KEY_KEYMAP = stringPreferencesKey("keyMap")
        val DefaultProfiles = listOf(ReadingProfile(name = "Основной"))
    }
}
