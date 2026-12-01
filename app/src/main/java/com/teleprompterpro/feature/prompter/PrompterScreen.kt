package com.teleprompterpro.feature.prompter

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teleprompterpro.R
import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.control.RemoteCommand
import com.teleprompterpro.domain.prompter.PrompterScroll
import com.teleprompterpro.domain.prompter.wordCount
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/**
 * Экран суфлёра (AGENTS.md §4): позиция движется только через graphicsLayer
 * (state читается внутри блока слоя — рекомпозиции дерева текста нет),
 * зеркалирование и инверсия — на том же аппаратном слое.
 */
@Composable
fun PrompterScreen(
    onExit: () -> Unit,
    onPlayNext: (List<Long>) -> Unit,
    viewModel: PrompterViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.nextScript.collect { onPlayNext(it) }
    }

    val context = LocalContext.current
    val micPermissionDenied = stringResource(R.string.need_mic_permission)
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setVoice(true) else viewModel.voiceUnavailable(micPermissionDenied)
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Иммерсив (требование пользователя 2026-12-01): на время чтения нет системных
        // панелей; вызов — жестом от края, на стекло они не попадают.
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            viewModel.savePosition()
        }
    }

    val profile = state.profile
    if (profile == null || state.segments.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text(
                if (state.ready) stringResource(R.string.empty_script) else stringResource(R.string.loading),
                color = Color(0xFF999999),
                fontSize = 20.sp,
            )
        }
        IconButton(
            onClick = onExit,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(8.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.exit), tint = Color.White)
        }
        return
    }

    val segments = state.segments
    val density = LocalDensity.current

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var contentHeightPx by remember { mutableFloatStateOf(0f) }
    val cueYPx = containerSize.height * profile.cueLine
    val tailPx = containerSize.height * 0.60f

    val tops = remember(segments) { FloatArray(segments.size) }
    val heights = remember(segments) { FloatArray(segments.size) }
    var measurePasses by remember(segments) { mutableIntStateOf(0) }

    val scroll = remember { mutableStateOf<PrompterScroll?>(null) }
    val offsetPx = remember { mutableFloatStateOf(0f) }
    var activeIdx by remember(segments) { mutableIntStateOf(state.startSegment) }
    var playing by remember { mutableStateOf(false) }
    var countdown by remember(segments) { mutableIntStateOf(3) }
    var showRemote by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    // BT-пульт — HID-клавиатура: клавиши приходят сфокусированному узлу.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val invertFilter = InvertFilter

    val textStyle = TextStyle(
        fontFamily = if (profile.fontFamily == "serif") FontFamily.Serif else FontFamily.Default,
        fontSize = profile.fontSizeSp.sp,
        lineHeight = (profile.fontSizeSp * profile.lineSpacing).sp,
    )

    // Собираем степпер после полной разметки сегментов; при пересборке держим текущий сегмент.
    LaunchedEffect(measurePasses, contentHeightPx, containerSize, profile) {
        if (measurePasses < segments.size || contentHeightPx <= 0f || containerSize.height == 0) {
            return@LaunchedEffect
        }
        val sc = PrompterScroll(
            tops = tops.toList(),
            heights = heights.toList(),
            words = segments.map { wordCount(it.text) },
            pauseBeforeMs = segments.map { it.pauseBeforeMs },
            speedFactors = segments.map { it.speedFactor },
            contentHeight = contentHeightPx,
            breathMs = profile.breathMs,
        )
        sc.seek(if (scroll.value != null) activeIdx else state.startSegment)
        scroll.value = sc
        offsetPx.floatValue = sc.pos
    }

    // Обратный отсчёт 3-2-1, затем старт.
    LaunchedEffect(segments) {
        while (countdown > 0) {
            delay(1_000)
            countdown--
        }
        playing = true
        viewModel.onPlayingChanged(true)
    }

    // Кадровый цикл: единственный источник движения текста.
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var lastFrame = 0L
        while (isActive) {
            withFrameNanos { t ->
                // Кадр-гигант (торможение/фон) не должен телепортировать текст: прирост <= 50 мс.
                val dt = if (lastFrame == 0L) 0f else ((t - lastFrame) / 1_000_000f).coerceAtMost(50f)
                lastFrame = t
                val sc = scroll.value ?: return@withFrameNanos
                if (state.voiceOn) {
                    viewModel.takeVoiceTarget()?.let { sc.setVoiceTarget(it) }
                } else {
                    sc.clearVoiceTarget()
                }
                // wpm читаем из state каждый кадр: смена скорости панелями/вебом
                // действует сразу, а не только после перезапуска цикла кадров.
                sc.advance(dt, viewModel.voiceWpm() ?: state.profile?.wpm ?: profile.wpm)
                offsetPx.floatValue = sc.pos
                if (sc.index != activeIdx) {
                    activeIdx = sc.index
                    viewModel.onActiveSegment(sc.index)
                }
                if (sc.finished) {
                    if (state.loop) {
                        sc.seek(0)
                        offsetPx.floatValue = 0f
                        activeIdx = 0
                        viewModel.onActiveSegment(0)
                        viewModel.onRestart()
                    } else {
                        playing = false
                        viewModel.onFinish()
                    }
                }
                // Голосовой режим: тишина >=3 с после речи — авто-пауза (§4).
                if (state.voiceOn && playing && viewModel.silenceMs() >= SilencePauseMs) {
                    playing = false
                    viewModel.onPlayingChanged(false)
                }
            }
        }
    }

    // Команды пультов (BT HID и веб): экран владеет scroll и playing.
    LaunchedEffect(Unit) {
        viewModel.commands.collect { cmd ->
            val sc = scroll.value ?: return@collect
            fun seekTo(i: Int) {
                sc.seek(i)
                offsetPx.floatValue = sc.pos
                activeIdx = sc.index
                viewModel.onActiveSegment(sc.index)
            }
            when (cmd) {
                RemoteCommand.TogglePlay -> {
                    playing = !playing
                    viewModel.onPlayingChanged(playing)
                }
                RemoteCommand.Prev -> seekTo(activeIdx - 1)
                RemoteCommand.Next -> seekTo(activeIdx + 1)
                is RemoteCommand.Jump -> seekTo(cmd.index)
                RemoteCommand.Restart -> seekTo(0)
                else -> Unit // скорость VM уже применил к профилю в состоянии
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable(interactionSource = remember { MutableInteractionSource() })
            .onPreviewKeyEvent { viewModel.onKey(it.nativeKeyEvent.keyCode, it.type == KeyEventType.KeyDown) }
            .onSizeChanged { containerSize = it }
            .clickable(enabled = countdown == 0 && !state.finished) {
                playing = !playing
                viewModel.onPlayingChanged(playing)
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = -offsetPx.floatValue
                    when (profile.mirror) {
                        MirrorMode.NONE -> {}
                        MirrorMode.X -> scaleX = -1f
                        MirrorMode.Y -> scaleY = -1f
                        MirrorMode.XY -> {
                            scaleX = -1f
                            scaleY = -1f
                        }
                    }
                    if (profile.invert) colorFilter = invertFilter
                }
                .padding(horizontal = 24.dp)
                .offset { IntOffset(0, cueYPx.roundToInt()) }
                .onSizeChanged { contentHeightPx = it.height.toFloat() },
        ) {
            segments.forEachIndexed { i, segment ->
                Text(
                    text = segment.text,
                    style = textStyle,
                    color = if (i == activeIdx) Color.White else Color(0xFF555555),
                    modifier = Modifier
                        .clickable(enabled = countdown == 0 && !state.finished) {
                            // Тап по сегменту — ручной якорь поверх распознавания (§4).
                            scroll.value?.let {
                                it.seek(i)
                                offsetPx.floatValue = it.pos
                            }
                            activeIdx = i
                            viewModel.onActiveSegment(i)
                            viewModel.onManualAnchor(i)
                        }
                        .onGloballyPositioned { c ->
                        val y = c.positionInParent().y
                        val h = c.size.height.toFloat()
                        if (tops[i] != y || heights[i] != h) {
                            tops[i] = y
                            heights[i] = h
                            measurePasses++
                        }
                    },
                )
            }
            Spacer(Modifier.height(with(density) { tailPx.toDp() }))
        }

        // Линия фокуса — поверх, не зеркалится (симметрична).
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .offset { IntOffset(0, cueYPx.roundToInt()) }
                .background(Color(0xFF777777)),
        )

        // Индикатор прогресса у правого края: видно боковым зрением, где в сценарии.
        // Чтение offset внутри drawBehind — инвалидация только draw-фазы, без рекомпозиции.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(0.8f)
                .padding(end = 2.dp)
                .width(3.dp)
                .drawBehind {
                    drawRect(Color(0x22FFFFFF))
                    val total = contentHeightPx
                    if (total > 0f) {
                        drawRect(
                            Color(0xAA66BB6A),
                            size = Size(size.width, size.height * (offsetPx.floatValue / total).coerceIn(0f, 1f)),
                        )
                    }
                },
        )

        // Панель управления — только когда чтение остановлено (тап = пауза + панель);
        // во время проигрывания на стекле остаются текст и линия фокуса.
        if (countdown > 0 || !playing || state.finished) {
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + androidx.compose.foundation.layout.WindowInsetsSides.Top))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.savePosition(activeIdx); onExit() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.exit), tint = Color.White)
            }
            IconButton(
                onClick = {
                    scroll.value?.seek(0)
                    offsetPx.floatValue = 0f
                    activeIdx = 0
                    playing = false
                    countdown = 3
                    viewModel.onRestart()
                },
            ) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.restart), tint = Color.White)
            }
            TextButton(
                onClick = {
                    if (state.voiceOn) {
                        viewModel.setVoice(false)
                    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.setVoice(true)
                    } else {
                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            ) {
                Text(
                    "MIC",
                    color = if (state.voiceOn) Color(0xFF66BB6A) else Color(0xFF888888),
                    fontSize = 13.sp,
                )
            }
            TextButton(
                onClick = {
                    // Выкл — только из открытого диалога: один тап не прячет адрес случайно.
                    if (state.remoteUrl == null) {
                        viewModel.setRemote(true)
                        showRemote = true
                    } else if (showRemote) {
                        viewModel.setRemote(false)
                        showRemote = false
                    } else {
                        showRemote = true
                    }
                },
            ) {
                Text(
                    "WEB",
                    color = if (state.remoteUrl != null) Color(0xFF66BB6A) else Color(0xFF888888),
                    fontSize = 13.sp,
                )
            }
            // Скорость reading-сессии под руками: те же ±10, что у веб-пульта.
            TextButton(onClick = { viewModel.onRemote(RemoteCommand.SpeedDown) }) {
                Text("-", color = Color(0xFFBBBBBB), fontSize = 18.sp)
            }
            Text("${profile.wpm}", color = Color(0xFF999999), fontSize = 13.sp)
            TextButton(onClick = { viewModel.onRemote(RemoteCommand.SpeedUp) }) {
                Text("+", color = Color(0xFFBBBBBB), fontSize = 18.sp)
            }
            // Размер шрифта сессии: компактные кнопки, чтобы панель влезала целиком.
            TextButton(
                onClick = { viewModel.onFontDelta(-2f) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.widthIn(min = 0.dp),
            ) {
                Text("A-", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            }
            TextButton(
                onClick = { viewModel.onFontDelta(2f) },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                modifier = Modifier.widthIn(min = 0.dp),
            ) {
                Text("A+", color = Color(0xFFBBBBBB), fontSize = 13.sp)
            }
            TextButton(onClick = viewModel::onLoopToggle) {
                Text(
                    "LOOP",
                    color = if (state.loop) Color(0xFF66BB6A) else Color(0xFF888888),
                    fontSize = 13.sp,
                )
            }
            // Профиль сценария: тап — следующий по кругу, закрепляется за сценарием.
            TextButton(onClick = viewModel::onProfileNext) {
                Text(profile.name, color = Color(0xFFBBBBBB), fontSize = 13.sp, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text(formatTime(state.elapsedSec), color = Color(0xFF999999), fontSize = 14.sp)
            state.remainingSec?.let {
                Text(" · ~${formatTime(it)}", color = Color(0xFF666666), fontSize = 14.sp)
            }
            state.voiceStatus?.let {
                Text(" · $it", color = Color(0xFFE57373), fontSize = 12.sp)
            }
        }
        }

        if (countdown > 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("$countdown", color = Color.White, fontSize = 110.sp)
            }
        }

        if (showRemote) {
            val url = state.remoteUrl
            AlertDialog(
                onDismissRequest = { showRemote = false },
                containerColor = Color(0xFF111111),
                title = { Text(stringResource(R.string.web_remote)) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (url != null) {
                            QrImage(url, 220.dp)
                            Spacer(Modifier.height(8.dp))
                            Text(url, fontSize = 12.sp)
                            Text(stringResource(R.string.web_remote_note), fontSize = 12.sp)
                        } else {
                            Text(stringResource(R.string.web_remote_down))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showRemote = false }) { Text(stringResource(R.string.close)) } },
            )
        }

        if (state.finished) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE0000000))
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.script_finished), color = Color.White, fontSize = 24.sp)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            scroll.value?.seek(0)
                            offsetPx.floatValue = 0f
                            activeIdx = 0
                            playing = false
                            countdown = 3
                            viewModel.onRestart()
                        },
                    ) { Text(stringResource(R.string.restart)) }
                    OutlinedButton(onClick = onExit) { Text(stringResource(R.string.quit)) }
                }
            }
        }
    }
}

private const val SilencePauseMs = 3_000L

private fun formatTime(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

// Инверсия цвета матрицей 4x5 (scale -1 + смещение 255) — работает на аппаратном слое.
private val InvertFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)
