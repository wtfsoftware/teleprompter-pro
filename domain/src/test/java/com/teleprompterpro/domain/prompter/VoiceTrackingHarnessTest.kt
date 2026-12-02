package com.teleprompterpro.domain.prompter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Чанк 6: офлайн-харнес качества голоса (§4) — replay реальных гипотез стримингового
 * ASR. Фикстуры построены tools/voice-harness: нейро-синтезированная речь (edge-tts) с
 * эмуляцией живого чтеца (дрейф темпа −12..+8% по предложениям, неровные паузы 1.7..2.2 с)
 * прогнана через production-пакеты моделей (скачаны из релиза asr-models-v1, sha256 по
 * AsrPackManifest) с параметрами SherpaAsr (16 кГц, кадры 100 мс,
 * эндпоинт 2.4/1.4/20). Здесь те же гипотезы идут через живой SegmentTracker — якорь обязан
 * пройти весь сценарий по порядку, как на устройстве.
 *
 * shortcut: синтезированная речь вместо записи живого чтеца — заменить фикстурами
 * пользователя при появлении (регенерация: README в шапках tools/voice-harness).
 */
class VoiceTrackingHarnessTest {

    private data class Event(val ms: Long, val final: Boolean, val voiced: Boolean, val text: String)

    private fun readRes(path: String) =
        checkNotNull(javaClass.getResourceAsStream(path)).bufferedReader().readText()

    private fun load(lang: String): Pair<List<String>, List<Event>> {
        val segments = readRes("/voice/${lang}_segments.txt").lines().filter { it.isNotBlank() }
        val events = readRes("/voice/${lang}_events.tsv").lines().filter { it.isNotBlank() }.map { line ->
            val p = line.split('\t')
            Event(p[0].toLong(), p[1] == "1", p[2] == "1", p.getOrElse(3) { "" })
        }
        return segments to events
    }

    private fun assertFullTracking(lang: String) {
        val (segments, events) = load(lang)
        val tracker = SegmentTracker(segments)
        val visited = sortedSetOf<Int>()
        for (e in events) tracker.offer(e.text, e.ms)?.let { visited += it }
        assertEquals("якорь должен дойти до последнего сегмента ($lang)", segments.lastIndex, tracker.index)
        assertEquals("каждый сегмент взят по порядку, без пропусков ($lang)", (1..segments.lastIndex).toSet(), visited)
        val wpm = tracker.estimatedWpm
        assertNotNull("оценка темпа появилась ($lang)", wpm)
        assertTrue("оценка темпа в правдоподобной полосе: $wpm", wpm != null && wpm in 50..300)
    }

    private val langs = listOf("ru", "en", "es", "fr", "de", "zh")

    @Test
    fun speechTracksEverySegmentInOrder() {
        for (lang in langs) assertFullTracking(lang)
    }

    /** Тишина >= SilencePauseMs (3 с) после последней речи — условие авто-паузы §4. */
    @Test
    fun trailingSilenceReachesAutoPauseCondition() {
        for (lang in langs) {
            val (_, events) = load(lang)
            val lastVoiced = checkNotNull(events.lastOrNull { it.voiced }) { "$lang: нет речи в фикстуре" }
            val trailing = events.last().ms - lastVoiced.ms
            assertTrue("$lang: хвост тишины ${trailing}мс должен включать 3 с", trailing >= 3_000)
        }
    }

    /** Межфразовые паузы живой читки (1.7..2.2 с) НЕ должны ложно триггерить авто-паузу. */
    @Test
    fun interSentenceGapsNeverReachAutoPauseCondition() {
        for (lang in langs) {
            val (_, events) = load(lang)
            val lastVoicedMs = checkNotNull(events.lastOrNull { it.voiced }).ms
            // Мерка — длительность блока тишины (flip voiced=1 -> voiced=0 -> voiced=1),
            // как в живом аудио; события гипотез идут всплесками, разрывы между
            // voiced-событиями внутри речи эту длительность завышают.
            var maxSilence = 0L
            var silenceStart = -1L
            for (e in events) {
                if (e.ms >= lastVoicedMs) break
                if (!e.voiced && silenceStart < 0) silenceStart = e.ms
                if (e.voiced && silenceStart >= 0) {
                    maxSilence = maxOf(maxSilence, e.ms - silenceStart)
                    silenceStart = -1
                }
            }
            assertTrue("$lang: пауза внутри текста ${maxSilence}мс не должна достигать 3 с", maxSilence < 3_000)
        }
    }
}
