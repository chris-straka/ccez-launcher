package uk.ccez.launcher

import android.content.Context
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.LearningWord
import uk.ccez.keys.core.ScreenWord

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

    /** The launcher's word settings, kept in the core's own settings too. */
    fun applyWordSettings(ctx: Context, e: Engine) {
        val app = ctx as? App ?: (ctx.applicationContext as? App) ?: return
        runCatching { e.setSetting("learning.screen", app.settings.number("words.count").toString()) }
        runCatching { e.setSetting("learning.screen_langs", app.settings.number("words.langs").toString()) }
        runCatching { e.setSetting("words.server", org.json.JSONObject.quote(app.settings.get("words.server") as String)) }
    }

    /**
     * Words to put on home now (the core's screen_words: due by the core
     * review schedule, languages taking turns, each with its short
     * meaning). Call off the main thread.
     */
    fun screenWords(ctx: Context, up: List<ScreenWord>): List<ScreenWord> {
        val e = engineOrNull() ?: return emptyList()
        return runCatching {
            e.screenWords(up.map { LearningWord(it.lang, it.word) })
        }.onFailure { failed("screen-words-failed", it) }.getOrDefault(emptyList())
    }

    /** Ask the core for due words first. A swipe can pass the only due
     * word once, as in Keys. Extra practice also comes from the core. */
    fun review(app: App, skip: ScreenWord?): ScreenWord? {
        val e = engineOrNull() ?: return null
        val due = screenWords(app, emptyList())
        due.firstOrNull { it.lang != skip?.lang || it.word != skip.word }?.let { return it }
        return runCatching {
            val now = ZonedDateTime.now()
            val midnight = now.toLocalDate().atStartOfDay(now.zone)
            val limit = app.settings.number("words.langs")
            val languages = if (limit > 0) e.settingStrings("languages.learning").take(limit) else null
            val pick = e.practiceWords(midnight.toEpochSecond().toULong(), now.toEpochSecond().toULong())
                .filter { (l, w) -> (languages == null || l in languages) && (l != skip?.lang || w != skip.word) }
                .randomOrNull() ?: return@runCatching due.firstOrNull()
            ScreenWord(pick.lang, pick.word, pick.word, e.cardMeaning(pick.lang, pick.word), emptyList())
        }.onFailure { failed("review-failed", it) }.getOrNull()
    }

    /** A word's status set on its card (Learning / Known / neither). */
    fun setStatus(ctx: Context, lang: String, word: String, status: uk.ccez.keys.core.WordStatus, scope: CoroutineScope): Job =
        scope.launch(Dispatchers.IO) {
            runCatching { engine(ctx).setWordStatus(lang, word, status) }
                .onSuccess {
                    LockVocabulary.changed()
                    WordSync.soon(ctx)
                }
                .onFailure { failed("word-status-failed", it) }
        }

    /** The write survives leaving home. Wait for it before asking for the next word. */
    fun grade(ctx: Context, word: ScreenWord, grade: Grade, scope: CoroutineScope): Job =
        scope.launch(Dispatchers.IO) {
            runCatching {
                check(engine(ctx).gradeScreenWord(word.lang, word.word, grade))
                Today.bump(ctx)
                WordSync.soon(ctx)
            }.onFailure { failed("grade-failed", it) }
        }
}
