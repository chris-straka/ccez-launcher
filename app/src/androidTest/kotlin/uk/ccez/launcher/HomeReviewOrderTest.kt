package uk.ccez.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.LearningWord

@RunWith(AndroidJUnit4::class)
class HomeReviewOrderTest {
    @Test fun frenchLeadsHomeAndGateBatchesWithoutOverridingLanguageFilters() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "home-order").toFile()
        val engine = Engine(dir.path)
        try {
            assertEquals(SettingDefs.studyLanguages, engine.settingStrings("languages.learning"))
            val data = JSONObject(
                """{"words":{"seq":7,"words":[
                    {"lang":"es","word":"libro","status":"learning","at":123},
                    {"lang":"de","word":"Buch","status":"learning","at":123},
                    {"lang":"fr","word":"livre","status":"learning","at":123},
                    {"lang":"fr","word":"lune","status":"learning","at":123},
                    {"lang":"fr","word":"soleil","status":"learning","at":123},
                    {"lang":"fr","word":"maison","status":"learning","at":123}]},
                    "review":{"cards":{}}}""",
            )
            engine.syncWordsVia("emulator", WordDownload(data))
            engine.setSetting("learning.screen", "1")
            var skip: LearningWord? = null
            val seen = (0..9).map { turn ->
                val pick = checkNotNull(engine.homeReview(turn.toULong(), skip, 0uL))
                skip = LearningWord(pick.lang, pick.word)
                pick.lang to pick.word
            }
            val expected = listOf("fr", "fr", "fr", "fr", "de", "fr", "fr", "fr", "fr", "es")
            assertEquals(expected, seen.map { it.first })
            assertEquals(6, seen.distinct().size)
            // A batch of one is how gates consume the screen list. The gate
            // seed may start anywhere and must not advance the Home turn.
            val gates = List(10) { engine.launcherScreenWords(emptyList()).single().lang }
            assertEquals(8, gates.count { it == "fr" })
            assertEquals(setOf("de", "es"), gates.filter { it != "fr" }.toSet())
            engine.setSetting("learning.screen", "5")
            val batch = engine.launcherScreenWords(emptyList())
            assertEquals(4, batch.count { it.lang == "fr" })
            assertEquals(5, batch.map { it.lang to it.word }.distinct().size)
            engine.setSetting("learning.screen", "1")
            assertTrue(engine.learningWords().all { engine.reviewDue(it.lang, it.word) })
            engine.setSetting("languages.learning", """["ja","es","fr","de"]""")
            assertEquals("fr", engine.homeCard(0uL, null, 0uL)?.face?.lang)
            engine.setSetting("learning.screen_langs", "2")
            assertEquals("es", engine.launcherScreenWords(emptyList()).single().lang)
            assertEquals("es", engine.homeReview(0uL, null, 0uL)?.lang)
            assertTrue(engine.gradeScreenWord("es", "libro", Grade.GOOD))
            assertNull(engine.homeReview(0uL, null, 0uL))
            assertTrue(engine.launcherScreenWords(emptyList()).isEmpty())
            engine.setSetting("learning.screen_langs", "0")
            assertEquals("fr", engine.homeReview(0uL, null, 0uL)?.lang)
            Words.reviewLanguages(engine, emptyList(), 1)
            assertNull(engine.homeCard(0uL, null, 0uL))
            assertTrue(engine.launcherScreenWords(emptyList()).isEmpty())
            Words.reviewLanguages(engine, listOf("fr"), 1)
            repeat(10) {
                assertEquals("fr", engine.homeCard(it.toULong(), null, 0uL)?.face?.lang)
                assertEquals("fr", engine.launcherScreenWords(emptyList()).single().lang)
            }
            Words.reviewLanguages(engine, listOf("de", "es"), 1)
            assertEquals("de", engine.homeCard(1uL, null, 0uL)?.face?.lang)
            assertEquals("de", engine.launcherScreenWords(emptyList()).single().lang)
            assertEquals(SettingDefs.studyLanguages, LangOfDay.studyOrder(engine))
            assertEquals(6, engine.learningWords().size)
            engine.setSetting("learning.screen", "0")
            assertNull(engine.homeReview(0uL, null, 0uL))
            assertTrue(engine.launcherScreenWords(emptyList()).isEmpty())
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }
}
