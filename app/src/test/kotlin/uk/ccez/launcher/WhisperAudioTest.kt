package uk.ccez.launcher

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperAudioTest {
    @Test fun meterShowsRepeatedQuietSamplesAndLeavesSilenceFlat() {
        var voice = VoiceState().sample(0f).sample(.02f).sample(.02f)
        assertEquals(0f, voice.levels.first())
        assertTrue(voice.levels[1] in 0.2f..0.4f)
        assertEquals(voice.levels[1], voice.levels[2])
        assertEquals(voice.levels, voice.preview("words").levels)
        repeat(50) { voice = voice.sample(2f) }
        assertEquals(List(VoiceState.METER_BARS) { 1f }, voice.levels)
        assertEquals(voice, voice.sample(Float.NaN))
        val stopped = voice.copy(listening = false)
        assertEquals(stopped, stopped.sample(0f))
    }

    private val audio = WhisperAudio()
    private val quiet = ByteArray(3200)
    private val voiced = ByteArray(3200) { if (it % 2 == 0) 0 else 4 }

    @Test fun shortWindowsFollowSpeechButFinalUsesEverySample() = runBlocking {
        val recording = ByteArrayOutputStream()
        val decoded = mutableListOf<ByteArray>()
        val shown = mutableListOf<String>()
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            audio.transcribe({
                decoded.add(it)
                when (decoded.size) {
                    1 -> null
                    2 -> " "
                    else -> "pass ${decoded.size}"
                }
            }) { shown.add(it) }
        }
        repeat(60) { i ->
            val block = if (i < 10) quiet else voiced.copyOf().also { it[0] = i.toByte() }
            recording.write(block)
            assertFalse(audio.append(block, block.size))
            yield()
            if (i < 17) assertTrue(decoded.isEmpty())
        }
        assertEquals(listOf("pass 3", "pass 4", "pass 5"), shown)
        assertEquals(4 * 32000, decoded.last().size)
        assertEquals(57, decoded.last()[decoded.last().size - voiced.size].toInt())
        assertFalse(result.isCompleted)
        assertTrue(audio.finish())
        assertEquals("pass 6", result.await())
        assertArrayEquals(recording.toByteArray(), decoded.last())
        assertEquals(3, shown.size)
    }

    @Test fun busyDecoderSkipsPreviewsAndFinishingDropsLateWords() = runBlocking {
        val sizes = mutableListOf<Int>()
        val result = async(start = CoroutineStart.UNDISPATCHED) {
            audio.transcribe({
                sizes.add(it.size)
                if (sizes.size == 1) {
                    repeat(30) { audio.append(voiced, voiced.size) }
                    audio.finish()
                    "stale preview"
                } else "full question"
            }) { error("late preview") }
        }
        repeat(8) { audio.append(voiced, voiced.size) }
        assertEquals("full question", result.await())
        assertEquals(listOf(8 * voiced.size, 38 * voiced.size), sizes)
    }

    @Test fun silenceAndCancellationNeverBecomeQuestions() = runBlocking {
        val silence = async(start = CoroutineStart.UNDISPATCHED) {
            audio.transcribe({ error("silent decode") }) { error("silent preview") }
        }
        repeat(40) { audio.append(quiet, quiet.size) }
        assertFalse(audio.finish())
        assertNull(silence.await())
        val cancelled = WhisperAudio()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            cancelled.transcribe({ error("cancelled decode") }) { error("cancelled preview") }
        }
        repeat(5) { cancelled.append(voiced, voiced.size) }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
