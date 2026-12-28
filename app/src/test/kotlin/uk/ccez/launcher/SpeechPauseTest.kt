package uk.ccez.launcher

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechPauseTest {
    private val quiet = ByteArray(640)
    private val sound = ByteArray(640) { if (it % 2 == 0) 0 else 4 }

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
