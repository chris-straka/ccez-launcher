package uk.ccez.launcher

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import uk.ccez.keys.core.WordStatus
import uk.ccez.words.client.Reading
import uk.ccez.words.client.Selection

internal data class PendingSelection(
    val tap: SentenceSelection,
    val target: WordStatus,
    val shown: SentenceReading?,
    val direct: Boolean,
    val at: Long,
) {
    init {
        require(at > 0 && target != WordStatus.NEW)
        require(!direct || shown != null)
    }
}

// Home and sync use different ReviewTools instances. Only local file operations
// share this lock. A request can take as long as it needs outside the lock.
private val selectionFiles = Any()

private fun selectionId(value: String) = Base64.getUrlEncoder().withoutPadding()
    .encodeToString(MessageDigest.getInstance("SHA-256").digest(value.toByteArray()))

/** One atomic file per occurrence. A broken entry must never erase other edits
 * or turn a guarded retry into an unconditional save. */
internal class SelectionEdits(files: File, server: String) {
    private val folder = files.resolve("selection-edits/" + selectionId(server.trim().trimEnd('/')))

    private fun file(tap: SentenceSelection): File {
        val key = JSONArray().put(tap.lang).put(tap.term).put(tap.sentence).put(tap.start).put(tap.translation)
        return folder.resolve(selectionId(key.toString()) + ".json")
    }

    fun enqueue(
        tap: SentenceSelection,
        target: WordStatus,
        shown: SentenceReading?,
        direct: Boolean,
        at: Long = System.currentTimeMillis(),
    ): PendingSelection {
        val edit = PendingSelection(tap, target, shown, direct, at)
        val selection = Selection(tap.lang, tap.term, tap.sentence, tap.start, tap.translation)
        val expected = shown?.let { Reading(it.word, it.meaning, it.status.name.lowercase()).json() }
        val text = selection.request().put("translation", tap.translation).put("target", target.name)
            .put("shown", expected ?: JSONObject.NULL).put("direct", direct).put("at", at).toString()
        val dest = file(tap)
        return synchronized(selectionFiles) {
            if (dest.exists()) {
                val current = read(dest) ?: throw IOException("Unreadable pending selection")
                if (current.at >= at) return@synchronized current
            }
            writeSafely(dest, text)
            edit
        }
    }

    fun pending(tap: SentenceSelection): PendingSelection? = synchronized(selectionFiles) { read(file(tap)) }

    fun list(): List<PendingSelection> = synchronized(selectionFiles) {
        folder.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull(::read)
    }.sortedBy { it.at }

    fun complete(edit: PendingSelection): Boolean = synchronized(selectionFiles) {
        val dest = file(edit.tap)
        read(dest) == edit && dest.delete()
    }

    private fun read(src: File): PendingSelection? {
        if (!src.isFile) return null
        return try {
            val json = JSONObject(src.readText())
            val s = Selection.parse(json)
            val tap = SentenceSelection(s.lang, s.term, s.sentence, s.start, requireNotNull(s.translation))
            if (file(tap) != src) return null
            val shown = if (json.get("shown") === JSONObject.NULL) null else {
                val r = Reading.parse(json.getJSONObject("shown"))
                SentenceReading(r.word, r.meaning, WordStatus.valueOf(r.status.uppercase()))
            }
            val at = json.get("at")
            require(at is Int || at is Long)
            PendingSelection(tap, WordStatus.valueOf(json.get("target") as String), shown,
                json.get("direct") as Boolean, (at as Number).toLong())
        } catch (_: Exception) {
            // Keep unreadable files intact. Parse errors can contain private text.
            null
        }
    }
}
