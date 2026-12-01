package com.teleprompterpro.feature.prompter

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.prompter.wordCount
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.domain.text.ParseTags
import com.teleprompterpro.domain.text.Segment
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PrompterViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val scripts: ScriptRepository,
    settingsStore: SettingsStore,
) : ViewModel() {

    data class UiState(
        val ready: Boolean = false,
        val title: String = "",
        val segments: List<Segment> = emptyList(),
        val profile: ReadingProfile? = null,
        val startSegment: Int = 0,
        val elapsedSec: Int = 0,
        val remainingSec: Int? = null,
        val finished: Boolean = false,
    )

    private val scriptId = savedStateHandle.get<Long>(ARG_ID) ?: 0L

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Суффиксные суммы слов: wordsFrom[i] — слов в сегментах i..end. */
    private var wordsFrom = IntArray(1)
    private var playing = false
    private var activeIndex = 0

    init {
        viewModelScope.launch {
            val script = scripts.byId(scriptId)
            val settings = settingsStore.settings.first()
            val segments = script?.let { ParseTags.parse(it.body) }.orEmpty()
            wordsFrom = IntArray(segments.size + 1).also { sums ->
                for (i in segments.lastIndex downTo 0) {
                    sums[i] = sums[i + 1] + wordCount(segments[i].text)
                }
            }
            activeIndex = if (script == null || segments.isEmpty()) {
                0
            } else {
                script.lastSegmentIndex.coerceIn(0, segments.lastIndex)
            }
            _state.value = UiState(
                ready = script != null,
                title = script?.title.orEmpty(),
                segments = segments,
                profile = settings.profiles.first { it.name == settings.activeProfileName },
                startSegment = activeIndex,
                remainingSec = remainingSec(),
            )
        }
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                if (playing) {
                    _state.update { it.copy(elapsedSec = it.elapsedSec + 1, remainingSec = remainingSec()) }
                }
            }
        }
    }

    fun onPlayingChanged(value: Boolean) {
        playing = value
    }

    fun onActiveSegment(index: Int) {
        if (index == activeIndex) return
        activeIndex = index
        _state.update { it.copy(remainingSec = remainingSec()) }
        savePosition(index)
    }

    fun onFinish() {
        playing = false
        _state.update { it.copy(finished = true, remainingSec = 0) }
    }

    fun onRestart() {
        _state.update { it.copy(elapsedSec = 0, finished = false, remainingSec = remainingSec()) }
    }

    /** Сохраняется позиция на смену сегмента и при выходе с экрана (см. DisposableEffect в Screen). */
    fun savePosition(index: Int = activeIndex) {
        viewModelScope.launch { scripts.setLastSegment(scriptId, index) }
    }

    private fun remainingSec(): Int? {
        val wpm = _state.value.profile?.wpm?.coerceAtLeast(1) ?: return null
        if (activeIndex >= wordsFrom.size) return 0
        return wordsFrom[activeIndex] * 60 / wpm
    }

    companion object {
        const val ARG_ID = "id"
    }
}
