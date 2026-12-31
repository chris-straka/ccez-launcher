package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.StripWord
import uk.ccez.keys.core.WordStatus
import uk.ccez.words.client.OfflineWords

internal data class SentenceWord(val token: StripWord, val hint: ReviewHint, val start: Int, val offset: Int = 0) {
    fun selection(lang: String) = SentenceSelection(lang, token.text, hint.line, start, hint.translation)
}

/** One slot per occurrence in the open review. A late lookup cannot undo an explicit save. */
internal class SelectionState {
    var reading by mutableStateOf<SentenceReading?>(null)
    var saving by mutableStateOf<WordStatus?>(null)
    var failed by mutableStateOf(false)
    var revision = 0

    fun save(tools: ReviewTools, tap: SentenceSelection, target: WordStatus) {
        val shown = reading ?: return
        if (saving != null || shown.status == target) return
        revision++
        saving = target
        failed = false
        // Finish even if the learner closes the lookup or opens a different word.
        App.instance.scope.launch(Dispatchers.Main.immediate) {
            val result = withContext(Dispatchers.IO) { tools.saveSelection(tap, target, shown) }
            failed = result.changed || result.reading == null
            if (result.changed || result.reading != null) reading = result.reading
            saving = null
        }
    }
}

internal class SentenceLookup(val word: SentenceWord, val lang: String, val state: SelectionState) {
    var fallback by mutableStateOf<String?>(null)
    var provisional by mutableStateOf(false)
    val gloss get() = state.reading?.meaning ?: if (state.failed) "" else fallback
    val letter = letterAt(lang, word.token.text, word.offset)

    fun topic(): WordTopic {
        val head = state.reading?.word ?: word.token.text
        val meaning = state.reading?.meaning ?: fallback.takeUnless { provisional }.orEmpty()
        val w = ScreenWord(lang, head, word.token.text, meaning, emptyList())
        return WordTopic(w, word.token.ruby, meaning, word.hint)
    }
}

internal class SentenceActions(
    val lang: String, val tools: ReviewTools, val say: (String, String) -> Unit,
    val lookup: SentenceLookup?, val readings: Map<SentenceSelection, SelectionState>,
    val select: (SentenceWord) -> Unit,
) {
    fun sentence(hint: ReviewHint) = lookup?.word?.takeIf { it.hint.line == hint.line }?.let {
        highlightedSentence(hint.line, it.token.text, it.start)
    } ?: highlightedSentence(hint.line, hint.form)
}

// Keep the original line and review alive. Changing the page, the selected
// occurrence or the review discards all late replies from the prior selection.
@Composable internal fun loadLookup(lookup: SentenceLookup, tools: ReviewTools, answer: String) {
    val version by WordSync.vocabularyChanges.collectAsState()
    LaunchedEffect(lookup, tools, answer, version) {
        val state = lookup.state
        if (state.saving != null) return@LaunchedEffect
        val revision = state.revision
        val (token, hint, start) = lookup.word
        val target = token.text.equals(hint.form, ignoreCase = true) &&
            start == hint.line.indexOf(hint.form, ignoreCase = true)
        val tap = lookup.word.selection(lookup.lang)
        val result = withContext(Dispatchers.IO) { tools.preview(tap) }
        if (revision != state.revision) return@LaunchedEffect
        if (result.reading != null) {
            state.reading = result.reading
            lookup.provisional = false
        } else if (state.reading == null) {
            // A saved example answer beats a generic hint. Never promote a hint
            // to a reading or send it to chat, sync, or the status buttons.
            val exact = target && answer.isNotBlank() && start == hint.line.lastIndexOf(hint.form, ignoreCase = true)
            val local = if (!exact && result.offline) {
                OfflineWords.hint(App.instance, tap.lang, tap.term, tap.sentence, tap.start, tap.translation)
            } else null
            if (revision != state.revision) return@LaunchedEffect
            lookup.provisional = local != null
            lookup.fallback = if (exact) answer else local.orEmpty()
        }
    }
}

// Follow Keys' strip. Preserve the accent and the original text offsets
// for the aligned gloss, tapping, selection and line wrapping.
private fun AnnotatedString.withStatuses(words: List<SentenceWord>, statuses: List<WordStatus>): AnnotatedString {
    val focus = spanStyles.firstOrNull()
    return buildAnnotatedString {
        append(this@withStatuses)
        for ((index, word) in words.withIndex()) {
            val (token, _, start) = word
            val end = start + token.text.length
            when (statuses[index]) {
                WordStatus.KNOWN -> if (focus == null || end <= focus.start || start >= focus.end) {
                    addStyle(SpanStyle(color = Palette.dim), start, end)
                }
                WordStatus.LEARNING -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
                WordStatus.NEW -> Unit
            }
        }
    }
}

// TextLayoutResult returns an insertion point. On the right half of the last
// letter that can be the space after the word. Use the glyph under the finger.
internal fun TextLayoutResult.glyph(point: Offset): Int? {
    val at = getOffsetForPosition(point)
    fun hit(i: Int) = i in layoutInput.text.indices && getBoundingBox(i).contains(point)
    return when {
        hit(at) -> at
        hit(at - 1) -> at - 1
        // A grapheme can span several zero-width offsets. The first
        // offset usually owns the entire box (e.g. a Hindi conjunct).
        else -> (at - 2 downTo 0).firstOrNull(::hit)
    }
}

/** Only observe the position. Compose arbitrates taps, scrolling and long-press
 * selection. Keep the entire sentence in one Text for wrapping and selection. */
@Composable internal fun SelectableSentence(
    hint: ReviewHint, actions: SentenceActions,
    content: @Composable (AnnotatedString, Modifier, (TextLayoutResult) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val version by WordSync.vocabularyChanges.collectAsState()
    val tokens = remember(hint, actions.lang, actions.tools, version) {
        scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val parts = runCatching { actions.tools.senseEngine().stripWords(actions.lang, hint.line) }
                .getOrDefault(emptyList())
            var start = 0
            parts.mapNotNull { token ->
                val i = start
                start += token.text.length
                if (token.word) SentenceWord(token, hint, i) else null
            }
        }
    }
    // Accessibility can re-read its lambda before recomposition. Capture the same
    // immutable word list used to compute the matching statuses for this frame.
    val words = produceState(emptyList<SentenceWord>(), tokens) { value = tokens.await() }.value
    val lookup = actions.lookup?.takeIf { it.word.hint.line == hint.line }
    // A local token carries a spelling-level estimate. Don't propagate a saved
    // sense between repeated spellings, or let a refresh undo a verified answer.
    val counts = remember(words) { words.groupingBy { it.token.text.lowercase() }.eachCount() }
    val statuses = words.map { item ->
        actions.readings[item.selection(actions.lang)]?.reading?.status
            ?: if (counts[item.token.text.lowercase()] == 1) item.token.status else WordStatus.NEW
    }
    val sentence = remember(hint, lookup, words, statuses, Palette.accent) {
        actions.sentence(hint).withStatuses(words, statuses)
    }
    var layout by remember(hint.line) { mutableStateOf<TextLayoutResult?>(null) }
    var down by remember(hint.line) { mutableStateOf<Offset?>(null) }
    val taps = Modifier.pointerInput(hint.line) {
        awaitEachGesture {
            down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
        }
    }.clickable(onClickLabel = "Hear sentence") {
        val index = down?.let { layout?.glyph(it) }
        down = null
        scope.launch {
            val match = if (index == null) null else tokens.await().firstOrNull {
                index >= it.start && index < it.start + it.token.text.length
            }
            if (match == null || index == null) actions.say(hint.line, actions.lang)
            else actions.select(match.copy(offset = index - match.start))
        }
    }.semantics {
        customActions = words.mapIndexed { index, item ->
            val label = when (statuses[index]) {
                WordStatus.LEARNING -> ", Learning"
                WordStatus.KNOWN -> ", Known"
                WordStatus.NEW -> ""
            }
            CustomAccessibilityAction("Look up ${item.token.text}$label") { scope.launch { actions.select(item) }; true }
        }
    }
    SelectionContainer { content(sentence, taps) { layout = it } }
}

@Composable internal fun LookupToolbar(
    lookup: SentenceLookup, actions: SentenceActions, taps: ReviewTaps, dismiss: () -> Unit, chat: (WordTopic) -> Unit,
) {
    Row(Modifier.widthIn(max = 356.dp).fillMaxWidth().then(taps.inside), horizontalArrangement = Arrangement.End) {
        IconAction(LauncherIcons.Speaker, "Hear word", tint = Palette.accent) {
            actions.say(lookup.word.token.text, lookup.lang)
        }
        IconAction(LauncherIcons.Chat, "Chat") { chat(lookup.topic()) }
        IconAction(LauncherIcons.Close, "Close lookup", tint = Palette.label, onClick = dismiss)
    }
}

@Composable internal fun LookupMeaning(lookup: SentenceLookup, modifier: Modifier = Modifier, size: TextUnit = 18.sp) {
    val gloss = lookup.gloss
    Text(when (gloss) { null -> "…"; "" -> "Meaning unavailable"; else -> gloss },
        modifier = modifier.testTag("lookup-meaning"), color = if (gloss.isNullOrBlank()) Palette.label else Palette.accent,
        textAlign = TextAlign.Center,
        fontStyle = if (lookup.provisional) FontStyle.Italic else FontStyle.Normal,
        fontSize = size, lineHeight = 23.sp)
}

@Composable internal fun LookupActions(
    lookup: SentenceLookup, actions: SentenceActions, modifier: Modifier,
) {
    val state = lookup.state
    val saving = state.saving
    Column(modifier.widthIn(max = 356.dp).fillMaxWidth().testTag("sentence-word"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.failed) Text("Couldn’t save this word.", color = Palette.label)
        if (lookup.lang != "en") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun choice(target: WordStatus, label: String, symbol: String) {
                val active = state.reading?.status == target
                val enabled = state.reading != null && saving == null && !active
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (active) Palette.accent else Palette.raised)
                    .semantics { selected = active; contentDescription = label }
                    .clickable(enabled = enabled, role = Role.Button) {
                        state.save(actions.tools, lookup.word.selection(lookup.lang), target)
                    },
                    contentAlignment = Alignment.Center) {
                    // Keep each symbol centered as the check moves between buttons.
                    Text(symbol, fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics {})
                    val mark = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)
                    if (active) {
                        Icon(LauncherIcons.Check, null, mark.size(22.dp).testTag("status-check"), tint = Palette.bg)
                    } else if (saving == target) {
                        CircularProgressIndicator(mark.size(18.dp), color = Palette.accent, strokeWidth = 2.dp)
                    }
                }
            }
            choice(WordStatus.LEARNING, "Learning", "🌱")
            choice(WordStatus.KNOWN, "Known", "🧠")
        }
    }
}
