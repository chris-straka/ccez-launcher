package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.graphics.toArgb
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.WordStatus

class LockVocabularyTest {
    private fun Engine.install(lang: String, text: String) {
        val file = java.io.File.createTempFile("lock-dict", ".gz", App.instance.cacheDir)
        try {
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(text.trimIndent() + "\n") }
            installDictionary(lang, file.path)
        } finally {
            file.delete()
        }
    }

    @Test fun addingAndRemovingLearningWordsKeepsBothAlphabetsAndSavedVowels() {
        val app = App.instance
        val dir = Files.createTempDirectory(app.cacheDir.toPath(), "alphabet").toFile()
        val engine = Engine(dir.path)
        try {
            engine.install("ar", """مدرسة	["", [["noun","",["school"]]], []]""")
            engine.install("hi", """फूल	["", [["noun","",["flower"]]], []]""")
            val before = LockVocabulary.prepare(engine)
            assertEquals(LetterExamples.arabic[1], before.at(2))
            assertEquals(LetterExamples.hindi[1], before.at(3))
            WordDownload(JSONObject("""{"words":{"seq":1,"words":[
                {"lang":"ar","word":"مدرسة","status":"learning","at":100},
                {"lang":"hi","word":"फूल","status":"learning","at":100}]},"review":{"cards":{}}}"""))
                .receive(engine, "emulator")
            val updated = LockVocabulary.prepare(engine)
            val school = updated.at(2)
            val flower = updated.at(3)
            assertEquals("مَدْرَسَة", school.word)
            assertEquals("م", school.letter)
            assertEquals("مَ", school.highlight)
            assertEquals("madrasa", school.reading)
            assertEquals("ma", school.reading.substring(school.readingHighlight))
            assertEquals("school", school.meaning)
            assertEquals("फ", flower.letter)
            assertEquals("फू", flower.highlight)
            assertEquals("phūl", flower.reading)
            assertEquals("phū", flower.reading.substring(flower.readingHighlight))
            assertEquals("flower", flower.meaning)
            assertEquals(LetterExamples.arabic[1], updated.at(4))
            assertEquals(LetterExamples.hindi[1], updated.at(5))
            assertEquals(WordStatus.LEARNING, engine.wordStatus("ar", "مدرسة"))
            assertEquals(WordStatus.LEARNING, engine.wordStatus("hi", "फूल"))
            for (card in listOf(school, flower)) {
                val image = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
                image.eraseColor(Color.BLACK)
                LetterArt.draw(Canvas(image), card)
                // Bright strands in both inks distinguish the painted word from
                // flat text with antialiased edges against black.
                val word = IntArray(720 * 140)
                image.getPixels(word, 0, 720, 0, 800, 720, 140)
                val accent = Palette.accent.toArgb()
                assertTrue(card.word, word.any { Color.red(it) > 244 && Color.blue(it) > 245 })
                assertTrue(card.highlight, word.any {
                    Color.green(it) > Color.green(accent) && abs(Color.red(it) - Color.blue(it)) > 35
                })
                // Only the pronunciation prefix has the same ink as the letter.
                val caption = IntArray(720 * 80)
                image.getPixels(caption, 0, 720, 0, 950, 720, 80)
                val colored = caption.indices.filter { caption[it] == accent }
                assertTrue(colored.isNotEmpty() && colored.all { it % 720 < 360 })
                assertTrue(0xffccccd1.toInt() in caption)
                app.filesDir.resolve("learning-${card.lang}.png").outputStream().use {
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            WordDownload(JSONObject("""{"words":{"seq":2,"words":[
                {"lang":"ar","word":"مدرسة","status":"known","at":200}]},"review":{"cards":{}}}"""))
                .receive(engine, "emulator")
            val removed = LockVocabulary.prepare(engine)
            assertEquals(LetterExamples.arabic[1], removed.at(2))
            assertEquals(flower, removed.at(3))
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }

    @Test fun markKnownAndUndoUseTheSavedSpellingAndLeaveOtherWordsAlone() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "lock-status").toFile()
        val engine = Engine(dir.path)
        try {
            engine.install("ar", """مدرسة	["", [["noun","",["school"]]], []]""")
            engine.setWordStatus("ar", "مدرسة", WordStatus.LEARNING)
            val school = LockVocabulary.prepare(engine).at(2)
            assertEquals("مَدْرَسَة", school.word)
            assertEquals("مدرسة", school.savedWord)
            assertTrue(Words.changeLockStatus(engine, school, WordStatus.LEARNING, WordStatus.KNOWN))
            assertEquals(WordStatus.KNOWN, engine.wordStatus("ar", "مدرسة"))
            assertTrue(engine.learningWords().isEmpty())
            assertFalse(Words.changeLockStatus(engine, school, WordStatus.LEARNING, WordStatus.KNOWN))
            assertTrue(Words.changeLockStatus(engine, school, WordStatus.KNOWN, WordStatus.LEARNING))
            assertEquals("مدرسة", engine.learningWords().single().word)
            engine.setWordStatus("ar", "مدرسة", WordStatus.NEW)
            assertFalse(Words.changeLockStatus(engine, school, WordStatus.LEARNING, WordStatus.KNOWN))
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }

    @Test fun newExamplesCanGoStraightToKnownAndSyncedChangesRemoveTheCurrentWord() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "known-examples").toFile()
        val engine = Engine(dir.path)
        try {
            val cycle = LockCycle()
            val planet = cycle.locked(LockVocabulary.prepare(engine))
            assertEquals("كوكب", planet.vocabularyWord)
            assertTrue(Words.changeLockStatus(engine, planet, WordStatus.NEW, WordStatus.KNOWN))
            assertEquals(WordStatus.KNOWN, engine.wordStatus("ar", "كوكب"))
            val lake = LetterExamples.hindi.single { it.word == "झील" }
            val offline = LetterExamples.decks.map { it.first() }
            for (card in offline.drop(1) + lake) engine.setWordStatus(card.lang, card.word, WordStatus.KNOWN)
            val filtered = LockVocabulary.prepare(engine, offlineExamples = true)
            assertTrue(cycle.retiredBy(filtered))
            assertEquals(LetterExamples.arabic[1], cycle.locked(filtered))
            assertEquals(0L, cycle.turn)
            for (card in offline + lake) assertFalse(filtered.contains(card))
            assertTrue(Words.changeLockStatus(engine, planet, WordStatus.KNOWN, WordStatus.LEARNING))
            val learned = LockVocabulary.prepare(engine)
            assertTrue(learned.contains(planet))
            assertEquals("كوكب", learned.at(2).savedWord)
            assertTrue((0L..120L).map(learned::at).none { it.savedWord == null && it.word == planet.word })
            engine.setWordStatus("ar", "كوكب", WordStatus.KNOWN)
            assertFalse(LockVocabulary.prepare(engine).contains(planet))
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }

    @Test fun missingPronunciationPreservesTheSpellingAndCanStillBeDrawn() {
        val readings = AlphabetReadings(emptyList())
        for ((lang, word) in listOf("ar" to "شَمْس", "hi" to "स्कूल", "hi" to "ज़मीन")) {
            val card = readings.example(lang, word, "")
            assertEquals(word, card.word)
            assertTrue(card.reading.isEmpty() && card.readingHighlight.isEmpty() && word.startsWith(card.highlight))
            assertTrue(card.highlight.length > 1)
            LetterArt.draw(Canvas(Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888)), card)
        }
    }

    @Test fun syncedWordsUseTheActualReadingAndIgnoreHomeFiltersAndDueDates() {
        val app = App.instance
        val dir = Files.createTempDirectory(app.cacheDir.toPath(), "letters").toFile()
        val engine = Engine(dir.path)
        try {
            engine.install("ja", """
                #1	[["花火"],["はなび"],1,[[["noun"],["fireworks"]]]]
                花火	[1]
                #2	[["図書館"],["としょかん"],1,[[["noun"],["library"]]]]
                図書館	[2]
                #3	[["食べ物"],["たべもの"],1,[[["noun"],["food"]]]]
                食べ物	[3]
            """)
            engine.install("zh", """
                花園 花园 [hua1 yuan2] /garden/
                花 花 [hua1] /flower/
                園 园 [yuan2] /garden/
            """)
            engine.setSetting("learning.screen_langs", "1")
            val data = JSONObject(
                """{"words":{"seq":7,"words":[
                    {"lang":"ja","word":"花火","status":"learning","at":123},
                    {"lang":"ja","word":"図書館","status":"known","at":123},
                    {"lang":"zh","word":"花园","status":"learning","at":123},
                    {"lang":"fr","word":"maison","status":"learning","at":123}]},
                    "review":{"cards":{"ja\t花火":{"at":123,"due":4102444800,"step":2}}}}""",
            )
            WordDownload(data).receive(engine, "emulator")
            val initial = LockVocabulary.prepare(engine)
            val garden = initial.at(2)
            assertEquals("花园", garden.word)
            assertEquals(listOf("huā", "yuán"), garden.parts.map { it.reading })
            assertEquals(listOf(Tone.First.ink, Tone.Second.ink), garden.parts.map { it.ink })
            val fireworks = initial.at(3)
            assertEquals("花火", fireworks.word)
            assertEquals(fireworks, initial.at(7))
            assertEquals("fireworks", fireworks.meaning)
            assertEquals(listOf("はな", "び"), fireworks.parts.map { it.reading })
            assertTrue(fireworks.parts.all { it.gloss.isNotBlank() })
            assertFalse(engine.reviewDue("ja", "花火"))
            assertEquals(WordStatus.LEARNING, engine.wordStatus("ja", "花火"))
            assertEquals(WordStatus.KNOWN, engine.wordStatus("ja", "図書館"))
            WordDownload(JSONObject("""{"words":{"seq":9,"words":[
                {"lang":"ja","word":"花火","status":"known","at":456},
                {"lang":"ja","word":"図書館","status":"learning","at":456},
                {"lang":"ja","word":"食べ物","status":"learning","at":456}]},"review":{"cards":{}}}"""))
                .receive(engine, "emulator")
            val updated = LockVocabulary.prepare(engine)
            val cards = listOf(updated.at(3), updated.at(7)).associateBy { it.word }
            assertEquals(setOf("図書館", "食べ物"), cards.keys)
            val library = cards.getValue("図書館")
            assertEquals(listOf("と", "しょ", "かん"), library.parts.map { it.reading })
            assertEquals(listOf("た", "", "もの"), cards.getValue("食べ物").parts.map { it.reading })
            val bitmap = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(bitmap), library)
            app.filesDir.resolve("learning-kanji.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }

    @Test fun kanaAndLongReadingsStayInsideTheArtwork() {
        val examples = listOf(
            listOf(Ruby("ありがとう", "")),
            listOf(Ruby("お", ""), Ruby("茶", "ちゃ")),
            listOf(Ruby("今日", "きょう")),
            listOf(Ruby("新", "しん"), Ruby("幹", "かん"), Ruby("線", "せん"), Ruby("乗", "の"), Ruby("り", ""), Ruby("場", "ば")),
        )
        val image = Bitmap.createBitmap(360, 780, Bitmap.Config.ARGB_8888)
        for (runs in examples) {
            val card = compoundLetter("ja", runs, "", "A very long dictionary entry that cannot fit on a single line") { "" }
            image.eraseColor(Color.BLACK)
            LetterArt.draw(Canvas(image), card)
            val pixels = IntArray(360 * 780)
            image.getPixels(pixels, 0, 360, 0, 0, 360, 780)
            val ink = pixels.indices.filter { pixels[it] != Color.BLACK }
            assertTrue(ink.isNotEmpty())
            assertTrue(ink.all { it % 360 in 15..344 && it / 360 in 217..514 })
        }
    }
}
