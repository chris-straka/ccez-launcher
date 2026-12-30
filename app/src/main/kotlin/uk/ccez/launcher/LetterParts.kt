package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.ccez.keys.learn.HanBook
import uk.ccez.keys.learn.Piece
import uk.ccez.keys.learn.inspectSpelling
import uk.ccez.keys.learn.inspectWord

private val scripts = setOf("ko", "hi", "ar", "zh", "ja")

// Hit positions are offsets into the displayed text, including combining
// marks. Keys uses offsets into the normalized spelling for whole clusters.
internal fun letterAt(lang: String, word: String, offset: Int): Piece? {
    if (offset !in word.indices || lang !in scripts) return null
    val index = inspectSpelling(lang, word.take(offset + 1)).lastIndex
    val text = inspectSpelling(lang, word)
    val char = text.getOrNull(index) ?: return null
    return when (lang) {
        "hi", "ar" -> inspectWord(lang, text).firstOrNull { index in it.span }
        "ko" -> inspectWord(lang, char.toString()).firstOrNull()
        else -> inspectWord("zh", char.toString()).firstOrNull()
    }
}

internal class LetterActions(
    val lang: String, val word: String, val hear: () -> Unit, val copy: (() -> Unit)? = null,
    val select: (Int) -> Unit,
)

@Composable internal fun LetterTarget(
    text: String, actions: LetterActions?, start: Int = 0,
    content: @Composable (Modifier, (TextLayoutResult) -> Unit) -> Unit,
) {
    if (actions == null) {
        content(Modifier) {}
        return
    }
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var down by remember(text) { mutableStateOf<Offset?>(null) }
    val target = Modifier.pointerInput(text) {
        awaitEachGesture {
            down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
        }
    }.combinedClickable(
        onLongClick = actions.copy, onLongClickLabel = actions.copy?.let { "Copy word" },
        onClickLabel = "Inspect letter",
    ) {
        val index = down?.let { layout?.glyph(it) }?.plus(start)
        down = null
        if (index != null && letterAt(actions.lang, actions.word, index) != null) actions.select(index)
        else actions.hear()
    }
    content(target) { layout = it }
}

@Composable internal fun letterActions(
    revealed: Boolean, lang: String, word: String, say: (String, String) -> Unit,
    hear: () -> Unit, copy: (() -> Unit)? = null,
): LetterActions? {
    if (!revealed || lang !in scripts) return null
    var letter by remember(lang, word) { mutableStateOf<Int?>(null) }
    letter?.let { LetterDialog(lang, word, it, say) { letter = null } }
    return LetterActions(lang, word, hear, copy) { letter = it }
}

@Composable private fun LetterDialog(
    lang: String, word: String, offset: Int, say: (String, String) -> Unit, dismiss: () -> Unit,
) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Palette.bg).testTag("letter-dialog")
            .safeDrawingPadding().wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth()) {
            IconAction(LauncherIcons.Back, "Back to word", Modifier.padding(8.dp), onClick = dismiss)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp)) {
                Spelling(lang, word, offset, say)
            }
        }
    }
}

private val book = HanBook { App.instance.assets.open(it) }

@Composable internal fun Spelling(lang: String, word: String, offset: Int, say: (String, String) -> Unit) {
    var selected by remember(lang, word, offset) { mutableStateOf(offset) }
    val hear = { say(word, lang) }
    val actions = if (lang in scripts) LetterActions(lang, word, hear) { selected = it } else null
    Row(verticalAlignment = Alignment.CenterVertically) {
        LetterTarget(word, actions) { target, laidOut ->
            Text(word, color = Palette.fg, fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f, fill = false).then(target).testTag("lookup-word").semantics { heading() },
                onTextLayout = laidOut)
        }
        IconAction(LauncherIcons.Speaker, "Hear word", Modifier.padding(start = 6.dp), tint = Palette.accent, onClick = hear)
    }
    val unit = remember(lang, word, selected) { letterAt(lang, word, selected) } ?: return
    key(unit) {
        val piece by produceState(unit) {
            if (lang == "zh" || lang == "ja") {
                value = withContext(Dispatchers.IO) {
                    runCatching { book.lookup(unit.glyph.single()) }.getOrDefault(unit)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("letter-parts"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PieceRow(piece, lang, true, say)
            Hairline(Modifier.padding(vertical = 6.dp))
            for (part in piece.parts + piece.forms) PieceRow(part, lang, false, say)
        }
    }
}

@Composable private fun PieceRow(piece: Piece, lang: String, main: Boolean, say: (String, String) -> Unit) {
    // The Han tables provide Mandarin readings only.
    val reading = if (lang == "ja") "" else piece.reading
    val details = listOf(piece.note, piece.meaning).filter(String::isNotBlank).joinToString(" · ")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(piece.glyph, modifier = Modifier.widthIn(min = 62.dp), color = if (main) Palette.accent else Palette.fg,
            fontSize = if (main) 46.sp else 32.sp, lineHeight = if (main) 60.sp else 44.sp)
        Column(Modifier.weight(1f)) {
            if (reading.isNotEmpty()) Text(reading, color = Palette.fg, fontSize = 20.sp)
            if (details.isNotEmpty()) Text(details, color = Palette.label, fontSize = 15.sp, lineHeight = 21.sp)
        }
        if (lang != "ja") IconAction(LauncherIcons.Speaker, "Hear ${piece.glyph}", tint = Palette.accent) {
            say(piece.say, lang)
        }
    }
}
