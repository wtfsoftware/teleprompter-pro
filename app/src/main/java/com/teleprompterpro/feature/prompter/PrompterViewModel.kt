package com.teleprompterpro.feature.prompter

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.data.asr.AsrEvent
import com.teleprompterpro.data.asr.SherpaAsr
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.prompter.SegmentTracker
import com.teleprompterpro.domain.prompter.wordCount
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.domain.text.ParseTags
import com.teleprompterpro.domain.text.Segment
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
    private val asr: SherpaAsr,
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
        val voiceOn: Boolean = false,
        val voiceStatus: String? = null,
    )

    private val scriptId = savedStateHandle.get<Long>(ARG_ID) ?: 0L

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Суффиксные суммы слов: wordsFrom[i] — слов в сегментах i..end. */
    private var wordsFrom = IntArray(1)
    private var playing = false
    private var activeIndex = 0

    private var glossary = emptyList<String>()
    private var tracker: SegmentTracker? = null
    private var voiceJob: Job? = null
    private var lastVoiceMs = 0L
    private var pendingAnchor: Int? = null

    init {
        viewModelScope.launch {
            val script = scripts.byId(scriptId)
            val settings = settingsStore.settings.first()
            val segments = script?.let { ParseTags.parse(it.body) }.orEmpty()
            glossary = settings.glossary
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
            tracker = SegmentTracker(segments.map { it.text }, glossary)
                .apply { resetTo(activeIndex) }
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
        voiceJob?.cancel()
        _state.update { it.copy(finished = true, remainingSec = 0) }
    }

    fun onRestart() {
        tracker?.resetTo(0)
        pendingAnchor = null
        _state.update { it.copy(elapsedSec = 0, finished = false, remainingSec = remainingSec()) }
    }

    /** Включённый микрофон голосового режима: запуск/остановка ASR-потока. */
    fun setVoice(enabled: Boolean) {
        if (enabled == state.value.voiceOn) return
        voiceJob?.cancel()
        voiceJob = null
        if (!enabled) {
            _state.update { it.copy(voiceOn = false, voiceStatus = null) }
            return
        }
        lastVoiceMs = 0L
        _state.update { it.copy(voiceOn = true, voiceStatus = null) }
        voiceJob = viewModelScope.launch {
            asr.start(glossary).collect { event ->
                when (event) {
                    is AsrEvent.Failure -> {
                        _state.update { it.copy(voiceOn = false, voiceStatus = "Голос недоступен: ${event.cause}") }
                    }
                    is AsrEvent.Hypothesis -> {
                        val now = SystemClock.elapsedRealtime()
                        if (event.voiced) lastVoiceMs = now
                        if (event.text.isNotBlank()) {
                            tracker?.offer(event.text, now)?.let { pendingAnchor = it }
                        }
                    }
                }
            }
        }
    }

    /** Экран забирает якорь раз в кадр — промптер догоняет его без скачка. */
    fun takeVoiceTarget(): Int? = pendingAnchor.also { pendingAnchor = null }

    /** Оценка темпа речи (WPM) или null — тогда используется WPM профиля. */
    fun voiceWpm(): Int? = if (state.value.voiceOn) tracker?.estimatedWpm else null

    /** Тишина с последней речи, мс; 0 пока речи не было вовсе (не паузим старт). */
    fun silenceMs(): Long {
        if (lastVoiceMs == 0L) return 0L
        return SystemClock.elapsedRealtime() - lastVoiceMs
    }

    /** Тап по сегменту — ручной якорь поверх распознавания (§4). */
    fun onManualAnchor(index: Int) {
        tracker?.resetTo(index)
        pendingAnchor = null
    }

    fun voiceUnavailable(cause: String) {
        _state.update { it.copy(voiceOn = false, voiceStatus = cause) }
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
