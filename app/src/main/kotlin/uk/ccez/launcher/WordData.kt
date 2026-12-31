package uk.ccez.launcher

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.KeysException
import uk.ccez.words.client.OfflineWords

/** Borrow read-only packs from Words. Keep standalone installs and the
 * Japanese analyser available without duplicating the primary pack. */
object Dictionaries {
    private const val BASE = "https://github.com/chris-straka/ccez-lang-core/releases/download/dictionaries/"
    private val ONE = Mutex()
    private var sums: Map<String, String>? = null
    private val failed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private const val RETRY_MS = 15 * 60 * 1000L

    private fun gaveUp(lang: String) = failed[lang]?.let { System.currentTimeMillis() - it < RETRY_MS } == true

    private fun files(lang: String): List<String> = when (lang) {
        "zh" -> listOf("cedict.txt.gz")
        "ja" -> listOf("ja.tsv.gz", "ja-pitch.tsv.gz", "ipadic.zip")
        else -> listOf("$lang.tsv.gz")
    }

    fun ready(ctx: Context, lang: String): Boolean =
        runCatching { Words.engine(ctx).dictionaryReady(lang) }.getOrDefault(false)

    private const val AUTHORITY = "content://uk.ccez.words.lookup"
    private val requested = mutableSetOf<String>()
    private val attached = mutableSetOf<String>()
    private var observing = false

    // All handle changes and pack installs are serialized by ONE. A notification
    // can arrive between prepare and open. It never starts another download.
    private fun observe(app: App) {
        if (observing) return
        app.contentResolver.registerContentObserver(Uri.parse("$AUTHORITY/pack"), true,
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    val lang = uri?.lastPathSegment ?: return
                    app.scope.launch {
                        ONE.withLock {
                            if (lang !in requested) return@withLock
                            val engine = Words.engine(app)
                            if (attach(app, engine, lang)) {
                                WordSync.vocabularyChanged()
                            } else if (attached.remove(lang)) {
                                engine.detachDictionary(lang)
                                WordSync.vocabularyChanged()
                            }
                        }
                    }
                }
            })
        observing = true
    }

    private suspend fun attach(app: App, engine: Engine, lang: String): Boolean {
        val handle = OfflineWords.pack(app, lang) ?: return false
        val ok = handle.use { engine.attachDictionary(lang, it.fd) }
        if (ok) attached.add(lang)
        return ok
    }

    suspend fun ensure(ctx: Context, lang: String, retry: Boolean = false): Boolean {
        val app = App.instance
        val engine = Words.engine(ctx)
        if (retry) failed.remove(lang)
        ONE.withLock {
            if (lang in attached && engine.dictionaryReady(lang)) return false
            val started = System.nanoTime()
            try {
                val shared = OfflineWords.available(app)
                var changed = false
                if (shared && lang !in attached) {
                    observe(app)
                    requested.add(lang)
                    if ((app.settings.get("words.server") as? String).isNullOrBlank()) {
                        changed = attach(app, engine, lang)
                    } else {
                        val prepared = app.contentResolver.call(Uri.parse(AUTHORITY), "v1.prepare", lang, Bundle.EMPTY)
                        // Older Words versions can serve hints, but cannot lend packs yet.
                        if (prepared?.getBoolean("sharedPack") == true) changed = attach(app, engine, lang)
                    }
                    if (changed) WordSync.vocabularyChanged()
                }
                if (engine.dictionaryReady(lang) || gaveUp(lang)) return changed
                // Words owns preparation and retries. Only the tokenizer and pitch
                // accents for Japanese live separately from its dictionary.
                if (shared && lang != "ja") return changed
                val sums = sums ?: fetchSums().also { sums = it }
                val wanted = files(lang).filter { it in sums && (!shared || it != "ja.tsv.gz") }
                if (wanted.isEmpty()) {
                    failed[lang] = Long.MAX_VALUE / 2
                    return false
                }
                val dir = File(app.cacheDir, "dict").apply { mkdirs() }
                for (name in wanted) {
                    val file = File(dir, name)
                    download(BASE + name, file)
                    if (sha256(file) != sums[name]) {
                        file.delete()
                        this.sums = null
                        error("checksum of $name")
                    }
                    when (name) {
                        "ipadic.zip" -> unzip(file, File(engine.dictionaryDir(), "ipadic"))
                        "ja-pitch.tsv.gz" -> engine.installPitch(file.path)
                        else -> if (!engine.dictionaryReady(lang)) engine.installDictionary(lang, file.path)
                    }
                    file.delete()
                }
                WordSync.vocabularyChanged()
                app.launcherLog.log("info", "dictionary", "lang" to lang, "ms" to (System.nanoTime() - started) / 1_000_000)
                return true
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed[lang] = System.currentTimeMillis()
                app.launcherLog.log("warn", "dictionary-failed", "lang" to lang, "error" to e.toString())
                return false
            }
        }
    }

    private fun fetchSums(): Map<String, String> {
        val text = (URL(BASE + "SHA256SUMS").openConnection() as HttpURLConnection).run {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            inputStream.bufferedReader().readText()
        }
        return text.lines().mapNotNull { l ->
            l.trim().split(Regex("\\s+"), 2).takeIf { it.size == 2 }?.let { it[1].trimStart('*') to it[0] }
        }.toMap()
    }

    private fun download(url: String, to: File) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        c.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val b = ByteArray(1 shl 16)
            while (true) {
                val n = s.read(b)
                if (n < 0) break
                md.update(b, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun unzip(zip: File, into: File) {
        into.mkdirs()
        ZipInputStream(zip.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val out = File(into, e.name.substringAfterLast('/'))
                if (!e.isDirectory && out.canonicalPath.startsWith(into.canonicalPath)) {
                    out.outputStream().use { z.copyTo(it) }
                }
            }
        }
    }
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
            val r = rounds.withLock { runCatching { e.syncWords(from(ctx)) } }
            last = System.currentTimeMillis()
            r.onSuccess { n -> app.launcherLog.log("info", "words-sync", "came" to n.toLong()) }
                .onFailure { app.launcherLog.log("warn", "words-sync-failed", "error" to it.message) }
            if (r.isSuccess) launch {
                val server = (app.settings.get("words.server") as String).trim().trimEnd('/')
                val tools = ReviewTools(app.filesDir, app.cacheDir, server)
                // A new Learning entry may need a few seconds for verification.
                // Later regular syncs cover offline devices and longer retries.
                for (wait in listOf(0L, 15_000L, 45_000L)) {
                    kotlinx.coroutines.delay(wait)
                    if (!runCatching { tools.syncStudy(e) }.getOrDefault(false)) break
                }
            }
            dictionaries(ctx, e)
        }
    }

    private suspend fun dictionaries(ctx: Context, e: Engine) {
        vocabularyChanged()
        val active = App.instance.settings.reviewLanguages()
        val learning = runCatching { e.learningWords().map { it.lang }.toSet() }.getOrDefault(emptySet())
        val langs = active.filter { it in learning }
        for (lang in langs) runCatching { Dictionaries.ensure(ctx, lang) }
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
            app.scope.launch { dictionaries(app, e) }
        }
    }

    /** At most every five minutes. */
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
