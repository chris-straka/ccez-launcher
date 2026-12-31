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
    @Test fun rejectedManualStatusCannotConfirmAReview() = kotlinx.coroutines.runBlocking {
        val app = App.instance
        val saved = Words.setStatus(app, "fr", "2024", WordStatus.KNOWN, this).await()
        assertFalse(saved)
        assertEquals(WordStatus.NEW, Words.engine(app).wordStatus("fr", "2024"))
    }

    @Test fun pollsNeverContainCardsAndOnlyAnExplicitSaveRetriesAsAnEdit() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "edit").toFile()
        val tools = ReviewTools(dir, dir, "https://words.invalid")
        val group = JSONObject("""{"lang":"fr","word":"voler","status":"learning","rev":4,"token":"v4","cards":[
            {"id":0,"sid":12,"primary":true,"meaning":"to fly","examples":[
            {"line":"Il vole.","translation":"He flies.","form":"vole","focus":"to fly"}]},
            {"id":0,"sid":13,"meaning":"to steal","examples":[
            {"line":"Il vole un sac.","translation":"He steals a bag.","form":"vole","focus":"to steal"}]}]}""")
        val calls = mutableListOf<String>()
        fun round(engine: Engine, offline: Boolean = false) {
            tools.syncStudy(engine) { url, body ->
                val path = url.substringAfter("/deck/")
                calls.add(path)
                when (path) {
                    "study" -> {
                        val row = body.getJSONArray("words").getJSONObject(0)
                        assertFalse(row.has("cards") || row.has("remove"))
                        (if (row.has("token")) "[]" else "[$group]").toByteArray()
                    }
                    "edit" -> {
                        assertEquals("launcher", body.getString("source"))
                        assertEquals(4, body.getInt("rev"))
                        assertEquals(12, body.getJSONArray("cards").getJSONObject(0).getInt("sid"))
                        assertEquals(13, body.getJSONArray("remove").getInt(0))
                        assertFalse(body.has("reviews") || body.has("words"))
                        if (offline) throw ReviewHttpError(404)
                        group.getJSONArray("cards").remove(1)
                        group.put("rev", 5).put("token", "v5").toString().toByteArray()
                    }
                    else -> error("Unexpected request")
                }
            }
        }
        try {
            Engine(dir.path).use { engine ->
                engine.setWordStatus("fr", "voler", WordStatus.LEARNING)
                round(engine)
                val rows = engine.homeSenses("fr", "voler")
                assertTrue(engine.replaceHomeSenses("fr", "voler", rows, rows.take(1)))
                round(engine, offline = true)
            }
            Engine(dir.path).use { engine ->
                round(engine)
                round(engine)
                assertEquals(1, engine.homeSenses("fr", "voler").size)
                assertEquals("[]", engine.homeStudyEdits())
                assertEquals(listOf("study", "study", "edit", "study", "edit", "study"), calls)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun firstLinkAndStaleOverviewNeverRepublishLocalCards() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "link").toFile()
        val tools = ReviewTools(dir, dir, "https://words.invalid")
        try {
            Engine(dir.path).use { engine ->
                engine.setWordStatus("fr", "voler", WordStatus.LEARNING)
                val local = uk.ccez.keys.core.HomeSense(0uL, "to take", listOf(
                    uk.ccez.keys.core.HomeExample("Il vole mon sac.", "He takes my bag.", "vole", "to take")
                ))
                assertTrue(engine.saveHomeSenses("fr", "voler", listOf(local)))
                val opened = engine.homeSenses("fr", "voler")
                assertTrue(tools.syncStudy(engine) { _, body ->
                    assertFalse(body.getJSONArray("words").getJSONObject(0).has("cards"))
                    """[{"lang":"fr","word":"voler","status":"learning","rev":4,"token":"v4","cards":[
                        {"id":0,"sid":12,"primary":true,"meaning":"to fly","examples":[
                        {"line":"Il vole.","translation":"He flies.","form":"vole","focus":"to fly"}]},
                        {"id":0,"sid":13,"meaning":"to steal","examples":[
                        {"line":"Il vole un sac.","translation":"He steals a bag.","form":"vole","focus":"to steal"}]}]}]""".toByteArray()
                })
                assertFalse(engine.replaceHomeSenses("fr", "voler", opened, listOf(local)))
            }
            Engine(dir.path).use { engine ->
                assertEquals(listOf("to fly", "to steal"), engine.homeSenses("fr", "voler").map { it.meaning })
                assertFalse(tools.syncStudy(engine) { _, body ->
                    val row = body.getJSONArray("words").getJSONObject(0)
                    assertEquals("v4", row.getString("token"))
                    assertFalse(row.has("cards"))
                    "[]".toByteArray()
                })
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun firstStudyDownloadCanAlreadyHaveAReviewOnTheSecondMeaning() {
        val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "study").toFile()
        val tools = ReviewTools(dir, dir, "https://words.invalid")
        try {
            Engine(dir.path).use { engine ->
                engine.setWordStatus("fr", "voler", WordStatus.LEARNING)
                val json = """[{"lang":"fr","word":"voler","status":"learning","rev":1,"token":"a","cards":[
                    {"id":0,"sid":5,"primary":true,"meaning":"to fly","examples":[
                    {"line":"Il vole.","translation":"He flies.","form":"vole","focus":"to fly"}]},
                    {"id":0,"sid":9,"primary":false,"meaning":"to steal","schedule":{"at":10,"due":120,"step":1},
                    "examples":[{"line":"Il vole un sac.","translation":"He steals a bag.","form":"vole","focus":"to steal"}]}]}]"""
                assertTrue(tools.syncStudy(engine) { _, _ -> json.toByteArray() })
            }
            Engine(dir.path).use { engine ->
                assertEquals(2, engine.homeSenses("fr", "voler").size)
                assertFalse(tools.syncStudy(engine) { _, body ->
                    val row = body.getJSONArray("words").getJSONObject(0)
                    assertEquals("a", row.getString("token"))
                    assertFalse(row.has("reviews"))
                    "[]".toByteArray()
                })
            }
        } finally {
            dir.deleteRecursively()
        }
    }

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
