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
    @Test fun homeUsesTheLearningOrderEvenWithOneCardPerBatch() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "home-order").toFile()
        val engine = Engine(dir.path)
        try {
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
            val seen = (0..5).map { turn ->
                val pick = checkNotNull(engine.homeReview(turn.toULong(), skip, 0uL))
                skip = LearningWord(pick.lang, pick.word)
                pick.lang to pick.word
            }
            assertEquals(listOf("fr", "fr", "de", "fr", "fr", "es"), seen.map { it.first })
            assertEquals(6, seen.distinct().size)
            assertTrue(engine.learningWords().all { engine.reviewDue(it.lang, it.word) })
            engine.setSetting("languages.learning", """["ja","es","fr","de"]""")
            engine.setSetting("learning.screen_langs", "2")
            assertEquals("es", engine.homeReview(0uL, null, 0uL)?.lang)
            assertTrue(engine.gradeScreenWord("es", "libro", Grade.GOOD))
            assertNull(engine.homeReview(0uL, null, 0uL))
            engine.setSetting("learning.screen_langs", "0")
            assertEquals("fr", engine.homeReview(0uL, null, 0uL)?.lang)
            engine.setSetting("learning.screen", "0")
            assertNull(engine.homeReview(0uL, null, 0uL))
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }
}
