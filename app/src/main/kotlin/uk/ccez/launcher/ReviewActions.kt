package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.formStart
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord

@Composable internal fun rememberReviewTools(): ReviewTools {
    val app = App.instance
    val server = (app.settings.get("words.server") as String).trim().trimEnd('/')
    return remember(server) {
        ReviewTools(app.filesDir, app.cacheDir, server, selectionSaved = { WordSync.soon(app, 0) })
    }
}

/** Keep the current card warm across dismissals. No network call until reveal. */
internal class ReviewCache(edit: String?, initial: ReviewHint, image: Bitmap?) {
    var correction by mutableStateOf(edit)
    var hint by mutableStateOf(initial)
    var picture by mutableStateOf(image)
}

@Composable internal fun rememberReviewCache(w: ScreenWord, tools: ReviewTools) =
    key(w, tools) {
        produceState<ReviewCache?>(null) {
            value = withContext(Dispatchers.IO) {
                val edit = runCatching { tools.correction(w) }.getOrNull()
                val hint = if (tools.connected) tools.cached(w) ?: ReviewHint() else ReviewHint()
                ReviewCache(edit, hint, hint.picture?.let { tools.cachedPicture(it) })
            }
        }.value
    }

/** Older words can still have an illustration in progress in Words. */
@Composable internal fun refreshIllustration(w: ScreenWord, tools: ReviewTools, cache: ReviewCache) {
    if (!tools.connected) return
    LaunchedEffect(cache, cache.hint.picture) {
        val id = cache.hint.picture ?: return@LaunchedEffect
        if (cache.picture == null) {
            cache.picture = withContext(Dispatchers.IO) { runCatching { tools.picture(id) }.getOrNull() }
        }
    }
    LaunchedEffect(cache) {
        repeat(37) { attempt ->
            if (attempt > 0) delay(5_000)
            val current = withContext(Dispatchers.IO) { runCatching { tools.refresh(w) }.getOrNull() }
            if (current != null) {
                if (current.picture != cache.hint.picture) cache.picture = null
                cache.hint = current
            }
            if (!cache.hint.making) return@LaunchedEffect
        }
    }
}

@Composable internal fun ReviewMenu(
    w: ScreenWord, tools: ReviewTools, hint: ReviewHint, meaning: String, corrected: Boolean,
    known: Boolean, onToggleKnown: () -> Unit, modifier: Modifier,
    sense: HomeSense?, onCardsSaved: (List<HomeSense>) -> Unit, onChat: () -> Unit, onEdit: (String?) -> Unit,
) {
    var expanded by remember(w) { mutableStateOf(false) }
    var editing by remember(w.lang, w.word) { mutableStateOf(false) }
    // Include known meanings in the editor's overview.
    val cards by produceState<List<HomeSense>?>(null, w, sense, tools) {
        value = if (sense == null) emptyList() else withContext(Dispatchers.IO) {
            tools.senseEngine().homeSenses(w.lang, w.word).ifEmpty { listOf(sense) }
        }
    }
    Box {
        IconAction(LauncherIcons.Options, "More options", modifier = modifier, tint = Palette.label) { expanded = true }
        DropdownMenu(
            expanded = expanded, onDismissRequest = { expanded = false },
            containerColor = Color(0xFF242424), shape = RoundedCornerShape(18.dp),
        ) {
            DropdownMenuItem(
                text = { Text(if (known) "Return to learning" else "Mark known", color = Palette.fg) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_word_brain), null, Modifier.size(21.dp),
                        tint = if (known) Palette.accent else Color(0xFFFFAEC1))
                },
                onClick = { expanded = false; onToggleKnown() },
            )
            DropdownMenuItem(
                text = { Text(if (sense == null) "Edit translation" else "Edit card", color = Palette.fg) },
                enabled = cards != null,
                leadingIcon = { Icon(LauncherIcons.Sketchpad, null, Modifier.size(20.dp), tint = Palette.accent) },
                onClick = { expanded = false; editing = true },
            )
            DropdownMenuItem(
                text = { Text("Chat", color = Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Chat, null, Modifier.size(20.dp), tint = Color(0xFFC5ACFF)) },
                onClick = { expanded = false; onChat() },
            )
        }
    }
    if (editing) TranslationEditor(w, sense, checkNotNull(cards), tools, meaning, hint, corrected,
        dismiss = { editing = false }, onEdit = onEdit, saved = { editing = false; onCardsSaved(it) })
}

@Composable internal fun ReviewPicture(picture: Bitmap) {
    Image(picture.asImageBitmap(), "Word picture", contentScale = ContentScale.Fit,
        modifier = Modifier.padding(vertical = 12.dp).heightIn(max = 190.dp).clip(RoundedCornerShape(12.dp)))
}

internal fun highlightedSentence(line: String, form: String, start: Int = formStart(line, form)) = buildAnnotatedString {
    append(line)
    if (start >= 0 && form.isNotEmpty()) {
        // Changing weight on a tap can rewrap the sentence under the finger.
        addStyle(SpanStyle(color = Palette.accent), start, start + form.length)
    }
}

internal val ReviewHint.hasExample get() = line.isNotBlank() || translation.isNotBlank() || hook.isNotBlank()

@Composable internal fun PictureExample(
    hint: ReviewHint, taps: ReviewTaps, visible: Boolean, actions: SentenceActions,
) {
    if (!hint.hasExample) return
    // Measure the saved lines on both sides. A hidden answer has no text
    // semantics, selection handles, tap target or painted background.
    val label = if (visible) Modifier else Modifier.clearAndSetSemantics {}.drawWithContent {}
    Column(
        Modifier.fillMaxWidth().then(if (visible) taps.inside.testTag("picture-example") else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hint.line.isNotBlank()) {
            @Composable fun sentence(example: AnnotatedString, modifier: Modifier, onLayout: (TextLayoutResult) -> Unit = {}) {
                Text(example, color = Palette.fg, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
                    onTextLayout = onLayout,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight().then(modifier))
            }
            if (visible) key(hint.line) {
                SelectableSentence(hint, actions) { text, modifier, onLayout ->
                    sentence(text, modifier.testTag("example-sentence"), onLayout)
                }
            } else sentence(actions.sentence(hint), label)
        }
        val selected = actions.lookup?.takeIf { visible && it.word.hint.line == hint.line }
        if (hint.translation.isNotBlank() || hint.line.isNotBlank()) {
            // Keep the translation's space even if the tapped word has a shorter gloss.
            Box(contentAlignment = Alignment.TopCenter) {
                val showTranslation = visible && selected == null && hint.translation.isNotBlank()
                Text(hint.translation, minLines = if (hint.line.isBlank()) 1 else 2,
                    modifier = if (showTranslation) Modifier.testTag("example-translation")
                        else Modifier.clearAndSetSemantics {}.drawWithContent {},
                    color = Palette.label, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
                if (selected != null) LookupMeaning(selected, size = 17.sp)
            }
        }
        if (hint.hook.isNotBlank()) Text(hint.hook, modifier = label, color = Palette.dim, fontSize = 14.sp,
            lineHeight = 19.sp, textAlign = TextAlign.Center)
    }
}
