package uk.ccez.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.homeGrammar

// Use the same symbols as Tube. The Keys core identifies the displayed form.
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
    "imperfect" to R.drawable.grammar_imperfect,
    "reflexive" to R.drawable.grammar_reflexive,
)

private fun explain(label: String) = when (label) {
    "infinitive" -> "Infinitive · the base verb"
    "transitive" -> "Transitive · takes a direct object"
    "intransitive" -> "Intransitive · no direct object"
    "reflexive" -> "Reflexive · acts on itself"
    "imperfect" -> "Imperfect · was doing or used to do"
    "subjunctive" -> "Subjunctive · wishes or doubt"
    "conditional" -> "Conditional · would do"
    "past participle" -> "Past participle · as in “has gone”"
    "present participle" -> "Present participle · as in “is going”"
    "gerund" -> "Gerund · a verb used as a noun"
    "comparative" -> "Comparative · more or less"
    "superlative" -> "Superlative · most or least"
    "singular" -> "Singular · one"
    "plural" -> "Plural · more than one"
    "masculine", "feminine", "neuter" -> label.replaceFirstChar { it.titlecase() } + " gender"
    "past", "present", "future" -> label.replaceFirstChar { it.titlecase() } + " tense"
    else -> label.replaceFirstChar { it.titlecase() }
}

@Composable internal fun ReviewToolbar(
    w: ScreenWord, entry: ReviewEntry, taps: ReviewTaps,
    menu: @Composable () -> Unit,
) {
    val labels = remember(w, entry.card) { homeGrammar(w, entry.card).filter { it in grammarArt } }
    var explanation by remember(w, labels) { mutableStateOf<String?>(null) }
    LaunchedEffect(explanation) {
        if (explanation != null) {
            delay(5_000)
            explanation = null
        }
    }
    Row(Modifier.widthIn(max = 356.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            // Each 26 dp glyph has 4 dp on either side. Put the remaining
            // touch space on the group's outer edges, away from its neighbours.
            val slot = 34.dp
            val edge = 7.dp
            val count = ((maxWidth - edge * 2) / slot).toInt().coerceIn(0, labels.size)
            val visible = explanation?.let { listOf(it) } ?: labels.take(count)
            Row(verticalAlignment = Alignment.CenterVertically) {
                visible.forEachIndexed { index, label ->
                    val start = if (index == 0) edge else 0.dp
                    val end = if (index == visible.lastIndex) edge else 0.dp
                    Box(
                        modifier = Modifier.size(slot + start + end, 48.dp).then(taps.inside)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { explanation = if (explanation == label) null else label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(painterResource(grammarArt.getValue(label)), label,
                            Modifier.padding(start = start, end = end).size(26.dp, 22.dp))
                    }
                }
                explanation?.let {
                    Text(explain(it), color = Palette.fg,
                        fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2)
                }
            }
        }
        menu()
    }
}
