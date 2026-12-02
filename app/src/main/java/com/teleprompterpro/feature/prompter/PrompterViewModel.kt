package com.teleprompterpro.feature.prompter

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.R
import com.teleprompterpro.data.asr.AsrEvent
import com.teleprompterpro.data.asr.SherpaAsr
import com.teleprompterpro.data.asr.resolveAsrLang
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.data.webremote.WebRemoteServer
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.control.RemoteCommand
import com.teleprompterpro.domain.control.RemoteProtocol
import com.teleprompterpro.domain.control.toRemoteCommand
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.prompter.SegmentTracker
import com.teleprompterpro.domain.prompter.wordCount
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.domain.text.ParseTags
import com.teleprompterpro.domain.text.Segment
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.inject.Inject

@HiltViewModel
class PrompterViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val scripts: ScriptRepository,
    private val settingsStore: SettingsStore,
    private val asr: SherpaAsr,
    @ApplicationContext private val context: Context,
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
        val playing: Boolean = false,
        val remoteUrl: String? = null,
        val profiles: List<ReadingProfile> = emptyList(),
        val loop: Boolean = false,
    )

    private val scriptId = savedStateHandle.get<Long>(ARG_ID) ?: 0L

    /** Хвост очереди сценариев (запуск «Играть очередь» из списка): идти после этого. */
    private val queue = savedStateHandle.get<String>(ARG_QUEUE).orEmpty()
        .split(',').mapNotNull(String::toLongOrNull).filter { it != scriptId }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val navigateChannel = Channel<List<Long>>(1)

    /** Экран заменяет себя следующим сценарием очереди (без стела копий экрана). */
    val nextScript: Flow<List<Long>> = navigateChannel.receiveAsFlow()

    /** Суффиксные суммы слов: wordsFrom[i] — слов в сегментах i..end. */
    private var wordsFrom = IntArray(1)
    private var playing = false
    private var activeIndex = 0

    private var glossary = emptyList<String>()
    private var asrLang = "ru"
    private var tracker: SegmentTracker? = null
    private var voiceJob: Job? = null
    private var lastVoiceMs = 0L
    private var pendingAnchor: Int? = null

    private var keyMap: Map<KeyAction, Int> = emptyMap()
    private val commandChannel = Channel<RemoteCommand>(64)

    /** Экран исполняет команды пультов: только он владеет scroll и playing. */
    val commands: Flow<RemoteCommand> = commandChannel.receiveAsFlow()

    private val remote = WebRemoteServer()

    init {
        viewModelScope.launch {
            val script = scripts.byId(scriptId)
            val settings = settingsStore.settings.first()
            val segments = script?.let { ParseTags.parse(it.body) }.orEmpty()
            glossary = settings.glossary
            keyMap = settings.keyMap
            val locales = context.resources.configuration.locales
            asrLang = resolveAsrLang(
                settings.asrLang,
                (0 until locales.size()).map { locales[it].language },
            )
            settingsStore.setLastScript(scriptId)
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
                profile = settings.profiles.firstOrNull { it.name == settings.scriptProfiles[scriptId] }
                    ?: settings.profiles.first { it.name == settings.activeProfileName },
                profiles = settings.profiles,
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
        _state.update { it.copy(playing = value) }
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
        _state.update { it.copy(finished = true, remainingSec = 0, playing = false) }
        if (queue.isNotEmpty()) navigateChannel.trySend(queue)
    }

    fun onRestart() {
        tracker?.resetTo(0)
        pendingAnchor = null
        _state.update { it.copy(elapsedSec = 0, finished = false, remainingSec = remainingSec()) }
    }

    fun onLoopToggle() = _state.update { it.copy(loop = !it.loop) }

    /** Размер шрифта reading-сессии (не профиля): тот же приём, что у wpm ±. */
    fun onFontDelta(delta: Float) = _state.update { st ->
        val p = st.profile ?: return@update st
        st.copy(profile = p.copy(fontSizeSp = (p.fontSizeSp + delta).coerceIn(14f, 64f)))
    }

    /** Панель: следующий профиль по кругу — закрепляется за этим сценарием. */
    fun onProfileNext() {
        val st = state.value
        val src = st.profile ?: return
        if (st.profiles.size < 2) return
        val next = st.profiles[(st.profiles.indexOf(src) + 1) % st.profiles.size]
        _state.update { it.copy(profile = next) }
        viewModelScope.launch { settingsStore.setScriptProfile(scriptId, next.name) }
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
            asr.start(asrLang, glossary).collect { event ->
                when (event) {
                    is AsrEvent.Failure -> {
                        _state.update { it.copy(voiceOn = false, voiceStatus = context.getString(R.string.voice_unavailable, event.cause)) }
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

    /** BT-пульт (HID-клавиатура): клавиша из маппинга = команда. true — съедена. */
    fun onKey(keyCode: Int, down: Boolean): Boolean {
        if (!down) return false
        val action = keyMap.entries.firstOrNull { it.value == keyCode }?.key ?: return false
        onRemote(toRemoteCommand(action))
        return true
    }

    /** Скорость меняет сам VM (профиль в состоянии), остальное исполняет экран. */
    fun onRemote(cmd: RemoteCommand) {
        when (cmd) {
            RemoteCommand.SpeedUp, RemoteCommand.SpeedDown -> _state.update { st ->
                val p = st.profile ?: return@update st
                st.copy(profile = p.copy(wpm = (p.wpm + if (cmd == RemoteCommand.SpeedUp) 10 else -10).coerceIn(40, 600)))
            }
            RemoteCommand.Restart -> onRestart()
            else -> Unit
        }
        commandChannel.trySend(cmd)
    }

    /** Веб-панель: токен на сессию, адрес приходит от сервера (порт свободный). */
    fun setRemote(enabled: Boolean) {
        if (enabled == (state.value.remoteUrl != null)) return
        if (!enabled) {
            remote.stop()
            _state.update { it.copy(remoteUrl = null) }
            return
        }
        val token = ByteArray(4).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02X".format(it) }
        viewModelScope.launch {
            val url = remote.start(
                token,
                object : WebRemoteServer.Sink {
                    override fun stateJson(): String {
                        val st = state.value
                        return RemoteProtocol.stateJson(
                            playing = playing,
                            wpm = st.profile?.wpm ?: 0,
                            active = activeIndex,
                            labels = st.segments.map { RemoteProtocol.segmentLabel(it.text) },
                        )
                    }

                    override fun onCommand(cmd: RemoteCommand) {
                        this@PrompterViewModel.onRemote(cmd)
                    }
                },
            )
            _state.update { it.copy(remoteUrl = url) }
        }
    }

    override fun onCleared() {
        remote.stop()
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
        const val ARG_QUEUE = "queue"
    }
}
