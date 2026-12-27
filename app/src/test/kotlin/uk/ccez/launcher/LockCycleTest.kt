package uk.ccez.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockCycleTest {
    @Test fun redrawsAndRepeatedWakesWaitForUnlock() {
        val cycle = LockCycle()
        val first = cycle.locked()
        assertEquals("كِتَاب", first.word)
        repeat(8) { assertEquals(first, cycle.locked()) }
        val restarted = LockCycle(cycle.turn, cycle.ready)
        assertEquals(first, restarted.locked())
        repeat(3) { restarted.unlocked() }
        assertEquals("किताब", restarted.locked().word)
        assertEquals(1L, restarted.turn)
        val afterUnlock = LockCycle(restarted.turn, ready = true)
        assertEquals("ب", afterUnlock.locked().letter)
    }

    @Test fun bothAlphabetsRotateIndependentlyWithoutSkipping() {
        for ((offset, deck) in listOf(LetterExamples.arabic, LetterExamples.hindi).withIndex()) {
            assertEquals(if (offset == 0) 28 else 46, deck.size)
            assertEquals(deck.size, deck.distinctBy { it.letter }.size)
            repeat(deck.size * 3) { i ->
                val example = LetterExamples.at(i * 2L + offset)
                assertEquals(if (offset == 0) "ar" else "hi", example.lang)
                assertEquals(deck[i % deck.size], example)
                assertTrue(example.highlight.contains(example.letter))
                assertTrue(example.word.contains(example.highlight))
                assertTrue(example.reading.isNotBlank() && example.meaning.isNotBlank() && example.sound.isNotBlank())
            }
        }
    }
}
