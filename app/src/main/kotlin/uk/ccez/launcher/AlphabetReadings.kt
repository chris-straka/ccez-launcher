package uk.ccez.launcher

import android.content.res.AssetManager
import android.icu.text.BreakIterator
import java.text.Normalizer
import java.util.Locale
import uk.ccez.keys.core.LearningWord

/** Display annotations only. Keys owns the saved spelling, status and meaning. */
internal class AlphabetReadings(words: List<LearningWord>) {
    private val alphabets = mapOf("ar" to LetterExamples.arabic, "hi" to LetterExamples.hindi)
    private val readings = mutableMapOf<Pair<String, String>, Pair<String, String>>()

    init {
        for (lang in alphabets.keys) {
            val wanted = words.filter { it.lang == lang }.mapTo(mutableSetOf()) { nfc(it.word) }
            if (wanted.isEmpty()) continue
            val asset = App.instance.assets.open("alphabet-$lang.tsv", AssetManager.ACCESS_STREAMING)
            asset.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val key = line.substringBefore('\t')
                    if (key !in wanted) continue
                    val (_, marked, latin) = line.split('\t')
                    readings[lang to key] = marked.ifEmpty { key } to latin
                }
            }
        }
    }

    private fun nfc(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)

    fun example(lang: String, word: String, meaning: String): LockLetter {
        val (shown, reading) = readings[lang to nfc(word)] ?: (word to "")
        // Color the entire first grapheme in place, including vowel signs,
        // viramas and conjuncts. Never slice the shaped word into separate views.
        val first = shown.indexOfFirst { it.isLetter() }.coerceAtLeast(0)
        val boundaries = BreakIterator.getCharacterInstance(Locale.forLanguageTag(lang))
        boundaries.setText(shown)
        val highlight = shown.substring(first, boundaries.following(first))
        val alphabet = alphabets.getValue(lang)
        val base = alphabet.filter { highlight.startsWith(it.letter) }.maxByOrNull { it.letter.length }
        val letter = base?.letter ?: highlight
        return alphabetLetter(lang, letter, base?.sound.orEmpty(), shown, highlight, reading, meaning)
    }
}
