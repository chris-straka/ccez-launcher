package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.Card
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus
import uk.ccez.keys.core.rubySplit

/** Always annotate the spelling tapped on home. The dictionary head can
 * include a second spelling, or be the lemma of the selected form. */
internal fun reviewRuby(
    engine: Engine, lang: String, word: String, reading: String, annotations: JapaneseAnnotations? = null,
): List<Ruby> {
    if (lang != "ja" && lang != "zh") return emptyList()
    if (lang == "ja" && reading.isNotBlank()) {
        val kana = reading.substringBefore(", ").trim()
        val runs = rubySplit(word, kana)
        if (runs.none { it.rt.isNotEmpty() && it.text.length > 1 }) return runs
        // Keys keeps adjacent kanji together. Split only with a matching
        // spelling and pronunciation, never guess where a syllable belongs.
        val pairs = annotations ?: JapaneseAnnotations.forReview(engine, word)
        return pairs.ruby[word to kana] ?: runs
    }
    // Keys tokenizes compounds and places tone-marked syllables above Han characters.
    val parts = engine.stripWords(lang, word).flatMap { it.ruby }
    if (parts.any { it.rt.isNotBlank() } && parts.joinToString("") { it.text } == word) return parts
    return if (reading.isNotBlank()) listOf(Ruby(word, reading)) else emptyList()
}

internal data class ReviewEntry(
    val meaning: String,
    val card: Card? = null,
    val ruby: List<Ruby> = emptyList(),
    val loading: Boolean = false,
    val retry: Boolean = false,
) {
    // Read the same kana as the heading, including the kana between kanji.
    fun spoken(w: ScreenWord): String =
        if (w.lang == "ja" && ruby.isNotEmpty()) ruby.joinToString("") { it.rt.ifEmpty { it.text } }
        else w.word
}

internal val ScreenWord.showReadingOnHome: Boolean
    get() = lang == "ja" || lang == "zh"

/** The prompt and card share one lookup. A saved gloss may have no reading. */
@Composable internal fun rememberReviewEntry(w: ScreenWord, attempt: Int): ReviewEntry {
    val app = App.instance
    var entry by remember(w) { mutableStateOf(ReviewEntry(w.meaning, loading = true)) }
    LaunchedEffect(w) { uk.ccez.voice.MacVoice.warm(app, w.lang) }
    LaunchedEffect(w, attempt) {
        entry = entry.copy(loading = true, retry = false)
        entry = withContext(Dispatchers.IO) {
            runCatching {
                val engine = Words.engine(app)
                if (attempt > 0 || w.showReadingOnHome || w.meaning.isBlank()) {
                    Dictionaries.ensure(app, w.lang, retry = attempt > 0)
                }
                val card = engine.wordCard(w.lang, w.word, "")
                val reading = card?.takeIf { it.lemma.isEmpty() || it.lemma == w.word }?.reading.orEmpty()
                ReviewEntry(
                    meaning = w.meaning.ifBlank { engine.cardMeaning(w.lang, w.word) },
                    card = card,
                    ruby = reviewRuby(engine, w.lang, w.word, reading),
                    retry = !engine.dictionaryReady(w.lang),
                )
            }.getOrElse { ReviewEntry(w.meaning, retry = true) }
        }
    }
    return entry
}

/** Size the whole line together so wide readings don't push the next character
 * over its neighbour. Long phrases can wrap between the core's ruby runs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ReadingHead(parts: List<Ruby>, maxSize: Int = 48, lang: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("reading-head")) {
        val units = parts.sumOf { maxOf(it.text.length.toDouble(), it.rt.length * 0.4 + 0.08) }.toFloat()
        val available = with(LocalDensity.current) { maxWidth.toSp().value }
        val size = (available / units.coerceAtLeast(1f)).coerceIn(26f, maxSize.toFloat())
        val locale = remember(lang) { LocaleList(lang) }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            var index = 0
            for (part in parts) {
                val ink = if (lang == "ja" && part.rt.isNotEmpty()) Color(furiganaInk(index++)) else null
                Column(Modifier.align(Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (part.rt.isNotEmpty()) {
                        Text(part.rt, color = ink ?: Palette.accent, fontSize = (size * 0.39f).coerceAtLeast(14f).sp,
                            lineHeight = 1.18.em, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 1.dp).testTag("pronunciation"))
                    }
                    Text(part.text, color = ink ?: Palette.fg, fontSize = size.sp, lineHeight = 1.18.em,
                        style = androidx.compose.ui.text.TextStyle(localeList = locale),
                        textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ReviewDetails(
    w: ScreenWord, entry: ReviewEntry, onRetry: () -> Unit, hear: () -> Unit, copy: () -> Unit,
    close: () -> Unit, onGrade: (Grade) -> Unit, onStatus: (WordStatus) -> Unit,
    tools: ReviewTools, correction: String?, onEdit: (String?) -> Unit,
) {
    val illustration = rememberIllustration(w, tools)

    val card = entry.card
    var more by remember(w) { mutableStateOf(false) }
    val meanings = (listOfNotNull(correction, entry.meaning) + card?.meanings.orEmpty()).filter { it.isNotBlank() }.distinct()
    val pos = card?.pos.orEmpty().take(2).joinToString(" · ")
    Column(
        Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(12.dp)
            .clip(RoundedCornerShape(26.dp)).background(Palette.raised)
            .padding(horizontal = 16.dp).testTag("review-card"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(pos, color = Palette.dim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp))
            IconAction(LauncherIcons.Listen, "Hear word", tint = Palette.accent, onClick = hear)
            ReviewMenu(w, tools, illustration, meanings.firstOrNull().orEmpty(), correction != null, onEdit)
            IconAction(LauncherIcons.Close, "Close card", tint = Palette.label, onClick = close)
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().combinedClickable(onClickLabel = "Hear word", onClick = hear,
                    onLongClickLabel = "Copy word", onLongClick = copy).padding(vertical = 10.dp).testTag("review-head"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (entry.ruby.any { it.rt.isNotBlank() }) {
                    ReadingHead(entry.ruby, 56, w.lang)
                    if (w.lang == "zh" && card?.reading?.contains(",") == true) {
                        Text(card.reading, color = Palette.label, fontSize = 16.sp)
                    }
                } else {
                    if (card != null && card.reading.isNotBlank() && card.reading != w.word && (card.lemma.isBlank() || card.lemma == w.word)) {
                        Text(card.reading, color = Palette.accent, fontSize = 19.sp)
                    }
                    ReviewHeading(w.shown, if (w.showReadingOnHome) 56 else 40)
                }
                val lemma = card?.lemma.orEmpty().ifBlank { card?.word.orEmpty() }
                if (lemma.isNotBlank() && lemma != w.word && lemma != w.shown) {
                    Text(lemma, color = Palette.dim, fontSize = 18.sp)
                }
            }
            meanings.firstOrNull()?.let {
                Text(it, color = Palette.fg, fontSize = 21.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
            }
            if (more) for (meaning in meanings.drop(1)) {
                Text(meaning, color = Palette.label, fontSize = 16.sp, lineHeight = 22.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
            when {
                entry.loading -> Text("Opening dictionary…", color = Palette.dim)
                entry.retry -> Text("Retry dictionary download", color = Palette.accent,
                    modifier = Modifier.clickable(onClick = onRetry).padding(vertical = 14.dp))
                meanings.isEmpty() -> Text("No dictionary entry", color = Palette.dim)
            }
            PictureExample(illustration, tools)
            FlowRow(
                Modifier.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                StatusChip("Learning", true, "word-learning") { onStatus(WordStatus.NEW) }
                StatusChip("Known", false, "word-known") { onStatus(WordStatus.KNOWN) }
                if (meanings.size > 1) {
                    StatusChip(if (more) "Less" else "More", false, "word-more") { more = !more }
                }
            }
        }
        Hairline()
        ReviewGrades(onGrade, { onStatus(WordStatus.KNOWN) }, Modifier.padding(vertical = 16.dp))
    }
}
