package uk.ccez.launcher

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.KeysException
import uk.ccez.keys.core.WordStatus

@RunWith(AndroidJUnit4::class)
class WordDownloadTest {
    @Test fun downloadBringsWordsAndScheduleWithoutAcknowledgingLocalEdits() {
        val data = JSONObject(
            """{"words":{"seq":7,"words":[{"lang":"fr","word":"maison","status":"learning","at":123}]},
                "review":{"cards":{"fr\tmaison":{"at":123,"due":4102444800,"step":2}}}}""",
        )
        val transport = WordDownload(data)
        assertNull(transport.pullWords(8))
        assertFalse(transport.pushWords("[]"))
        assertFalse(transport.pushReview("{}"))
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "review").toFile()
        val engine = Engine(dir.path)
        try {
            val got = engine.syncWordsVia("emulator", transport)
            assertEquals(1L, got.words.toLong())
            assertEquals(1L, got.cards.toLong())
            assertEquals("maison", engine.learningWords().single().word)
            assertFalse(engine.reviewDue("fr", "maison"))
            engine.setWordStatus("fr", "libre", WordStatus.LEARNING)
            assertTrue(transport.receive(engine, "emulator").contains("pending upload"))
            assertTrue(engine.gradeScreenWord("fr", "maison", Grade.GOOD))
            repeat(2) {
                assertTrue(transport.receive(engine, "emulator").contains("pending upload"))
            }
            val invalid = WordDownload(data.put("review", JSONObject()))
            assertTrue(runCatching { invalid.receive(engine, "emulator") }.exceptionOrNull() is KeysException.Bad)
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }
}
