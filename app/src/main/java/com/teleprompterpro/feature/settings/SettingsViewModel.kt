package com.teleprompterpro.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.R
import com.teleprompterpro.data.asr.AsrPackManifest
import com.teleprompterpro.data.asr.AsrPackStore
import com.teleprompterpro.data.asr.PackState
import com.teleprompterpro.data.asr.resolveAsrLang
import com.teleprompterpro.data.backup.Backup
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.defaultKeyMap
import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.model.Script
import com.teleprompterpro.domain.repository.ScriptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
    private val library: ScriptRepository,
    private val packs: AsrPackStore,
    @ApplicationContext private val app: Context,
) : ViewModel() {

    data class UiState(
        val loaded: Boolean = false,
        val profiles: List<ReadingProfile> = emptyList(),
        val activeIndex: Int = 0,
        val glossaryText: String = "",
        val keyMap: Map<KeyAction, Int> = defaultKeyMap,
        val savedMessage: String? = null,
        /** Готовые байты zip — экран открывает SAF «Сохранить как» и забирает их. */
        val pendingExport: ByteArray? = null,
        /** Активный язык голоса (сохранённый или авто по языку устройства). */
        val asrLang: String = "ru",
        val packStates: Map<String, PackState> = emptyMap(),
        val packProgress: Pair<String, Float>? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        viewModelScope.launch {
            val settings = store.settings.first()
            _state.value = UiState(
                loaded = true,
                profiles = settings.profiles,
                activeIndex = settings.profiles.indexOfFirst {
                    it.name == settings.activeProfileName
                }.coerceAtLeast(0),
                glossaryText = settings.glossary.joinToString("\n"),
                keyMap = settings.keyMap,
                asrLang = resolveAsrLang(settings.asrLang, deviceLanguages()),
            )
        }
        viewModelScope.launch {
            packs.states.collect { s -> _state.update { it.copy(packStates = s) } }
        }
        _state.update { s ->
            s.copy(packStates = AsrPackManifest.packs.associate { p -> p.lang to packs.stateOf(p) })
        }
        viewModelScope.launch {
            packs.progress.collect { p -> _state.update { it.copy(packProgress = p) } }
        }
    }

    private fun deviceLanguages(): List<String> =
        app.resources.configuration.locales.let { locales ->
            (0 until locales.size()).map { locales[it].language }
        }

    fun downloadPack(lang: String) {
        val pack = AsrPackManifest.forLang(lang) ?: return
        viewModelScope.launch {
            packs.install(pack).onFailure { e ->
                _state.update { s -> s.copy(savedMessage = app.getString(R.string.pack_download_failed, e.message)) }
            }
        }
    }

    fun deletePack(lang: String) {
        val pack = AsrPackManifest.forLang(lang) ?: return
        packs.uninstall(pack)
        // Удалили активный язык — сбрасываем выбор на авто, иначе голос заведомо нерабочий.
        viewModelScope.launch {
            if (_state.value.asrLang == lang) {
                store.setAsrLang(null)
                _state.update { it.copy(asrLang = resolveAsrLang(null, deviceLanguages())) }
            }
        }
    }

    fun selectAsrLang(lang: String) {
        viewModelScope.launch {
            store.setAsrLang(lang)
            _state.update { it.copy(asrLang = lang) }
        }
    }

    private fun updateActive(block: (ReadingProfile) -> ReadingProfile) {
        _state.update { s ->
            s.copy(profiles = s.profiles.mapIndexed { i, p -> if (i == s.activeIndex) block(p) else p })
        }
    }

    fun onActiveSelected(index: Int) = _state.update { it.copy(activeIndex = index) }

    fun onProfileAdd() = _state.update { s ->
        val src = s.profiles.getOrNull(s.activeIndex) ?: return@update s
        val used = s.profiles.map { it.name }.toSet()
        val name = generateSequence(1) { it + 1 }.map { app.getString(R.string.profile_new, it) }.first { it !in used }
        s.copy(profiles = s.profiles + src.copy(name = name), activeIndex = s.profiles.size)
    }

    fun onProfileRemove() = _state.update { s ->
        if (s.profiles.size < 2) return@update s
        val profiles = s.profiles.filterIndexed { i, _ -> i != s.activeIndex }
        s.copy(profiles = profiles, activeIndex = s.activeIndex.coerceAtMost(profiles.lastIndex))
    }

    fun onNameChange(name: String) = updateActive { it.copy(name = name) }
    fun onFontSizeChange(sp: Float) = updateActive { it.copy(fontSizeSp = sp) }
    fun onLineSpacingChange(value: Float) = updateActive { it.copy(lineSpacing = value) }
    fun onWpmChange(value: Int) = updateActive { it.copy(wpm = value) }
    fun onMirrorChange(mode: MirrorMode) = updateActive { it.copy(mirror = mode) }
    fun onInvertChange(value: Boolean) = updateActive { it.copy(invert = value) }
    fun onCueLineChange(value: Float) = updateActive { it.copy(cueLine = value) }
    fun onBreathChange(value: Int) = updateActive { it.copy(breathMs = value) }
    fun onGlossaryChange(text: String) = _state.update { it.copy(glossaryText = text) }

    fun saveProfiles() {
        viewModelScope.launch {
            val profiles = _state.value.profiles.map { it.copy(name = it.name.trim()) }
            if (profiles.map { it.name }.distinct().size != profiles.size ||
                profiles.any { it.name.isEmpty() }
            ) {
                _state.update { it.copy(savedMessage = app.getString(R.string.profiles_unique)) }
                return@launch
            }
            store.saveProfiles(profiles)
            store.setActiveProfile(profiles[_state.value.activeIndex].name)
            _state.update { it.copy(savedMessage = app.getString(R.string.profiles_saved)) }
        }
    }

    fun saveGlossary() {
        viewModelScope.launch {
            store.setGlossary(
                _state.value.glossaryText.lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .toList(),
            )
            _state.update { it.copy(savedMessage = app.getString(R.string.glossary_saved)) }
        }
    }

    /** Резервная копия: сценарии + настройки в zip; экран предложит «Сохранить как». */
    fun exportLibrary() {
        viewModelScope.launch {
            val settings = store.settings.first()
            val scripts = library.observeAll(null).first()
            val bytes = ByteArrayOutputStream().also {
                Backup.write(
                    it, scripts, settings.profiles, settings.activeProfileName,
                    settings.glossary, settings.keyMap,
                )
            }.toByteArray()
            _state.update { it.copy(pendingExport = bytes) }
        }
    }

    fun writeExportTo(uri: Uri) {
        val bytes = _state.value.pendingExport ?: return
        _state.update { it.copy(pendingExport = null) }
        runCatching {
            app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error(app.getString(R.string.err_open_file))
        }.onSuccess {
            _state.update { s -> s.copy(savedMessage = app.getString(R.string.backup_saved)) }
        }.onFailure { e ->
            _state.update { s -> s.copy(savedMessage = app.getString(R.string.export_failed, e.message)) }
        }
    }

    /** Импорт: сценарии добавляются (id новые), настройки заменяются — это цель восстановления. */
    fun importLibrary(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val backup = app.contentResolver.openInputStream(uri)?.use(Backup::read)
                    ?: error(app.getString(R.string.err_open_file))
                backup.scripts.forEach { library.save(Script(title = it.title, body = it.body)) }
                backup.profiles?.let { store.saveProfiles(it) }
                backup.activeProfileName?.let { store.setActiveProfile(it) }
                backup.glossary?.let { store.setGlossary(it) }
                backup.keyMap?.let { store.setKeyMap(it) }
                backup
            }.onSuccess { b ->
                val settings = store.settings.first()
                _state.update {
                    it.copy(
                        profiles = settings.profiles,
                        activeIndex = settings.profiles.indexOfFirst { p ->
                            p.name == settings.activeProfileName
                        }.coerceAtLeast(0),
                        glossaryText = settings.glossary.joinToString("\n"),
                        keyMap = settings.keyMap,
                        savedMessage = app.getString(R.string.backup_imported, b.scripts.size),
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(savedMessage = app.getString(R.string.import_failed, e.message)) }
            }
        }
    }

    /** Клавиша занята другим действием — отказ, одна клавиша = одно действие. */
    fun rebindKey(action: KeyAction, keyCode: Int) {
        val map = _state.value.keyMap
        val owner = map.entries.firstOrNull { it.value == keyCode && it.key != action }?.key
        if (owner != null) {
            _state.update { it.copy(savedMessage = app.getString(R.string.key_taken, app.getString(keyActionLabelRes(owner)))) }
            return
        }
        val next = map + (action to keyCode)
        viewModelScope.launch {
            store.setKeyMap(next)
            _state.update { it.copy(keyMap = next, savedMessage = null) }
        }
    }

    fun resetKeys() {
        viewModelScope.launch {
            store.setKeyMap(defaultKeyMap)
            _state.update { it.copy(keyMap = defaultKeyMap, savedMessage = null) }
        }
    }
}
