package uk.ccez.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

// Tube's grammar artwork, plus a cube and lightning bolt for nouns and verbs.
// The core supplies the dictionary labels and abbreviated screen tags.
private val grammarArt = mapOf(
    "masculine" to R.drawable.grammar_masculine,
    "feminine" to R.drawable.grammar_feminine,
    "neuter" to R.drawable.grammar_neuter,
    "singular" to R.drawable.grammar_singular,
    "plural" to R.drawable.grammar_plural,
    "transitive" to R.drawable.grammar_transitive,
    "intransitive" to R.drawable.grammar_intransitive,
    "present participle" to R.drawable.grammar_present_participle,
    "past participle" to R.drawable.grammar_past_participle,
    "infinitive" to R.drawable.grammar_infinitive,
    "past" to R.drawable.grammar_past,
    "present" to R.drawable.grammar_present,
    "future" to R.drawable.grammar_future,
    "gerund" to R.drawable.grammar_gerund,
    "conditional" to R.drawable.grammar_conditional,
    "subjunctive" to R.drawable.grammar_subjunctive,
    "comparative" to R.drawable.grammar_comparative,
    "superlative" to R.drawable.grammar_superlative,
    "noun" to R.drawable.grammar_noun,
    "verb" to R.drawable.grammar_verb,
)

private fun symbols(w: ScreenWord, entry: ReviewEntry): List<String> {
    val card = entry.card
    return (listOf(card?.gender.orEmpty()) + card?.pos.orEmpty() + w.tags)
        .flatMap { it.split(',', ';') }
        .map {
            when (val label = it.lowercase().trim()) {
                "n", "proper noun" -> "noun"
                "v", "suru verb" -> "verb"
                "tr" -> "transitive"
                "intr" -> "intransitive"
                "m" -> "masculine"
                "f" -> "feminine"
                else -> label
            }
        }.filter { it in grammarArt }.distinct().take(3)
}

@Composable internal fun ReviewToolbar(
    w: ScreenWord, entry: ReviewEntry,
    hear: () -> Unit, onStatus: (WordStatus) -> Unit, close: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val labels = remember(w, entry.card) { symbols(w, entry) }
    val known = entry.card?.status == WordStatus.KNOWN
    Row(Modifier.widthIn(max = 356.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val count = ((maxWidth + 4.dp) / 30.dp).toInt().coerceIn(0, labels.size)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (label in labels.take(count)) {
                    Image(painterResource(grammarArt.getValue(label)), label, Modifier.size(26.dp, 22.dp))
                }
            }
        }
        IconAction(LauncherIcons.Listen, "Hear word", tint = Palette.accent, onClick = hear)
        IconButton(
            onClick = { onStatus(if (known) WordStatus.LEARNING else WordStatus.KNOWN) },
            modifier = Modifier.size(48.dp).semantics { selected = known },
        ) {
            Icon(painterResource(R.drawable.ic_word_brain), if (known) "Return to learning" else "Mark known",
                Modifier.size(25.dp), tint = if (known) Palette.accent else androidx.compose.ui.graphics.Color(0xFFFFAEC1))
        }
        menu()
        IconAction(LauncherIcons.Close, "Close word tools", tint = Palette.dim, onClick = close)
    }
}
