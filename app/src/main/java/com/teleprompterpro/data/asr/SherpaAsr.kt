package com.teleprompterpro.data.asr

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.teleprompterpro.R
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

sealed interface AsrEvent {
    /** Текущая гипотеза высказывания; [isFinal] — конец по эндпоинту. */
    data class Hypothesis(val text: String, val isFinal: Boolean, val voiced: Boolean) : AsrEvent
    data class Failure(val cause: String) : AsrEvent
}

/**
 * Стриминговый ASR Sherpa-ONNX (§4): AudioRecord 16 кГц → декод вне Main.
 * Модель — догруженный языковой пакет в filesDir/asr/<lang> (AsrPackStore); словарь
 * терминов подаётся hotwords-строкой только BPE-моделям (bias), остальным — fuzzy match.
 * shortcut: бинарные библиотеки только arm64-v8a — на x86_64-эмуляторе
 * старт вернёт Failure; добавлять ABI при подтверждённом спросе.
 */
@Singleton
class SherpaAsr @Inject constructor(
    @ApplicationContext private val context: Context,
    private val packs: AsrPackStore,
) {
    fun start(lang: String, glossary: List<String>): Flow<AsrEvent> = flow {
        val pack = AsrPackManifest.forLang(lang)
        if (pack == null || !packs.isInstalled(pack)) {
            emit(AsrEvent.Failure(context.getString(R.string.asr_pack_missing)))
            return@flow
        }
        val d = packs.dirFor(lang)
        val recognizer = try {
            OnlineRecognizer(
                config = OnlineRecognizerConfig(
                    modelConfig = OnlineModelConfig(
                        transducer = OnlineTransducerModelConfig(
                            encoder = File(d, "encoder.onnx").absolutePath,
                            decoder = File(d, "decoder.onnx").absolutePath,
                            joiner = File(d, "joiner.onnx").absolutePath,
                        ),
                        tokens = File(d, "tokens.txt").absolutePath,
                        numThreads = 2,
                        bpeVocab = if (pack.needsBpe) File(d, "bpe.model").absolutePath else "",
                    ),
                ),
            )
        } catch (t: Throwable) {
            // UnsatisfiedLinkError (нет ABI) или битая модель — голос просто недоступен.
            emit(AsrEvent.Failure(t.message ?: t.javaClass.simpleName))
            return@flow
        }
        var stream: OnlineStream? = null
        var record: AudioRecord? = null
        try {
            val minBuf = AudioRecord.getMinBufferSize(SampleRate, CHANNEL, ENCODING).coerceAtLeast(FrameSamples * 2)
            val rec = try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SampleRate, CHANNEL, ENCODING, minBuf * 2)
            } catch (t: SecurityException) {
                emit(AsrEvent.Failure(context.getString(R.string.asr_no_permission)))
                return@flow
            }
            record = rec
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                emit(AsrEvent.Failure(context.getString(R.string.asr_no_mic)))
                return@flow
            }
            val hotwords = if (pack.needsBpe) glossary.joinToString(" ") { it.trim() } else ""
            val st = recognizer.createStream(hotwords)
            stream = st
            rec.startRecording()
            val shorts = ShortArray(FrameSamples)
            val floats = FloatArray(FrameSamples)
            while (currentCoroutineContext().isActive) {
                val n = rec.read(shorts, 0, shorts.size)
                if (n <= 0) {
                    if (n < 0) emit(AsrEvent.Failure("AudioRecord.read=$n"))
                    continue
                }
                var energy = 0.0
                for (i in 0 until n) {
                    val v = shorts[i] / 32768f
                    floats[i] = v
                    energy += v * v
                }
                st.acceptWaveform(if (n == floats.size) floats else floats.copyOf(n), SampleRate)
                while (recognizer.isReady(st)) recognizer.decode(st)
                val result = recognizer.getResult(st)
                val voiced = sqrt(energy / n) > VoiceRms
                if (recognizer.isEndpoint(st)) {
                    emit(AsrEvent.Hypothesis(result.text, isFinal = true, voiced = voiced))
                    recognizer.reset(st)
                } else {
                    emit(AsrEvent.Hypothesis(result.text, isFinal = false, voiced = voiced))
                }
            }
        } finally {
            record?.let { runCatching { it.stop() } }
            record?.release()
            stream?.release()
            recognizer.release()
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val SampleRate = 16_000
        const val FrameSamples = 1_600 // 100 мс
        const val VoiceRms = 0.01f // ~ -40 dBFS
        const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }
}
