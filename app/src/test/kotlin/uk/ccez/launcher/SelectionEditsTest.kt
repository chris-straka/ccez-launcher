package uk.ccez.launcher

import java.io.IOException
import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.WordStatus

class SelectionEditsTest {
    private val root = Files.createTempDirectory("selection-edits").toFile()
    private val server = "https://words.invalid"
    private fun queue() = SelectionEdits(root, server)
    private val line = "🌱 Je me sens perdu sans le sens de ce mot."
    private val verb = SentenceSelection("fr", "sens", line, line.indexOf("sens"), "I feel lost without the meaning of this word.")
    private val noun = verb.copy(start = line.lastIndexOf("sens"))
    private val reading = SentenceReading("se sentir", "feel", WordStatus.NEW)

    @After fun clean() { root.deleteRecursively() }

    @Test fun restoresExactOccurrencesAndExpectedPairInTimeOrderForOnlyTheSameServer() {
        val later = queue().enqueue(noun, WordStatus.KNOWN, null, false, 1_900_000_000_002)
        val first = queue().enqueue(verb, WordStatus.LEARNING, reading, true, 1_900_000_000_001)
        val again = SelectionEdits(root, "$server/")
        assertEquals(listOf(first, later), again.list())
        assertEquals(first, again.pending(verb))
        assertEquals(later, again.pending(noun))
        assertNull(again.pending(verb.copy(translation = "")))
        assertTrue(SelectionEdits(root, "https://other.invalid").list().isEmpty())
        assertTrue(again.complete(first))
        assertFalse(queue().complete(first))
        assertEquals(listOf(later), queue().list())
    }

    @Test fun staleCompletionOrOutOfOrderDeliveryCannotReplaceANewerChoice() {
        val ui = queue()
        val sync = queue()
        val tap = verb.copy(translation = "")
        val first = ui.enqueue(tap, WordStatus.LEARNING, null, false, 10)
        val newer = sync.enqueue(tap, WordStatus.KNOWN, reading.copy(status = WordStatus.LEARNING), true, 12)
        assertEquals(newer, ui.enqueue(tap, WordStatus.LEARNING, null, false, 11))
        assertFalse(sync.complete(first))
        assertEquals(newer, ui.pending(tap))
        assertFalse(ui.complete(newer.copy(direct = false)))
        assertTrue(queue().complete(newer))
        assertTrue(sync.list().isEmpty())
    }

    @Test fun badInputCannotOverwriteAnExistingEdit() {
        val saved = queue().enqueue(verb, WordStatus.LEARNING, reading, true, 10)
        assertThrows(IllegalArgumentException::class.java) {
            queue().enqueue(verb, WordStatus.KNOWN, null, true, 12)
        }
        assertThrows(IllegalArgumentException::class.java) {
            queue().enqueue(verb.copy(start = 1), WordStatus.KNOWN, null, false, 13)
        }
        assertThrows(IllegalArgumentException::class.java) {
            queue().enqueue(verb, WordStatus.KNOWN, reading.copy(meaning = ""), false, 14)
        }
        assertEquals(listOf(saved), queue().list())
    }

    @Test fun missingExpectedPairDoesNotBecomeAnUnguardedSaveOrDamageOtherEdits() {
        val saved = queue().enqueue(verb, WordStatus.LEARNING, reading, false, 4)
        val file = root.walk().single { it.extension == "json" }
        val original = file.readText()
        val damaged = JSONObject(original).apply { remove("shown") }.toString()
        file.writeText(damaged)
        val other = queue().enqueue(noun, WordStatus.KNOWN, null, false, 5)
        assertEquals(listOf(other), queue().list())
        assertNull(queue().pending(verb))
        assertFalse(queue().complete(saved))
        assertThrows(IOException::class.java) {
            queue().enqueue(verb, WordStatus.KNOWN, reading, true, 6)
        }
        assertTrue(queue().complete(other))
        assertEquals(damaged, file.readText())
        file.writeText(original)
        assertEquals(listOf(saved), queue().list())
    }
}
