package uk.ccez.launcher

import android.content.Context
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.LearningWord
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.WordStatus

internal val lockLanguages = setOf("ar", "hi", "zh", "ja")

/** The core owns Learning membership and ordering. No due-card or grading calls. */
internal class LockDecks(val personal: Map<String, List<LockLetter>>? = null, hidden: Set<String> = emptySet()) {
    private class Deck(val examples: List<LockLetter>, val saved: List<LockLetter>)
    private val decks = LetterExamples.decks.mapNotNull { all ->
        val lang = all.first().lang
        val examples = if (personal == null || lang == "ar" || lang == "hi") {
            if (hidden.isEmpty()) all else all.filterNot { it.exampleId in hidden }
        } else emptyList()
        val saved = personal?.get(lang).orEmpty()
        if (examples.isEmpty() && saved.isEmpty()) null else Deck(examples, saved)
    }
    val isEmpty get() = decks.isEmpty()

    /** A sync can retire a word while it is still visible. New glosses and
     * changes to the order don't invalidate the word already on the screen. */
    fun contains(card: LockLetter): Boolean = decks.any { deck ->
        deck.examples.any { it.lang == card.lang && it.vocabularyWord == card.vocabularyWord } ||
            deck.saved.any { it.lang == card.lang && it.vocabularyWord == card.vocabularyWord }
    }

    fun at(turn: Long): LockLetter {
        val deck = decks[(turn % decks.size).toInt()]
        val round = turn / decks.size
        val alternate = deck.examples.isNotEmpty() && deck.saved.isNotEmpty()
        val source = when {
            deck.examples.isEmpty() || (alternate && round % 2 != 0L) -> deck.saved
            else -> deck.examples
        }
        val index = if (alternate) round / 2 else round
        return source[(index % source.size).toInt()]
    }

    /** Verify sync and dictionary coverage without disclosing the words. */
    fun counts() = JSONObject().apply {
        put("personal", personal != null)
        for (lang in lockLanguages) {
            val words = personal?.get(lang).orEmpty()
            put(lang, JSONObject().put("words", words.size)
                .put("readings", words.count { it.reading.isNotBlank() })
                .put("meanings", words.count { it.meaning.isNotBlank() })
                .put("grouped", words.count { w -> w.parts.any { it.reading.isNotEmpty() && it.glyph.length > 1 } }))
        }
    }
}

/** Active only while the real lock wallpaper is attached. Prepare immutable
 * artwork on IO after a change, never in a canvas or keyguard callback. */
internal object LockVocabulary {
    @Volatile var current: LockDecks? = null
        private set

    private val prefs get() = App.instance.getSharedPreferences("letter-wallpaper", Context.MODE_PRIVATE)
    var hiddenExamples: Set<String>
        get() = prefs.getStringSet("hidden-examples", null).orEmpty()
        set(ids) {
            prefs.edit().putStringSet("hidden-examples", ids).apply()
            WordSync.vocabularyChanged()
        }

    private data class Source(
        val words: List<LearningWord>, val ready: Set<String>, val connected: Boolean, val dictionaries: Long,
    )

    /** Read on IO even if the Learning list hasn't changed. A built-in
     * example can go straight from New to Known on another device. */
    private fun excludedExamples(engine: Engine, offlineExamples: Boolean): Set<String> = buildSet {
        addAll(hiddenExamples)
        for (deck in LetterExamples.decks) {
            if (!offlineExamples && deck.first().lang !in listOf("ar", "hi")) continue
            for (example in deck) {
                // Learning entries already have a turn in the personal list.
                if (engine.wordStatus(example.lang, example.vocabularyWord) != WordStatus.NEW ||
                    (example.word != example.vocabularyWord && engine.wordStatus(example.lang, example.word) != WordStatus.NEW)) {
                    add(example.exampleId)
                }
            }
        }
    }

    fun watch(loaded: (LockDecks) -> Unit): Job = App.instance.scope.launch {
        val app = App.instance
        var previous: Source? = null
        WordSync.vocabularyChanges.collect {
            val decks = try {
                val engine = Words.engine(app)
                val words = learning(engine)
                val languages = words.map { it.lang }.toSet()
                for (lang in languages) Dictionaries.openInstalled(lang)
                val source = Source(words, languages.filterTo(mutableSetOf()) { engine.dictionaryReady(it) },
                    (app.settings.get("words.server") as String).isNotBlank(), Dictionaries.revision)
                val prepared = if (source == previous && current != null) {
                    val personal = current?.personal
                    LockDecks(personal, excludedExamples(engine, personal == null))
                } else prepare(engine, words, offlineExamples = words.isEmpty() && !source.connected)
                previous = source
                prepared
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                app.launcherLog.log("warn", "lock-words", "error" to error.javaClass.simpleName)
                // Never fall back to unfiltered examples on a failed lookup.
                return@collect
            }
            withContext(Dispatchers.Main) {
                current = decks
                loaded(decks)
            }
        }
    }

    fun detached() { current = null }

    private fun learning(engine: Engine) = engine.learningWords().filter {
        it.lang in lockLanguages && it.word.isNotBlank()
    }

    internal fun prepare(engine: Engine, words: List<LearningWord> = learning(engine),
        offlineExamples: Boolean = false): LockDecks {
        val hidden = excludedExamples(engine, offlineExamples)
        if (offlineExamples) return LockDecks(hidden = hidden)
        val japanese = words.filter { it.lang == "ja" }.mapTo(mutableSetOf()) { it.word }
        val annotations = JapaneseAnnotations.forWords(japanese)
        val alphabet = AlphabetReadings(words)
        val cards = words.map { (lang, word) ->
            if (lang == "ar" || lang == "hi") {
                return@map alphabet.example(lang, word, engine.cardMeaning(lang, word)).copy(savedWord = word)
            }
            val entry = engine.wordCard(lang, word, "")
            val reading = entry?.takeIf { it.lemma.isEmpty() || it.lemma == word }
                ?.reading.orEmpty().substringBefore(", ").trim()
            val runs = reviewRuby(engine, lang, word, reading, annotations).ifEmpty { listOf(Ruby(word, "")) }
            val meaning = engine.cardMeaning(lang, word).ifBlank { entry?.meanings?.firstOrNull().orEmpty() }
            compoundLetter(lang, runs, reading, meaning) { glyph ->
                if (lang == "zh") engine.cardMeaning(lang, glyph)
                else glyph.codePoints().toArray().asList().mapNotNull { annotations.gloss[String(Character.toChars(it))] }
                    .joinToString(" · ")
            }.copy(savedWord = word)
        }
        return LockDecks(cards.groupBy { it.lang }, hidden)
    }
}

/** Keep only annotations for this list. Match spelling AND dictionary reading
 * so that alternate pronunciations never borrow one another's furigana. */
internal class JapaneseAnnotations private constructor(private val wanted: Set<String>) {
    // Share one filtered copy with home even when the wallpaper is off. Load
    // on the calling IO worker, never rescan the asset for each review.
    companion object {
        private var latest: JapaneseAnnotations? = null

        @Synchronized fun forWords(words: Set<String>): JapaneseAnnotations =
            latest?.takeIf { it.wanted == words } ?: JapaneseAnnotations(words).also { latest = it }

        @Synchronized fun forReview(engine: Engine, word: String): JapaneseAnnotations =
            latest?.takeIf { word in it.wanted } ?: forWords(
                engine.learningWords().filter { it.lang == "ja" }.mapTo(mutableSetOf(word)) { it.word },
            )
    }

    val ruby = mutableMapOf<Pair<String, String>, List<Ruby>>()
    val gloss = mutableMapOf<String, String>()

    init {
        if (wanted.isNotEmpty()) {
            val glyphs = wanted.flatMapTo(mutableSetOf()) { it.codePoints().toArray().asList() }
            // Android packages .gz assets under the uncompressed filename.
            val asset = App.instance.assets.open("letter-readings.tsv", android.content.res.AssetManager.ACCESS_STREAMING)
            asset.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.codePointAt(0) !in glyphs) continue
                    val key = line.substringBefore('\t')
                    val second = line.indexOf('\t', key.length + 1)
                    if (second == -1) {
                        gloss[key] = line.substring(key.length + 1)
                    } else if (key in wanted) {
                        val fields = line.split('\t')
                        ruby[key to fields[1]] = (2 until fields.size step 2).map { Ruby(fields[it], fields[it + 1]) }
                    }
                }
            }
        }
    }
}

internal fun compoundLetter(
    lang: String, runs: List<Ruby>, reading: String, meaning: String, gloss: (String) -> String,
): LockLetter {
    var index = 0
    val parts = runs.map { (text, rt) ->
        val ink = when {
            lang == "zh" -> pinyinInk(rt)
            rt.isEmpty() && runs.size > 1 -> 0xfff4f4f5.toInt()
            else -> furiganaInk(index++)
        }
        LetterPart(text, rt, ink, if (rt.isBlank()) "" else gloss(text))
    }
    val focus = parts.firstOrNull { it.reading.isNotEmpty() } ?: parts.first()
    val letter = focus.glyph.take(Character.charCount(focus.glyph.codePointAt(0)))
    val word = parts.joinToString("") { it.glyph }
    val pronounced = if (lang == "zh") parts.joinToString("") { it.reading } else reading
    return LockLetter(lang, letter, focus.reading, word, letter, pronounced, meaning, parts)
}

private fun pinyinInk(reading: String): Int {
    for (mark in Normalizer.normalize(reading, Normalizer.Form.NFD)) {
        when (mark) {
            '\u0304' -> return Tone.First.ink
            '\u0301' -> return Tone.Second.ink
            '\u030c' -> return Tone.Third.ink
            '\u0300' -> return Tone.Fourth.ink
        }
    }
    return Tone.Neutral.ink
}
