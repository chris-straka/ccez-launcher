package uk.ccez.launcher

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A printed example, independent of the user's vocabulary and review history.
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
)

/** Home can offer help with the example actually shown on the lock screen. */
object LockLetters {
    private val shown = MutableStateFlow<LockLetter?>(null)
    val current = shown.asStateFlow()

    internal fun show(example: LockLetter?) {
        shown.value = example
    }
}
