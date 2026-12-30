package uk.ccez.launcher

/** Reading and character gloss in this compound. Use the same palette as ccez-lang. */
enum class Tone(val ink: Int) {
    First(0xffff7070.toInt()), Second(0xffffb547.toInt()), Third(0xff63d471.toInt()),
    Fourth(0xff6cb4ff.toInt()), Neutral(0xffc3c7cf.toInt()),
}

data class LetterPart(val glyph: String, val reading: String, val ink: Int, val gloss: String)

/** Alternate by annotated group, skipping plain kana. The colors don't indicate pitch. */
internal fun furiganaInk(index: Int): Int =
    if (index % 2 == 0) 0xffffaec1.toInt() else 0xff98cfff.toInt()

internal fun hanzi(glyph: String, pinyin: String, tone: Tone, gloss: String) =
    LetterPart(glyph, pinyin, tone.ink, gloss)

/** A printed alphabet example or a word from the local Learning list.
 * [highlight] includes the vowel signs on the letter as it appears in [word].
 * It is a substring, not necessarily a prefix (e.g. ण in गणित). */
data class LockLetter(
    val lang: String,
    val letter: String,
    val sound: String,
    val word: String,
    val highlight: String,
    val reading: String,
    val meaning: String,
    val parts: List<LetterPart> = emptyList(),
    val trailingKana: String = "",
    val readingHighlight: IntRange = IntRange.EMPTY,
    // The saved spelling can differ from the painted word, especially in Arabic.
    val savedWord: String? = null,
) {
    // Arabic examples have vowel marks added for display. Personal entries
    // always keep their exact original spelling, including any marks.
    internal val vocabularyWord get() = savedWord ?: if (lang == "ar") word.filter(Char::isLetter) else word

    // Each built-in deck has one example per letter. Never persist a personal word here.
    internal val exampleId get() = "$lang:$letter"
}

/** Both the alphabet examples and dictionary guides bracket the exact
 * reading span. Never pass those markers on to text layout or speech. */
internal fun alphabetLetter(
    lang: String, letter: String, sound: String, word: String, highlight: String,
    annotated: String, meaning: String,
): LockLetter {
    val start = annotated.indexOf('[')
    val close = annotated.indexOf(']')
    if (start < 0 || close <= start + 1) {
        return LockLetter(lang, letter, sound, word, highlight, annotated, meaning)
    }
    val reading = annotated.removeRange(close, close + 1).removeRange(start, start + 1)
    return LockLetter(lang, letter, sound, word, highlight, reading, meaning,
        readingHighlight = start until (close - 1))
}

internal val LockLetter.focusInk: Int?
    get() = (parts.firstOrNull { it.reading.isNotEmpty() } ?: parts.firstOrNull())?.ink
