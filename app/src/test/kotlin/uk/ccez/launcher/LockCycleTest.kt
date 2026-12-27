package uk.ccez.launcher

import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockCycleTest {
    @Test fun redrawsAndRepeatedWakesWaitForUnlock() {
        val cycle = LockCycle()
        val first = cycle.locked()
        assertEquals("كَوْكَب", first.word)
        repeat(8) { assertEquals(first, cycle.locked()) }
        val restarted = LockCycle(cycle.turn, cycle.ready)
        assertEquals(first, restarted.locked())
        repeat(3) { restarted.unlocked() }
        assertEquals("कमल", restarted.locked().word)
        assertEquals(1L, restarted.turn)
        val afterUnlock = LockCycle(restarted.turn, ready = true)
        assertEquals("火", afterUnlock.locked().letter)
        afterUnlock.unlocked()
        assertEquals("花", afterUnlock.locked().letter)
    }

    @Test fun allScriptsRotateIndependentlyWithoutSkipping() {
        val decks = LetterExamples.decks
        assertEquals(listOf(28, 46, 28, 28), decks.map { it.size })
        for ((offset, deck) in decks.withIndex()) {
            assertEquals(deck.size, deck.distinctBy { it.letter }.size)
            repeat(deck.size * 3) { i ->
                val example = LetterExamples.at(i.toLong() * decks.size + offset)
                assertEquals(listOf("ar", "hi", "zh", "ja")[offset], example.lang)
                assertEquals(deck[i % deck.size], example)
                if (example.lang == "ja" || example.lang == "zh") assertTrue(example.reading.startsWith(example.sound))
                if (example.lang == "ja") assertTrue(example.reading.all { it in 'ぁ'..'ん' })
                assertTrue(example.highlight.contains(example.letter))
                assertTrue(example.word.contains(example.highlight))
                assertTrue(example.reading.isNotBlank() && example.meaning.isNotBlank() && example.sound.isNotBlank())
            }
        }
    }

    @Test fun eachHanziHasItsOwnGlossAndTheColorOfItsWrittenTone() {
        val marks = mapOf(
            '\u0304' to Tone.First, '\u0301' to Tone.Second,
            '\u030c' to Tone.Third, '\u0300' to Tone.Fourth,
        )
        for (example in LetterExamples.chinese) {
            assertEquals(2, example.hanzi.size)
            assertEquals(example.word, example.hanzi.joinToString("") { it.glyph })
            assertEquals(example.reading, example.hanzi.joinToString("") { it.pinyin })
            for (part in example.hanzi) {
                assertTrue(part.gloss.isNotBlank() && part.pinyin.isNotBlank())
                val decomposed = Normalizer.normalize(part.pinyin, Normalizer.Form.NFD)
                assertEquals(part.pinyin, decomposed.firstNotNullOfOrNull { marks[it] } ?: Tone.Neutral, part.tone)
            }
        }
    }
}
