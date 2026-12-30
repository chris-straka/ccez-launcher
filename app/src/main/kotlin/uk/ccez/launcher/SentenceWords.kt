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

internal data class SentenceWord(val token: StripWord, val hint: ReviewHint, val start: Int, val offset: Int = 0)
internal class SentenceLookup(val word: SentenceWord, val lang: String) {
    var status by mutableStateOf(word.token.status)
    var gloss by mutableStateOf<String?>(null)
    var head = word.token.lemma.ifBlank { word.token.text }
    val letter = letterAt(lang, word.token.text, word.offset)

    fun topic(): WordTopic {
        val w = ScreenWord(lang, head, word.token.text, gloss.orEmpty(), emptyList())
        return WordTopic(w, word.token.ruby, gloss.orEmpty(), word.hint)
    }
}

internal class SentenceActions(
    val lang: String, val tools: ReviewTools, val say: (String, String) -> Unit,
    val lookup: SentenceLookup?, val select: (SentenceWord) -> Unit,
) {
    fun sentence(hint: ReviewHint) = lookup?.word?.takeIf { it.hint.line == hint.line }?.let {
        highlightedSentence(hint.line, it.token.text, it.start)
    } ?: highlightedSentence(hint.line, hint.form)
}

// Keep the original line and review alive. Changing the page, the selected
// occurrence or the review discards all late replies from the prior selection.
@Composable internal fun loadLookup(lookup: SentenceLookup, tools: ReviewTools, answer: String) {
    LaunchedEffect(lookup, tools, answer) {
        val (token, hint, start) = lookup.word
        val lang = lookup.lang
        val target = token.text.equals(hint.form, ignoreCase = true) &&
            start == hint.line.indexOf(hint.form, ignoreCase = true)
        if (target && answer.isNotBlank()) lookup.gloss = answer
        val engine = withContext(Dispatchers.IO) { runCatching { tools.senseEngine() }.getOrNull() }
        val card = withContext(Dispatchers.IO) {
            runCatching { engine?.wordCard(lang, token.text, token.lemma) }.getOrNull()
        }
        lookup.head = card?.lemma?.takeIf { it.isNotBlank() } ?: lookup.head
        if (lookup.gloss != null) return@LaunchedEffect
        lookup.gloss = withContext(Dispatchers.IO) {
            val meanings = card?.meanings.orEmpty()
            tools.contextualMeaning(lang, hint, token.text, start, meanings).orEmpty()
        }
    }
}

// Follow Keys' strip. Preserve the accent and the original text offsets
// for the aligned gloss, tapping, selection and line wrapping.
private fun AnnotatedString.withStatuses(words: List<SentenceWord>): AnnotatedString {
    val focus = spanStyles.firstOrNull()
    return buildAnnotatedString {
        append(this@withStatuses)
        for ((token, _, start) in words) {
            val end = start + token.text.length
            when (token.status) {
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
    val words by produceState(emptyList<SentenceWord>(), tokens) { value = tokens.await() }
    val lookup = actions.lookup?.takeIf { it.word.hint.line == hint.line }
    // Use the same lemma-aware result for the sentence and both buttons,
    // including changes synced while the lookup is open.
    LaunchedEffect(words, lookup) {
        if (lookup == null) return@LaunchedEffect
        words.firstOrNull { it.start == lookup.word.start && it.token.text == lookup.word.token.text }
            ?.let { lookup.status = it.token.status }
    }
    val sentence = remember(hint, lookup, words, Palette.accent) { actions.sentence(hint).withStatuses(words) }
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
        customActions = words.map { item ->
            val label = when (item.token.status) {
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
        fontSize = size, lineHeight = 23.sp)
}

@Composable internal fun LookupActions(
    lookup: SentenceLookup, actions: SentenceActions, modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    var saving by remember(lookup) { mutableStateOf<WordStatus?>(null) }
    var failed by remember(lookup) { mutableStateOf(false) }
    fun save(target: WordStatus) {
        if (saving != null || lookup.status == target) return
        saving = target
        failed = false
        val (token, hint) = lookup.word
        val result = Words.saveSelection(lookup.lang, token.text, hint.line, target, actions.tools.senseEngine)
        scope.launch {
            if (result.await()) lookup.status = target else failed = true
            saving = null
        }
    }
    Column(modifier.widthIn(max = 356.dp).fillMaxWidth().testTag("sentence-word"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (failed) Text("Couldn’t save this word.", color = Palette.label)
        if (lookup.lang != "en") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun choice(target: WordStatus, label: String, symbol: String) {
                val active = lookup.status == target
                val enabled = saving == null && !active
                Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (active) Palette.accent else Palette.raised)
                    .semantics { selected = active; contentDescription = label }
                    .clickable(enabled = enabled, role = Role.Button) { save(target) },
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
