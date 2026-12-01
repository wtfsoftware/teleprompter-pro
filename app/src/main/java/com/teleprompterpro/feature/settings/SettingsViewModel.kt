package com.teleprompterpro.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.defaultKeyMap
import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore,
) : ViewModel() {

    data class UiState(
        val loaded: Boolean = false,
        val profiles: List<ReadingProfile> = emptyList(),
        val activeIndex: Int = 0,
        val glossaryText: String = "",
        val keyMap: Map<KeyAction, Int> = defaultKeyMap,
        val savedMessage: String? = null,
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
            )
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
        val name = generateSequence(1) { it + 1 }.map { "Профиль $it" }.first { it !in used }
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
    fun onGlossaryChange(text: String) = _state.update { it.copy(glossaryText = text) }

    fun saveProfiles() {
        viewModelScope.launch {
            val profiles = _state.value.profiles.map { it.copy(name = it.name.trim()) }
            if (profiles.map { it.name }.distinct().size != profiles.size ||
                profiles.any { it.name.isEmpty() }
            ) {
                _state.update { it.copy(savedMessage = "Имена профилей должны быть уникальны") }
                return@launch
            }
            store.saveProfiles(profiles)
            store.setActiveProfile(profiles[_state.value.activeIndex].name)
            _state.update { it.copy(savedMessage = "Профили сохранены") }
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
            _state.update { it.copy(savedMessage = "Словарь сохранён") }
        }
    }

    /** Клавиша занята другим действием — отказ, одна клавиша = одно действие. */
    fun rebindKey(action: KeyAction, keyCode: Int) {
        val map = _state.value.keyMap
        val owner = map.entries.firstOrNull { it.value == keyCode && it.key != action }?.key
        if (owner != null) {
            _state.update { it.copy(savedMessage = "Клавиша уже занята: ${owner.label}") }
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
