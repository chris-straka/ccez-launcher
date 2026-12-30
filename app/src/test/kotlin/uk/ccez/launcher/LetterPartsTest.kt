package uk.ccez.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterPartsTest {
    @Test fun combiningMarksAndConjunctsBelongToTheirBase() {
        for (offset in 0..3) {
            val part = checkNotNull(letterAt("hi", "क्षिति", offset))
            assertEquals("क्षि", part.glyph)
            assertEquals(listOf("क", "◌्", "ष", "◌ि"), part.parts.map { it.glyph })
        }
        val joined = checkNotNull(letterAt("ar", "كَتَبَ", 3))
        assertEquals("medial", joined.note)
        assertEquals("◌َ", joined.parts.single().glyph)
        assertEquals(listOf("isolated", "initial", "medial", "final"), joined.forms.map { it.note })
    }

    @Test fun useTheTappedOccurrenceAndSkipNonLetters() {
        val decomposed = "한국"
        for (offset in 0..2) assertEquals("한", letterAt("ko", decomposed, offset)?.glyph)
        assertEquals("국", letterAt("ko", decomposed, 3)?.glyph)
        assertNull(letterAt("ko", "한 국", 1))
        assertNull(letterAt("ja", "食べ物", 1))
        assertEquals("物", letterAt("ja", "食べ物", 2)?.glyph)
        assertNull(letterAt("fr", "livre", 3))
    }
}
