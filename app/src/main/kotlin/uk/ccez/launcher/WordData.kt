package uk.ccez.launcher

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.KeysException
import uk.ccez.keys.learn.DictionaryPacks

object Dictionaries {
    @Volatile var revision = 0L
        private set

    private val packs by lazy {
        val app = App.instance
        DictionaryPacks(app, app.scope, Words.engine(app), typing = false,
            changed = { revision++; WordSync.vocabularyChanged() },
            failed = { lang, error -> app.launcherLog.log("warn", "dictionary-failed", "lang" to lang, "error" to error.javaClass.simpleName) })
    }

    suspend fun openInstalled(lang: String) = packs.openInstalled(lang)
    suspend fun ensure(lang: String, retry: Boolean = false) = packs.ensure(lang, retry)
}

/** Local daily tally, independent of the shared review schedule. */
object Today {
    val reviewed = kotlinx.coroutines.flow.MutableStateFlow(0)
    private var day = Long.MIN_VALUE

    private fun file(ctx: Context): File = File(ctx.filesDir, "launcher/today.json")

    @Synchronized fun load(ctx: Context) {
        val today = java.time.LocalDate.now().toEpochDay()
        val parsed = runCatching { JSONObject(file(ctx).readText()) }.getOrNull()
        day = today
        reviewed.value = if (parsed != null && parsed.optLong("day") == today) parsed.optInt("reviewed") else 0
    }

    @Synchronized fun bump(ctx: Context) {
        val today = java.time.LocalDate.now().toEpochDay()
        if (today != day) {
            day = today
            reviewed.value = 0
        }
        reviewed.value += 1
        save(ctx)
    }

    private fun save(ctx: Context) {
        runCatching {
            writeSafely(
                file(ctx),
                JSONObject().put("day", day).put("reviewed", reviewed.value).toString(),
            )
        }.onFailure { runCatching { App.instance.launcherLog.log("error", "today-save-failed", "error" to it.javaClass.simpleName) } }
    }
}

/** A change signal may be the only one for that revision. Retry transient
 * failures while home remains visible, without starting a polling loop. */
internal suspend fun syncWhileVisible(
    visible: () -> Boolean,
    pause: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    sync: suspend () -> Boolean,
): Boolean {
    if (sync()) return true
    for (wait in listOf(2_000L, 8_000L)) {
        if (!visible()) break
        pause(wait)
        if (!visible()) break
        if (sync()) return true
    }
    return false
}

/** Word statuses and the review schedule to and from ccez-words (the core syncs both). */
object WordSync {
    // Refresh word annotations without replacing or grading the current review.
    private val vocabularyVersion = MutableStateFlow(0L)
    internal val vocabularyChanges: kotlinx.coroutines.flow.StateFlow<Long> = vocabularyVersion
    internal fun vocabularyChanged() = vocabularyVersion.update { it + 1 }

    private val studyVersion = MutableStateFlow(0L)
    internal val studyChanges: kotlinx.coroutines.flow.StateFlow<Long> = studyVersion
    internal fun studyChanged() = studyVersion.update { it + 1 }
    @Volatile private var last = 0L
    private val rounds = Mutex()
    private var job: kotlinx.coroutines.Job? = null

    private fun from(ctx: Context): String {
        val p = ctx.getSharedPreferences("sync", Context.MODE_PRIVATE)
        val id = p.getString("id", null) ?: UUID.randomUUID().toString().take(8).also {
            p.edit().putString("id", it).apply()
        }
        return "ccez-launcher:$id"
    }

    @Synchronized fun soon(ctx: Context, delayMs: Long = 4_000) {
        val app = App.instance
        job?.cancel()
        job = app.scope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(delayMs)
            val e = runCatching { Words.engine(ctx) }.getOrNull() ?: return@launch
            if (runCatching { e.setting("words.server") }.getOrNull()?.trim('"').isNullOrEmpty()) return@launch
            val synced = syncWhileVisible({ app.homeVisible }) {
                val r = rounds.withLock { runCatching { e.syncWords(from(app)) } }
                r.onSuccess { n ->
                    last = System.currentTimeMillis()
                    app.launcherLog.log("info", "words-sync", "came" to n.toLong())
                }.onFailure { app.launcherLog.log("warn", "words-sync-failed", "error" to it.javaClass.simpleName) }
                r.isSuccess
            }
            if (synced) launch {
                val server = (app.settings.get("words.server") as String).trim().trimEnd('/')
                val tools = ReviewTools(app.filesDir, app.cacheDir, server)
                // A new Learning entry may need a few seconds for verification.
                // Later regular syncs cover offline devices and longer retries.
                for (wait in listOf(0L, 15_000L, 45_000L)) {
                    kotlinx.coroutines.delay(wait)
                    if (!runCatching { tools.syncStudy(e) }.getOrDefault(false)) break
                }
            }
            dictionaries(e)
        }
    }

    private suspend fun dictionaries(e: Engine) {
        vocabularyChanged()
        val active = App.instance.settings.reviewLanguages()
        val learning = runCatching { e.learningWords().map { it.lang }.toSet() }.getOrDefault(emptySet())
        val langs = active.filter { it in learning }
        for (lang in langs) runCatching { Dictionaries.ensure(lang) }
    }

    /** A full pull from the same server via adb when only the Mac can reach it.
     * The core owns the cursor, conflicts and review timestamps. Never acknowledge
     * a local edit here. It still needs the next two-way sync. */
    suspend fun pull(app: App, data: JSONObject) {
        val transport = WordDownload(data)
        val e = Words.engine(app)
        try {
            val result = rounds.withLock { transport.receive(e, from(app)) }
            app.launcherLog.log("info", "pull-words", "result" to result)
        } finally {
            app.scope.launch { dictionaries(e) }
        }
    }

    /** Wait five minutes after a successful sync. */
    @Synchronized fun maybe(ctx: Context) {
        if (job?.isActive != true && System.currentTimeMillis() - last > 5 * 60_000) soon(ctx, 0)
    }
}

/** A snapshot can supply a newer cursor but cannot confirm an upload. */
internal class WordDownload(data: JSONObject) : uk.ccez.keys.core.WordTransport {
    private val words = data.getJSONObject("words")
    private val seq = words.getLong("seq")
    private val reviews = data.getJSONObject("review").toString()
    override fun pullWords(since: Long) = if (seq >= since) words.toString() else null
    override fun pullReview() = reviews
    override fun pushWords(body: String) = false
    override fun pushReview(body: String) = false

    fun receive(engine: Engine, from: String): String = try {
        val result = engine.syncWordsVia(from, this)
        "received ${result.words} words, ${result.cards} reviews"
    } catch (e: KeysException.Bad) {
        // The core reports these only after both downloads have been merged.
        // Keep all other errors (including an old cursor or bad schedule).
        if (e.v1 != "word upload pending" && e.v1 != "review upload pending") throw e
        "received vocabulary and reviews, local changes still pending upload"
    }
}
