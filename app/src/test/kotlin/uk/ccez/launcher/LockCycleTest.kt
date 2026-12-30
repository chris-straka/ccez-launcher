package uk.ccez.launcher

import java.text.Normalizer
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockCycleTest {
    @Test fun askGetsTheDisplayedCardOnlyAfterUnlockEvenIfTheShortcutAlreadyPlayed() {
        val session = LastLockWord()
        val card = LetterExamples.japanese.first().copy(savedWord = "火山")
        session.shown(card)
        assertEquals(null, session.recent)
        assertEquals(SpokenWord(card.reading, "ja"), session.take(10))
        session.unlocked(12)
        val shown = session.recent
        assertEquals(card, shown?.card)
        session.unlocked(40)
        assertTrue(shown === session.recent)
        assertEquals(null, session.take(50))
        session.shown(LetterExamples.hindi.first())
        assertEquals(null, session.recent)
        session.clear()
        session.unlocked(60)
        assertEquals(null, session.recent)
    }

    @Test fun hidingExamplesKeepsSavedWordsEvenIfAnEntireAlphabetIsHidden() {
        val gone = LetterExamples.arabic.map { it.exampleId }.toSet()
        val hindi = LetterExamples.hindi
        val cards = LockDecks(emptyMap(), gone + hindi.first().exampleId)
        repeat(hindi.size * 2) { i -> assertEquals(hindi[1 + i % (hindi.size - 1)], cards.at(i.toLong())) }
        val all = gone + hindi.map { it.exampleId }
        assertTrue(LockDecks(emptyMap(), all).isEmpty)
        val saved = LetterExamples.arabic.first().copy(savedWord = "كوكب")
        val personal = LockDecks(mapOf("ar" to listOf(saved)), all)
        assertEquals(saved, personal.at(123))
    }

    @Test fun shortcutSpeaksJustTheVisibleWordOnceAndExpiresWithoutChangingTheTurn() {
        val audio = LastLockWord()
        val cycle = LockCycle()
        val first = cycle.locked()
        audio.shown(first)
        cycle.unlocked()
        audio.unlocked(100)
        assertEquals(SpokenWord(first.word, "ar"), audio.take(120))
        assertEquals(null, audio.take(121))
        assertEquals(0L, cycle.turn)
        val japanese = LetterExamples.japanese.first()
        audio.shown(japanese)
        assertEquals(SpokenWord(japanese.reading, "ja"), audio.take(200))
        audio.shown(LetterExamples.chinese.first())
        assertEquals(SpokenWord("火山", "zh"), audio.take(300))
        audio.shown(first)
        audio.unlocked(400)
        audio.unlocked(20_000)
        assertEquals(null, audio.take(20_001))
        audio.shown(first)
        audio.clear()
        assertEquals(null, audio.take(30_000))
    }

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

    @Test fun shuffleCoversAllAccentsAndOnlyAdvancesForNewAlphabetTurns() {
        val palette = Palette.accents.keys
        val decks = LockDecks(mapOf(
            "ar" to LetterExamples.arabic.takeLast(1), "hi" to LetterExamples.hindi.takeLast(1),
            "zh" to LetterExamples.chinese, "ja" to LetterExamples.japanese,
        ))
        val random = Random(38)
        var cycle = LockCycle(random = random)
        val colors = mutableListOf<String>()
        repeat(40 * palette.size) {
            val before = cycle.accents
            val card = cycle.locked(decks)
            val order = cycle.accents
            if (card.lang == "ar" || card.lang == "hi") {
                assertTrue(colors.lastOrNull() != order.first())
                colors.add(order.first())
            } else {
                assertEquals(before, order)
            }
            assertEquals(card, cycle.locked(decks))
            assertEquals(order, cycle.accents)
            cycle = LockCycle(cycle.turn, cycle.ready, order, random)
            assertEquals(card, cycle.locked(decks))
            assertEquals(order, cycle.accents)
            cycle.unlocked()
        }
        val shuffles = colors.chunked(palette.size)
        assertTrue(shuffles.distinct().size > 1)
        for (shuffle in shuffles) assertEquals(palette, shuffle.toSet())
    }

    @Test fun firstDrawAfterAnUpgradeKeepsTheWordAndChoosesAValidColor() {
        val cycle = LockCycle(1, ready = false, accents = listOf("retired"))
        assertEquals(LetterExamples.hindi.first(), cycle.locked())
        assertEquals(Palette.accents.keys, cycle.accents.toSet())
    }

    @Test fun allLearningWordsRotateBeyondTheSampleCountAndRedrawsKeepTheSameWord() {
        val cards = List(90) { LetterExamples.japanese.first().copy(word = "word-$it") }
        val decks = LockDecks(mapOf("ja" to cards, "zh" to LetterExamples.chinese.take(1)))
        assertEquals(cards, cards.indices.map { decks.at(4L * it + 3) })
        val cycle = LockCycle(2)
        assertEquals(cards.first(), cycle.locked(decks))
        val changed = LockDecks(mapOf("ja" to cards.drop(1), "zh" to LetterExamples.chinese.take(1)))
        assertEquals(cards.first(), cycle.locked(changed))
        repeat(4) { cycle.unlocked(); cycle.locked(changed) }
        assertEquals(cards[2], cycle.locked(changed))
        val empty = LockDecks(emptyMap())
        repeat(12) { assertTrue(empty.at(it.toLong()).lang in listOf("ar", "hi")) }
    }

    @Test fun savedWordsShareTurnsWithoutDroppingLettersOrChangingOtherLanguages() {
        val arabic = LetterExamples.arabic
        val hindi = LetterExamples.hindi
        val saved = List(57) { hindi.first().copy(word = "saved-$it") }
        val arabicOnly = LockDecks(mapOf("ar" to arabic.takeLast(1)))
        repeat(100) { round ->
            assertEquals(hindi[round % hindi.size], arabicOnly.at(round * 2L + 1))
            assertEquals(arabic[round % arabic.size], arabicOnly.at(round * 4L))
            assertEquals(arabic.last(), arabicOnly.at(round * 4L + 2))
        }
        val all = LockDecks(mapOf("hi" to saved, "ar" to arabic.take(3),
            "zh" to LetterExamples.chinese, "ja" to LetterExamples.japanese))
        repeat(120) { round ->
            assertEquals(hindi[round % hindi.size], all.at(round * 8L + 1))
            assertEquals(saved[round % saved.size], all.at(round * 8L + 5))
            assertEquals(LetterExamples.at(round * 4L + 2), all.at(round * 4L + 2))
            assertEquals(LetterExamples.at(round * 4L + 3), all.at(round * 4L + 3))
        }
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

    @Test fun everyAlphabetExampleHighlightsTheSoundWhereItAppears() {
        val examples = LetterExamples.arabic + LetterExamples.hindi
        for (e in examples) {
            assertTrue(e.readingHighlight.first in e.reading.indices && e.readingHighlight.last in e.reading.indices)
            assertTrue(!e.readingHighlight.isEmpty() && '[' !in e.reading && ']' !in e.reading)
        }
        for ((word, expected) in listOf("بَاب" to "ā", "شَمْس" to "sha", "गणित" to "ṇi", "भाषा" to "ṣā",
                "सीढ़ी" to "ṛhī", "धूप" to "dhū")) {
            val example = examples.single { it.word == word }
            assertEquals(expected, example.reading.substring(example.readingHighlight))
        }
    }

    @Test fun eachHanziHasItsOwnGlossAndTheColorOfItsWrittenTone() {
        val marks = mapOf(
            '\u0304' to Tone.First, '\u0301' to Tone.Second,
            '\u030c' to Tone.Third, '\u0300' to Tone.Fourth,
        )
        for (example in LetterExamples.chinese) {
            assertEquals(2, example.parts.size)
            assertEquals(example.word, example.parts.joinToString("") { it.glyph })
            assertEquals(example.reading, example.parts.joinToString("") { it.reading })
            for (part in example.parts) {
                assertTrue(part.gloss.isNotBlank() && part.reading.isNotBlank())
                val decomposed = Normalizer.normalize(part.reading, Normalizer.Form.NFD)
                assertEquals(part.reading, (decomposed.firstNotNullOfOrNull { marks[it] } ?: Tone.Neutral).ink, part.ink)
            }
        }
    }

    @Test fun everyJapaneseExampleHasKanaForEachKanji() {
        for (e in LetterExamples.japanese) {
            assertEquals(2, e.parts.size)
            assertEquals(e.word, e.parts.joinToString("") { it.glyph } + e.trailingKana)
            assertEquals(e.reading, e.parts.joinToString("") { it.reading } + e.trailingKana)
            assertTrue(e.parts.all { it.gloss.isNotBlank() && it.reading.isNotBlank() })
            assertEquals(2, e.parts.map { it.ink }.distinct().size)
        }
        val breakWord = LetterExamples.japanese.single { it.word == "夏休み" }
        assertEquals(listOf("なつ", "やす"), breakWord.parts.map { it.reading })
        assertEquals("み", breakWord.trailingKana)
    }
}
