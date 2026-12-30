package uk.ccez.launcher

import android.content.Context
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.json.JSONArray
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.HomeCard
import uk.ccez.keys.core.HomeGrade
import uk.ccez.keys.core.LearningWord
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

/**
 * The one way into the ccez-keys core (Rust, UniFFI): learning words,
 * their cards and the review schedule. No word logic lives in Kotlin.
 * Made on a background thread after home is up, so showing home never
 * waits on it.
 */
object Words {
    @Volatile private var engine: Engine? = null

    fun engineOrNull(): Engine? = engine

    @Synchronized fun engine(ctx: Context): Engine =
        engine ?: Engine(ctx.filesDir.resolve("launcher-core").path).also { engine = it }

    fun warm(ctx: Context, scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val e = engine(ctx)
                applyWordSettings(ctx, e)
                WordSync.maybe(ctx)
            }.onFailure { App.instance.launcherLog.log("error", "core-start-failed", "error" to it.toString()) }
        }
    }

    /** A core call that failed: its kind only (a message could quote a word). */
    private fun failed(event: String, e: Throwable) {
        runCatching { App.instance.launcherLog.log("error", event, "error" to e.javaClass.simpleName) }
    }

    // Only this app's private engine changes order. Keep every language
    // available for sync, dictionary downloads and the lock wallpaper.
    internal fun reviewLanguages(e: Engine, selected: List<String>, count: Int) {
        val all = e.settingStrings("languages.learning")
        val ordered = (selected + SettingDefs.studyLanguages + all).distinct()
        if (ordered != all) e.setSetting("languages.learning", JSONArray(ordered).toString())
        // In the core a zero language limit means all. Pause reviews
        // explicitly when every flag is off, keeping the batch size saved.
        e.setSetting("learning.screen", if (selected.isEmpty()) "0" else count.toString())
        e.setSetting("learning.screen_langs", selected.size.toString())
    }

    private var appliedVersion = -1
    @Synchronized fun applyWordSettings(ctx: Context, e: Engine) {
        val app = ctx as? App ?: (ctx.applicationContext as? App) ?: return
        val version = app.settings.version.value
        if (version == appliedVersion && e === engine) return
        reviewLanguages(e, app.settings.reviewLanguages(), app.settings.number("words.count"))
        e.setSetting("words.server", org.json.JSONObject.quote(app.settings.get("words.server") as String))
        if (e === engine) appliedVersion = version
    }

    /**
     * Words to put on home now (the core's launcher_screen_words: due by the core
     * review schedule, languages taking turns, each with its short
     * meaning). Call off the main thread.
     */
    fun screenWords(ctx: Context, up: List<ScreenWord>): List<ScreenWord> {
        val e = engineOrNull() ?: return emptyList()
        return runCatching {
            applyWordSettings(ctx, e)
            e.launcherScreenWords(up.map { LearningWord(it.lang, it.word) })
        }.onFailure { failed("screen-words-failed", it) }.getOrDefault(emptyList())
    }

    /** Only a card actually displayed on home consumes a turn. Gates and background
     * sync share the schedule, but don't advance the home language rotation. */
    var homeTurn = 0uL

    fun review(turn: ULong, skip: HomeCard?): HomeCard? {
        val e = engineOrNull() ?: return null
        return runCatching {
            applyWordSettings(App.instance, e)
            val now = ZonedDateTime.now()
            val midnight = now.toLocalDate().atStartOfDay(now.zone)
            e.homeCard(turn, skip, midnight.toEpochSecond().toULong())
        }.onFailure { failed("review-failed", it) }.getOrNull()
    }

    private fun statusChanged(ctx: Context) {
        WordSync.vocabularyChanged()
        WordSync.soon(ctx)
    }

    /** A lookup can close immediately. Keep the write alive without advancing the review. */
    internal fun saveSelection(
        lang: String, word: String, sentence: String, status: WordStatus, source: () -> Engine,
    ): Deferred<Boolean> {
        val app = App.instance
        return app.scope.async(Dispatchers.IO) {
            val saved = runCatching {
                val engine = source()
                when (status) {
                    WordStatus.LEARNING -> engine.learnSentenceWord(lang, word, sentence)
                    WordStatus.KNOWN -> {
                        engine.setWordStatus(lang, word, status)
                        // The core ignores selections without a usable headword.
                        engine.wordStatus(lang, word) == status
                    }
                    WordStatus.NEW -> false
                }
            }.onFailure { failed("save-selection-failed", it) }.getOrDefault(false)
            if (saved) statusChanged(app)
            saved
        }
    }

    /** A word's status set on its card (Learning / Known / neither). */
    fun setStatus(ctx: Context, lang: String, word: String, status: WordStatus, scope: CoroutineScope): Job =
        scope.launch(Dispatchers.IO) {
            runCatching { engine(ctx).setWordStatus(lang, word, status) }
                .onSuccess { statusChanged(ctx) }
                .onFailure { failed("word-status-failed", it) }
        }

    internal fun retireMeaning(ctx: Context, w: ScreenWord, id: ULong, scope: CoroutineScope) =
        scope.launch(Dispatchers.IO) {
            val saved = runCatching { engine(ctx).markHomeMeaningKnown(w.lang, w.word, id) }
                .onFailure { failed("meaning-known-failed", it) }.getOrDefault(false)
            if (!saved) notify(ctx, "Couldn’t save this meaning") else WordSync.soon(ctx)
        }

    internal class SavedGrade(val answer: HomeGrade, val grade: Grade)

    /** The write survives leaving home. Back can arrive before it finishes. */
    internal fun grade(
        ctx: Context, word: ScreenWord, grade: Grade, scope: CoroutineScope, original: SavedGrade? = null, senseId: ULong? = null,
    ): Deferred<SavedGrade?> =
        scope.async(Dispatchers.IO) {
            val answer = runCatching {
                if (senseId != null) engine(ctx).gradeHomeSense(word.lang, word.word, senseId, grade, original?.answer)
                else if (original == null) engine(ctx).gradeHomeWord(word.lang, word.word, grade)
                else engine(ctx).correctHomeGrade(original.answer, grade)
            }.onFailure { failed("grade-failed", it) }.getOrNull()
            if (answer == null) {
                notify(ctx, if (original == null) "Couldn’t save review" else "Couldn’t change review")
                return@async original
            }
            if (original == null) Today.bump(ctx)
            WordSync.soon(ctx)
            SavedGrade(answer, grade)
        }

    private fun notify(ctx: Context, message: String) {
        android.os.Handler(ctx.mainLooper).post {
            android.widget.Toast.makeText(ctx, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
