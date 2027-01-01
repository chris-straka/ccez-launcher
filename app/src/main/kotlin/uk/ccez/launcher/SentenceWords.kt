package uk.ccez.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.GerundPhrase
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.StripWord
import uk.ccez.keys.core.WordStatus
import uk.ccez.keys.core.gerundGloss
import uk.ccez.words.client.OfflineAnswer
import uk.ccez.words.client.OfflineWords

/** A gerund keeps its verb's token, so the verb is what gets looked up and saved.
 * The phrase is what the sentence highlights, speaks and explains. */
internal data class SentenceWord(
    val token: StripWord, val hint: ReviewHint, val start: Int, val offset: Int = 0, val gerund: GerundPhrase? = null,
) {
    val shown get() = gerund?.text ?: token.text
    val shownStart get() = gerund?.start?.toInt() ?: start
    fun selection(lang: String) = SentenceSelection(lang, token.text, hint.line, start, hint.translation)
}

/** One slot per occurrence in the open review. A late lookup cannot undo an explicit save. */
internal class SelectionState {
    var reading by mutableStateOf<SentenceReading?>(null)
    var saving by mutableStateOf<WordStatus?>(null)
    var failed by mutableStateOf(false)
    var revision = 0
    var direct = false
    var awaiting by mutableStateOf<WordStatus?>(null)
    var canQueue by mutableStateOf(false)
    val status get() = awaiting ?: reading?.status ?: if (canQueue) WordStatus.NEW else null

    fun save(tools: ReviewTools, tap: SentenceSelection, target: WordStatus) {
        val shown = reading
        if (saving != null || status == null || status == target || !tools.connected) return
        val source = direct
        val turn = ++revision
        saving = target
        failed = false
        // Persist first, even when the learner immediately leaves the review.
        App.instance.scope.launch(Dispatchers.Main.immediate) {
            try {
                val edit = withContext(Dispatchers.IO) { tools.edits.enqueue(tap, target, shown, source) }
                awaiting = edit.target
                saving = null
                val result = withContext(Dispatchers.IO) { tools.deliver(edit) } ?: return@launch
                if (turn != revision || result.retryable) return@launch
                awaiting = null
                failed = result.changed || result.reading == null
                if (result.changed || result.reading != null) {
                    reading = result.reading
                    direct = false
                    canQueue = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (turn == revision) failed = true
            } finally {
                if (turn == revision) saving = null
            }
        }
    }
}

internal class SentenceLookup(val word: SentenceWord, val lang: String, val state: SelectionState) {
    var fallback by mutableStateOf<String?>(null)
    var provisional by mutableStateOf(false)
    var requested = false
    /** What "en" means here. Null until known, blank when it can't be. */
    var lead by mutableStateOf<String?>(null)
    val gloss: String? get() {
        val meaning = state.reading?.meaning ?: if (state.failed) "" else fallback
        if (word.gerund == null || meaning.isNullOrBlank()) return meaning
        return gerundGloss(lead ?: return null, meaning).ifEmpty { meaning }
    }
    val letter = letterAt(lang, word.token.text, word.offset)

    fun topic(): WordTopic {
        val head = state.reading?.word ?: word.token.text
        val meaning = if (state.reading == null && provisional) "" else gloss.orEmpty()
        val w = ScreenWord(lang, head, word.shown, meaning, emptyList())
        return WordTopic(w, if (word.gerund == null) word.token.ruby else emptyList(), meaning, word.hint)
    }
}

internal class SentenceActions(
    val lang: String, val tools: ReviewTools, val say: (String, String) -> Unit,
    val lookup: SentenceLookup?, val readings: Map<SentenceSelection, SelectionState>,
    val select: (SentenceWord) -> Unit,
) {
    fun sentence(hint: ReviewHint) = lookup?.word?.takeIf { it.hint.line == hint.line }?.let {
        highlightedSentence(hint.line, it.shown, it.shownStart)
    } ?: highlightedSentence(hint.line, hint.form)
}

private suspend fun ReviewTools.cachedReading(lang: String, answer: OfflineAnswer): SentenceReading? {
    if (!answer.confirmed) return null
    val status = withContext(Dispatchers.IO) {
        runCatching { senseEngine().wordStatus(lang, requireNotNull(answer.word)) }.getOrDefault(WordStatus.NEW)
    }
    return answer.asReading(status)
}

// Keep the original line and review alive. Changing the page, the selected
// occurrence or the review discards all late replies from the prior selection.
@Composable internal fun loadLookup(lookup: SentenceLookup, tools: ReviewTools, answer: String) {
    val version by WordSync.vocabularyChanges.collectAsState()
    val state = lookup.state
    val tap = lookup.word.selection(lookup.lang)
    val scope = rememberCoroutineScope()
    DisposableEffect(lookup, tools) {
        val observer = OfflineWords.observe(App.instance) {
            // A notification is never permission to start inference.
            if (state.direct || lookup.provisional) scope.launch {
                val turn = state.revision
                val query = runCatching { tap.query() }.getOrNull() ?: return@launch
                val local = OfflineWords.local(App.instance, query) ?: return@launch
                val reading = tools.cachedReading(tap.lang, local) ?: return@launch
                if (turn != state.revision || state.saving != null || state.awaiting != null) return@launch
                state.reading = reading
                state.direct = false
                lookup.provisional = false
            }
        }
        onDispose { observer.close() }
    }
    lookup.word.gerund?.let { phrase ->
        LaunchedEffect(lookup, tools) {
            val hint = lookup.word.hint
            val en = SentenceSelection(lookup.lang, phrase.en, hint.line, phrase.enStart.toInt(), hint.translation)
            lookup.lead = withContext(Dispatchers.IO) { tools.preview(en).reading?.meaning.orEmpty() }
        }
    }
    LaunchedEffect(lookup, tools, answer, version) {
        if (state.saving != null) return@LaunchedEffect
        val revision = state.revision
        val pending = withContext(Dispatchers.IO) { tools.edits.pending(tap) }
        if (revision != state.revision) return@LaunchedEffect
        state.awaiting = pending?.target
        if (pending != null) {
            state.reading = pending.shown
            state.canQueue = tools.connected
            state.direct = pending.direct
            lookup.fallback = if (pending.shown == null) "" else null
            return@LaunchedEffect
        }
        val (token, hint, start) = lookup.word
        val explicit = !lookup.requested
        lookup.requested = true
        val result = withContext(Dispatchers.IO) { tools.preview(tap) }
        if (revision != state.revision) return@LaunchedEffect
        if (result.reading != null) {
            if (explicit) state.failed = false
            state.reading = result.reading
            state.direct = false
            state.canQueue = false
            lookup.provisional = false
            return@LaunchedEffect
        }
        if (state.reading != null) return@LaunchedEffect
        val exact = token.text.equals(hint.form, ignoreCase = true) && answer.isNotBlank() &&
            start == hint.line.indexOf(hint.form, ignoreCase = true) &&
            start == hint.line.lastIndexOf(hint.form, ignoreCase = true)
        val query = runCatching { tap.query() }.getOrNull()
        if (!result.offline || query == null) {
            state.canQueue = false
            lookup.fallback = if (exact) answer else ""
            return@LaunchedEffect
        }
        val app = App.instance
        val cached = OfflineWords.local(app, query)
        val local = if (cached?.confirmed == true || !tools.connected || !explicit) cached
            else OfflineWords.resolve(app, query) ?: cached
        if (revision != state.revision) return@LaunchedEffect
        if (local?.confirmed == true) {
            val reading = tools.cachedReading(tap.lang, local)
            if (revision != state.revision) return@LaunchedEffect
            state.reading = reading
            state.direct = local.source == "direct"
            lookup.provisional = false
        } else {
            // A generic hint never supplies the saved headword, status or guard.
            lookup.provisional = !exact && local != null
            lookup.fallback = if (exact) answer else local?.meaning.orEmpty()
        }
        state.canQueue = tools.connected && !state.failed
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
            val engine = actions.tools.senseEngine()
            val parts = runCatching { engine.stripWords(actions.lang, hint.line) }.getOrDefault(emptyList())
            val gerunds = runCatching { engine.sentenceGerunds(actions.lang, hint.line) }.getOrDefault(emptyList())
            var start = 0
            parts.mapNotNull { token ->
                val i = start
                start += token.text.length
                if (token.word) SentenceWord(token, hint, i, gerund = gerunds.firstOrNull { it.verbStart.toInt() == i }) else null
            }
        }
    }
    // Accessibility can re-read its lambda before recomposition. Capture the same
    // immutable word list used to compute the matching statuses for this frame.
    val words = produceState(emptyList<SentenceWord>(), tokens) { value = tokens.await() }.value
    // Either half of "en entrant" opens the whole.
    fun List<SentenceWord>.whole(word: SentenceWord) = firstOrNull { it.gerund?.enStart?.toInt() == word.start } ?: word
    val lookup = actions.lookup?.takeIf { it.word.hint.line == hint.line }
    // A local token carries a spelling-level estimate. Don't propagate a saved
    // sense between repeated spellings, or let a refresh undo a verified answer.
    val counts = remember(words) { words.groupingBy { it.token.text.lowercase() }.eachCount() }
    val statuses = words.map { item ->
        actions.readings[item.selection(actions.lang)]?.status
            ?: if (counts[item.token.text.lowercase()] == 1) item.token.status else WordStatus.NEW
    }
    // Revealing or saving a word must not restyle the sentence. Keep status
    // in the controls and the individual TalkBack actions.
    val sentence = remember(hint, lookup, Palette.accent) { actions.sentence(hint) }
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
            else tokens.await().whole(match).let { actions.select(it.copy(offset = (index - it.start).coerceAtLeast(0))) }
        }
    }.semantics {
        customActions = words.mapIndexed { index, item ->
            val label = when (statuses[index]) {
                WordStatus.LEARNING -> ", Learning"
                WordStatus.KNOWN -> ", Known"
                WordStatus.NEW -> ""
            }
            CustomAccessibilityAction("Look up ${item.token.text}$label") { scope.launch { actions.select(words.whole(item)) }; true }
        }
    }
    SelectionContainer { content(sentence, taps) { layout = it } }
}

@Composable internal fun LookupToolbar(
    lookup: SentenceLookup, actions: SentenceActions, taps: ReviewTaps, dismiss: () -> Unit, chat: (WordTopic) -> Unit,
) {
    // The lookup's headword settles words with two readings ("porte").
    val head = lookup.state.reading?.word.orEmpty()
    val grammar by produceState(emptyList<String>(), lookup, head) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                actions.tools.senseEngine().sentenceGrammar(
                    lookup.lang, lookup.word.hint.line, lookup.word.start.toUInt(), head)
            }.getOrDefault(emptyList())
        }
    }
    Box(Modifier.then(taps.inside)) {
        ReviewToolbar(grammar, taps) {
            IconAction(LauncherIcons.Speaker, "Hear word", tint = Palette.accent) {
                actions.say(lookup.word.shown, lookup.lang)
            }
            IconAction(LauncherIcons.Chat, "Chat") { chat(lookup.topic()) }
            IconAction(LauncherIcons.Close, "Close lookup", tint = Palette.label, onClick = dismiss)
        }
    }
}

@Composable internal fun LookupMeaning(lookup: SentenceLookup, modifier: Modifier = Modifier, size: TextUnit = 18.sp) {
    val gloss = lookup.gloss
    Text(when (gloss) { null -> "…"; "" -> "Meaning unavailable"; else -> gloss },
        modifier = modifier.testTag("lookup-meaning"), color = if (gloss.isNullOrBlank()) Palette.label else Palette.accent,
        textAlign = TextAlign.Center,
        fontStyle = if (lookup.provisional && lookup.state.reading == null) FontStyle.Italic else FontStyle.Normal,
        fontSize = size, lineHeight = 23.sp)
}

@Composable internal fun LookupActions(
    lookup: SentenceLookup, actions: SentenceActions, modifier: Modifier,
) {
    val state = lookup.state
    Column(modifier.widthIn(max = 356.dp).fillMaxWidth().testTag("sentence-word"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.failed) Text("Couldn’t save this word.", color = Palette.label)
        if (lookup.lang != "en") {
            // Match the grade row's height so the sentence stays put.
            WordStatusChoices(state.status, state.saving, Palette.bg,
                modifier = Modifier.height(52.dp), gap = 24.dp) { target ->
                state.save(actions.tools, lookup.word.selection(lookup.lang), target)
            }
        }
    }
}
