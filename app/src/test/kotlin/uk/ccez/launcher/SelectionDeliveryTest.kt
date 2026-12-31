package uk.ccez.launcher

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.WordStatus
import uk.ccez.words.client.OfflineAnswer

class SelectionDeliveryTest {
    private val root = Files.createTempDirectory("selection-delivery").toFile()
    private val tap = SentenceSelection("fr", "porte", "Elle porte un sac.", 5, "")
    private val reading = SentenceReading("porter", "carry", WordStatus.NEW)
    private val requests = mutableListOf<JSONObject>()

    private fun tools(reply: (JSONObject) -> String) = ReviewTools(root, root, "https://words.invalid",
        fetch = { _, body ->
            requests += requireNotNull(body)
            reply(body).toByteArray()
        })

    @After fun clean() { root.deleteRecursively() }

    @Test fun restartReplaysTheOriginalTapAndOnlyItsGuardedMeaning() = runBlocking {
        val offline = tools { throw ReviewHttpError(503) }
        val edit = offline.edits.enqueue(tap, WordStatus.KNOWN, reading, true, 1_900_000_000_001)
        assertTrue(offline.deliver(edit, sync = { null })!!.retryable)
        val online = tools { """{"word":"porter","meaning":"carry","status":"known"}""" }
        val queued = online.edits.list().single()
        val saved = online.deliver(queued, sync = { OfflineAnswer("carry", "porter", "cache") })
        assertEquals(WordStatus.KNOWN, saved?.reading?.status)
        assertEquals(2, requests.size)
        for (body in requests) {
            assertEquals(edit.at, body.getLong("at"))
            assertEquals("porter", body.getString("expectedWord"))
            assertEquals("carry", body.getString("expectedMeaning"))
            assertEquals(tap.start, body.getInt("start"))
        }
        assertTrue(online.edits.list().isEmpty())
    }

    @Test fun changedDirectResultNeverSendsAnEdit() = runBlocking {
        val client = tools { """{"word":"porter","meaning":"wear","status":"new"}""" }
        val edit = client.edits.enqueue(tap, WordStatus.KNOWN, reading, true)
        var invalidated = false
        val result = client.deliver(edit, sync = { OfflineAnswer("wear", "porter", "cache") },
            invalidate = { _, expected -> invalidated = expected.meaning == "carry" })
        assertTrue(result!!.changed)
        assertEquals("wear", result.reading?.meaning)
        assertFalse(requests.single().has("status"))
        assertTrue(invalidated)
        assertTrue(client.edits.list().isEmpty())
    }

    @Test fun conflictRefreshesOnceAndNeverRetriesAsAnUnguardedSave() = runBlocking {
        val client = tools {
            if (it.has("status")) throw ReviewHttpError(409)
            """{"word":"porter","meaning":"wear","status":"new"}"""
        }
        val edit = client.edits.enqueue(tap, WordStatus.KNOWN, reading, false)
        var invalidations = 0
        assertTrue(client.deliver(edit, invalidate = { _, _ -> invalidations++ })!!.changed)
        assertNull(client.deliver(edit))
        assertEquals(1, invalidations)
        assertEquals(listOf("known", ""), requests.map { it.optString("status") })
    }

    @Test fun denialOrInvalidReplyEndsOnlyThatEdit() = runBlocking {
        for (code in listOf(401, 403, 422, 200)) {
            val client = tools { if (code == 200) "{}" else throw ReviewHttpError(code) }
            val edit = client.edits.enqueue(tap, WordStatus.KNOWN, reading, false)
            val outcome = requireNotNull(client.deliver(edit))
            assertFalse(outcome.retryable)
            assertNull(outcome.reading)
            assertTrue(client.edits.list().isEmpty())
        }
        assertEquals(4, requests.size)
    }

    @Test fun localAndDictionaryHintsCannotSupplyAReading() {
        for (source in listOf("dictionary", "local", "unknown")) {
            assertNull(OfflineAnswer("door", "porte", source).asReading(WordStatus.NEW))
        }
        for (source in listOf("cache", "direct")) {
            assertEquals(reading, OfflineAnswer("carry", "porter", source).asReading(WordStatus.NEW))
        }
    }
}
