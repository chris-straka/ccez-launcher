package uk.ccez.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPauseTest {
    private val quiet = ByteArray(640)
    private val sound = ByteArray(640) { if (it % 2 == 0) 0 else 4 }

    private fun frame(level: Int) = ByteArray(640) { i ->
        val sample = if (i % 4 < 2) level else -level
        (sample shr (8 * (i % 2))).toByte()
    }

    @Test fun quietSpeechCanStartButSteadyRoomNoiseCannot() {
        val pause = SpeechPause()
        repeat(60) { assertFalse(pause.ended(frame(100), 640)) }
        assertFalse(pause.heard)
        assertFalse(pause.ended(frame(260), 640))
        repeat(20) { assertFalse(pause.ended(frame(100), 640)) }
        assertFalse(pause.heard)
        for (level in listOf(90, 205, 215, 170, 100)) assertFalse(pause.ended(frame(level), 640))
        assertTrue(pause.heard)
        repeat(54) { assertFalse(pause.ended(quiet, 640)) }
        assertTrue(pause.ended(quiet, 640))
    }

    @Test fun briefNoiseDoesNotStartAnUtterance() {
        val pause = SpeechPause()
        repeat(4) { assertFalse(pause.ended(sound, sound.size)) }
        repeat(345) { assertFalse(pause.ended(quiet, quiet.size)) }
        assertTrue(pause.ended(quiet, quiet.size))
        assertFalse(pause.heard)
    }

    @Test fun onePauseBetweenWordsAndAnotherToFinish() {
        val pause = SpeechPause()
        repeat(6) { assertFalse(pause.ended(sound, sound.size)) }
        assertTrue(pause.heard)
        repeat(40) { assertFalse(pause.ended(quiet, quiet.size)) }
        repeat(6) { assertFalse(pause.ended(sound, sound.size)) }
        repeat(54) { assertFalse(pause.ended(quiet, quiet.size)) }
        assertTrue(pause.ended(quiet, quiet.size))
    }
}
