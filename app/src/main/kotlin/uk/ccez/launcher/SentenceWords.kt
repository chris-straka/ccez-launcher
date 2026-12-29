package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.Card
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.StripWord
import uk.ccez.keys.core.WordStatus

internal data class SentenceWord(val token: StripWord, val hint: ReviewHint, val start: Int)
internal data class SentenceLookup(
    val word: SentenceWord, val status: WordStatus, val card: Card?, val needsDictionary: Boolean,
)

internal class SentenceActions(
    val lang: String, val tools: ReviewTools, val say: (String, String) -> Unit,
    private val show: (SentenceLookup) -> Unit,
) {
    // The tokens survive closing the dialog. Read the current list and
    // installed dictionary together before showing a fresh lookup.
    suspend fun select(word: SentenceWord) {
        val token = word.token
        val lookup = withContext(Dispatchers.IO) {
            runCatching {
                val engine = tools.senseEngine()
                val status = engine.wordStatus(lang, token.text)
                val card = engine.wordCard(lang, token.text, token.lemma)
                val missing = card == null && !engine.dictionaryReady(lang) && engine === Words.engineOrNull()
                SentenceLookup(word, status, card, missing)
            }.getOrElse { SentenceLookup(word, token.status, null, false) }
        }
        show(lookup)
    }
}

// TextLayoutResult returns an insertion point. On the right half of the last
// letter that can be the space after the word. Use the glyph under the finger.
private fun TextLayoutResult.glyph(point: Offset): Int? {
    val at = getOffsetForPosition(point)
    fun hit(i: Int) = i in layoutInput.text.indices && getBoundingBox(i).contains(point)
    return when {
        hit(at) -> at
        hit(at - 1) -> at - 1
        else -> null
    }
}

/** Only observe the position. Compose arbitrates taps, scrolling and long-press
 * selection. Keep the entire sentence in one Text for wrapping and selection. */
@Composable internal fun SelectableSentence(
    hint: ReviewHint, actions: SentenceActions,
    content: @Composable (Modifier, (TextLayoutResult) -> Unit) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val tokens = remember(hint, actions.lang, actions.tools) {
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
            if (match == null) actions.say(hint.line, actions.lang) else actions.select(match)
        }
    }.semantics {
        customActions = words.map { item ->
            CustomAccessibilityAction("Look up ${item.token.text}") { scope.launch { actions.select(item) }; true }
        }
    }
    SelectionContainer { content(taps) { layout = it } }
}

@Composable internal fun SentenceWordDialog(
    selected: SentenceLookup, actions: SentenceActions, meaning: String, dismiss: () -> Unit, chat: (WordTopic) -> Unit,
) {
    val (token, hint, start) = selected.word
    val lang = actions.lang
    val here = meaning.takeIf {
        token.text.equals(hint.form, ignoreCase = true) && hint.line.indexOf(hint.form, ignoreCase = true) == start
    }.orEmpty()
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val scope = rememberCoroutineScope()
        var status by remember(selected) { mutableStateOf(selected.status) }
        var saving by remember(selected) { mutableStateOf(false) }
        var failed by remember(selected) { mutableStateOf(false) }
        var loading by remember(selected) { mutableStateOf(selected.needsDictionary) }
        var card by remember(selected) { mutableStateOf(selected.card) }
        if (loading) LaunchedEffect(selected) {
            card = withContext(Dispatchers.IO) {
                runCatching {
                    Dictionaries.ensure(App.instance, lang)
                    actions.tools.senseEngine().wordCard(lang, token.text, token.lemma)
                }.getOrNull()
            }
            loading = false
        }
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(16.dp)
            .clip(RoundedCornerShape(26.dp)).background(Palette.raised).testTag("sentence-word")) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, top = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(token.text, color = Palette.fg, fontSize = 28.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).testTag("lookup-word"))
                IconAction(LauncherIcons.Speaker, "Hear word", tint = Palette.accent) { actions.say(token.text, lang) }
                IconAction(LauncherIcons.Close, "Close lookup", tint = Palette.label, onClick = dismiss)
            }
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val info = listOf(card?.lemma.orEmpty().ifBlank { token.lemma }.takeUnless { it == token.text }.orEmpty(),
                    card?.reading.orEmpty(), card?.pos.orEmpty().joinToString(", ")).filter { it.isNotBlank() }
                if (info.isNotEmpty()) Text(info.joinToString(" · "), color = Palette.label, fontSize = 15.sp)
                if (here.isNotBlank()) Text(here, color = Palette.accent, fontSize = 19.sp)
                val definitions = card?.meanings.orEmpty().filterNot { it == here }
                if (here.isEmpty() && definitions.isEmpty()) {
                    Text(if (loading) "Looking up…" else "No dictionary entry", color = Palette.label)
                }
                for (definition in definitions) Text(definition, color = Palette.fg, fontSize = 17.sp, lineHeight = 23.sp)
                card?.credit?.takeIf { it.isNotBlank() }?.let { Text(it, color = Palette.dim, fontSize = 12.sp) }
                Hairline()
                Text(highlightedSentence(hint.line, token.text, start), color = Palette.fg, fontSize = 17.sp, lineHeight = 23.sp)
                if (hint.translation.isNotBlank()) Text(hint.translation, color = Palette.label, fontSize = 16.sp)
            }
            if (failed) Text("Couldn’t add this word to Learning.", color = Palette.label,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 12.dp))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val canLearn = lang != "en"
                if (canLearn) {
                    val learned = status == WordStatus.LEARNING
                    val label = when {
                        saving -> "Adding…"
                        learned -> "In Learning"
                        status == WordStatus.KNOWN -> "Return to learning"
                        else -> "Add to Learning"
                    }
                    SenseButton(label, if (learned) LauncherIcons.Check else LauncherIcons.Add,
                        Modifier.weight(1f), primary = !learned, enabled = !learned && !saving) {
                        saving = true
                        failed = false
                        val result = Words.learnSelection(lang, token.text, hint.line, actions.tools.senseEngine)
                        scope.launch {
                            if (result.await()) status = WordStatus.LEARNING else failed = true
                            saving = false
                        }
                    }
                }
                SenseButton("Chat", LauncherIcons.Chat, if (canLearn) Modifier else Modifier.fillMaxWidth(), !canLearn, true) {
                    val head = card?.lemma.orEmpty().ifBlank { token.lemma }.ifBlank { token.text }
                    val word = ScreenWord(lang, head, token.text, here, emptyList())
                    chat(WordTopic(word, token.ruby, here, hint))
                }
            }
        }
    }
}
