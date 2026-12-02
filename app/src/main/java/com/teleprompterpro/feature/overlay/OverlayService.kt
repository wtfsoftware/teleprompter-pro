package com.teleprompterpro.feature.overlay

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.Layout
import android.text.Spannable
import android.text.style.ForegroundColorSpan
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.teleprompterpro.MainActivity
import com.teleprompterpro.R
import com.teleprompterpro.data.asr.AsrEvent
import com.teleprompterpro.data.asr.SherpaAsr
import com.teleprompterpro.data.asr.resolveAsrLang
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.model.MirrorMode
import com.teleprompterpro.domain.model.ReadingProfile
import com.teleprompterpro.domain.prompter.PrompterScroll
import com.teleprompterpro.domain.prompter.SegmentTracker
import com.teleprompterpro.domain.prompter.joinSegmentsForOverlay
import com.teleprompterpro.domain.prompter.segmentRange
import com.teleprompterpro.domain.prompter.wordCount
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.domain.text.ParseTags
import com.teleprompterpro.domain.text.Segment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.ceil

/**
 * Плавающее окно суфлёра поверх приложений (этап 3): прозрачное, click-through
 * (FLAG_NOT_TOUCHABLE), текст — единственный TextView, движение только
 * translationY (перекомпоновки нет), степпер — общий PrompterScroll.
 * Управление: play/pause/voice/stop из FGS-уведомления; голосовой режим —
 * тот же SegmentTracker+ASR, что на экране суфлёра (обратный якорь — прыжок).
 */
@AndroidEntryPoint
class OverlayService : LifecycleService() {

    @Inject
    lateinit var scripts: ScriptRepository

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var asr: SherpaAsr

    private val windowManager by lazy { getSystemService(WINDOW_SERVICE) as WindowManager }

    private var root: FrameLayout? = null
    private var textView: TextView? = null
    private var countdownText: TextView? = null
    private var scroll: PrompterScroll? = null
    private var starts = IntArray(0)
    private var scriptId = 0L
    private var title = ""
    private var wpm = 130
    private var breathMs = 400
    private var playing = false
    private var frameLoop = false
    private var lastFrame = 0L
    private var countdownLeftMs = 0f
    private var shownCountdown = -1

    private var glossary: List<String> = emptyList()
    private var asrLang = "ru"
    private var tracker: SegmentTracker? = null
    private var asrJob: Job? = null
    private var voiceOn = false
    private var lastVoiceMs = 0L
    private var pendingAnchor: Int? = null

    private val activeSpan = ForegroundColorSpan(Color.WHITE)

    private val frameCb = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!frameLoop) return
            val dt = if (lastFrame == 0L) 0f
            else ((frameTimeNanos - lastFrame) / 1_000_000f).coerceAtMost(50f)
            lastFrame = frameTimeNanos

            if (countdownLeftMs > 0f) {
                countdownLeftMs -= dt
                val n = ceil(countdownLeftMs / 1000.0).toInt().coerceAtLeast(1)
                if (n != shownCountdown) {
                    countdownText?.text = n.toString()
                    shownCountdown = n
                }
                if (countdownLeftMs <= 0f) {
                    countdownText?.visibility = View.GONE
                    setPlaying(true)
                }
            } else if (playing) {
                val tv = textView
                val sc = scroll
                if (tv != null && sc != null) {
                    if (voiceOn) {
                        // Якорь из ASR: вперёд — догонка, назад — прыжок (setVoiceTarget сам решает).
                        pendingAnchor?.let {
                            pendingAnchor = null
                            sc.setVoiceTarget(it)
                            applyHighlight(sc.index)
                            savePosition(sc.index)
                        }
                    }
                    when (sc.advance(dt, if (voiceOn) tracker?.estimatedWpm ?: wpm else wpm)) {
                        PrompterScroll.Tick.SEGMENT -> {
                            applyHighlight(sc.index)
                            savePosition(sc.index)
                        }
                        PrompterScroll.Tick.FINISHED -> setPlaying(false)
                        else -> Unit
                    }
                    // Голосовой режим: тишина >=3 с после речи — авто-пауза (§4).
                    if (voiceOn && lastVoiceMs != 0L &&
                        SystemClock.elapsedRealtime() - lastVoiceMs >= SilencePauseMs
                    ) {
                        setPlaying(false)
                    }
                    tv.translationY = -sc.pos
                }
            }
            // Кадры нужны только отсчёту и движению; на паузе цикл засыпает.
            frameLoop = countdownLeftMs > 0f || playing
            if (frameLoop) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                postNotification(playing = false)
                val id = intent.getLongExtra(EXTRA_ID, 0L)
                lifecycleScope.launch { loadAndShow(id) }
            }
            ACTION_TOGGLE -> setPlaying(!playing)
            ACTION_VOICE -> setVoice(!voiceOn)
            // else: повторная доставка без extras (перезапуск системы) — останавливаемся.
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        teardownView()
        super.onDestroy()
    }

    private suspend fun loadAndShow(id: Long) {
        val script = scripts.byId(id)
        if (script == null) {
            stopSelf()
            return
        }
        val segments = ParseTags.parse(script.body)
        if (segments.isEmpty()) {
            stopSelf()
            return
        }
        val settings = settingsStore.settings.first()
        settingsStore.setLastScript(id)
        val profile = settings.profiles.firstOrNull { it.name == settings.scriptProfiles[id] }
            ?: settings.profiles.first { it.name == settings.activeProfileName }

        teardownView()
        scriptId = id
        title = script.title
        wpm = profile.wpm
        breathMs = profile.breathMs
        glossary = settings.glossary
        val locales = resources.configuration.locales
        asrLang = resolveAsrLang(settings.asrLang, (0 until locales.size()).map { locales[it].language })
        tracker = SegmentTracker(segments.map { it.text }, glossary)
        buildView(segments, profile, script.lastSegmentIndex)
        postNotification(playing = false)
    }

    private fun buildView(segments: List<Segment>, profile: ReadingProfile, resumeIndex: Int) {
        val density = resources.displayMetrics.density
        val (text, segStarts) = joinSegmentsForOverlay(segments)
        starts = segStarts

        val tv = TextView(this).apply {
            setText(text, TextView.BufferType.SPANNABLE)
            setTextColor(Color.parseColor("#555555"))
            textSize = profile.fontSizeSp
            typeface = if (profile.fontFamily == "serif") Typeface.SERIF else Typeface.SANS_SERIF
            setLineSpacing(textSize * (profile.lineSpacing - 1f), 1f)
            setShadowLayer(6f * density, 0f, 0f, Color.parseColor("#CC000000"))
            setPadding((24 * density).toInt(), 0, (24 * density).toInt(), 0)
            when (profile.mirror) {
                MirrorMode.NONE -> Unit
                MirrorMode.X -> scaleX = -1f
                MirrorMode.Y -> scaleY = -1f
                MirrorMode.XY -> {
                    scaleX = -1f
                    scaleY = -1f
                }
            }
        }
        if (profile.invert) {
            // Инверсия — ColorFilter на аппаратном слое View, не перекраска текста (AGENTS.md §5).
            tv.setLayerType(
                View.LAYER_TYPE_HARDWARE,
                Paint().apply {
                    colorFilter = ColorMatrixColorFilter(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    )
                },
            )
        }

        val container = FrameLayout(this)
        val cueY = (resources.displayMetrics.heightPixels * profile.cueLine).toInt()
        container.addView(
            tv,
            FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = cueY },
        )
        val countdown = TextView(this).apply {
            textSize = 110f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = View.VISIBLE
        }
        container.addView(
            countdown,
            FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
            ),
        )
        windowManager.addView(container, overlayParams())
        root = container
        textView = tv
        countdownText = countdown

        container.viewTreeObserver.addOnGlobalLayoutListener(object : OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                val layout = tv.layout
                if (root === container && layout != null && container.height > 0) {
                    container.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    buildScroll(segments, resumeIndex, layout, container.height)
                }
            }
        })
    }

    private fun buildScroll(segments: List<Segment>, resumeIndex: Int, layout: Layout, containerH: Int) {
        val tv = textView ?: return
        val n = segments.size
        val tops = FloatArray(n) {
            (tv.totalPaddingTop + layout.getLineTop(layout.getLineForOffset(starts[it]))).toFloat()
        }
        val heights = FloatArray(n) { (if (it < n - 1) tops[it + 1] else layout.height.toFloat()) - tops[it] }
        scroll = PrompterScroll(
            tops = tops.toList(),
            heights = heights.toList(),
            words = segments.map { wordCount(it.text) },
            pauseBeforeMs = segments.map { it.pauseBeforeMs },
            speedFactors = segments.map { it.speedFactor },
            contentHeight = layout.height + containerH * TAIL_FRACTION,
            breathMs = breathMs,
        ).also {
            it.seek(resumeIndex.coerceIn(0, n - 1))
            tracker?.resetTo(it.index)
            pendingAnchor = null
            applyHighlight(it.index)
            tv.translationY = -it.pos
        }
        countdownLeftMs = COUNTDOWN_MS
        shownCountdown = -1
        setPlaying(true)
    }

    private fun applyHighlight(index: Int) {
        val sp = textView?.text as? Spannable ?: return
        sp.removeSpan(activeSpan)
        val (start, end) = segmentRange(starts, sp.length, index)
        sp.setSpan(activeSpan, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun setPlaying(value: Boolean) {
        playing = value
        lastFrame = 0L
        postNotification(playing = value)
        if (value && !frameLoop) {
            frameLoop = true
            Choreographer.getInstance().postFrameCallback(frameCb)
        }
    }

    /** Голос из уведомления: тот же траектор, что на экране; сбой — честный Toast и выключение. */
    private fun setVoice(value: Boolean) {
        if (value == voiceOn) return
        asrJob?.cancel()
        asrJob = null
        voiceOn = value
        lastVoiceMs = 0L
        pendingAnchor = null
        if (!value) scroll?.clearVoiceTarget()
        postNotification(playing = playing)
        if (!value) return
        asrJob = lifecycleScope.launch {
            asr.start(asrLang, glossary).collect { event ->
                when (event) {
                    is AsrEvent.Failure -> {
                        Toast.makeText(this@OverlayService, event.cause, Toast.LENGTH_SHORT).show()
                        setVoice(false)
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

    private fun savePosition(index: Int) {
        lifecycleScope.launch { scripts.setLastSegment(scriptId, index) }
    }

    private fun postNotification(playing: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.prompter_title), NotificationManager.IMPORTANCE_LOW),
        )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val toggle = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_TOGGLE), flags,
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), flags,
        )
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), flags)
        val voice = PendingIntent.getService(
            this, 4, Intent(this, OverlayService::class.java).setAction(ACTION_VOICE), flags,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title.ifBlank { getString(R.string.prompter_title) })
            .setContentText(if (playing) getString(R.string.notif_playing) else getString(R.string.notif_paused))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, if (playing) getString(R.string.notif_paused) else getString(R.string.notif_play), toggle)
            .addAction(
                0,
                if (voiceOn) getString(R.string.notif_voice_stop) else getString(R.string.notif_voice_start),
                voice,
            )
            .addAction(0, getString(R.string.notif_stop), stop)
            .build()
        // Тип FGS сообщаем только с API 34: раньше specialUse система не знает.
        // microphone — только когда голос реально включён и разрешение выдано
        // (иначе startForeground на 34+ кидает SecurityException).
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            if (voiceOn && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            t
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun teardownView() {
        frameLoop = false
        Choreographer.getInstance().removeFrameCallback(frameCb)
        root?.let { runCatching { windowManager.removeView(it) } }
        root = null
        textView = null
        countdownText = null
        scroll = null
    }

    private fun overlayParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    companion object {
        const val ACTION_START = "com.teleprompterpro.action.OVERLAY_START"
        const val ACTION_TOGGLE = "com.teleprompterpro.action.OVERLAY_TOGGLE"
        const val ACTION_VOICE = "com.teleprompterpro.action.OVERLAY_VOICE"
        const val ACTION_STOP = "com.teleprompterpro.action.OVERLAY_STOP"
        const val EXTRA_ID = "scriptId"

        private const val CHANNEL_ID = "prompter_overlay"
        private const val NOTIFICATION_ID = 42
        private const val TAIL_FRACTION = 0.6f
        private const val COUNTDOWN_MS = 3000f
        private const val SilencePauseMs = 3_000L

        fun start(context: Context, scriptId: Long) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, OverlayService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_ID, scriptId)
                },
            )
        }
    }
}
