package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

@Composable internal fun rememberReviewTools(): ReviewTools {
    val app = App.instance
    val server = (app.settings.get("words.server") as String).trim().trimEnd('/')
    return remember(server) { ReviewTools(app.filesDir, app.cacheDir, server) }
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

internal class Illustration(private val cache: ReviewCache) {
    var hint: ReviewHint
        get() = cache.hint
        set(value) {
            if (cache.hint.picture != value.picture) cache.picture = null
            cache.hint = value
        }
    var notice by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var request by mutableIntStateOf(0)
        private set
    var meaning = ""
        private set

    fun make(text: String) {
        if (busy || hint.making) return
        busy = true
        meaning = text
        request++
    }
}

/** Poll only while word tools are open. The server owns the job and retains
 * the previous example until a replacement is ready. */
@Composable internal fun rememberIllustration(
    w: ScreenWord, tools: ReviewTools, cache: ReviewCache, local: Boolean,
): Illustration {
    val state = remember(cache) { Illustration(cache) }
    if (local) return state
    LaunchedEffect(state, cache.hint.picture) {
        val id = cache.hint.picture ?: return@LaunchedEffect
        if (cache.picture == null) {
            cache.picture = withContext(Dispatchers.IO) { runCatching { tools.picture(id) }.getOrNull() }
        }
    }
    LaunchedEffect(state, state.request) {
        if (!tools.connected) {
            if (state.request > 0) state.notice = "Set Words server in Settings"
            state.busy = false
            return@LaunchedEffect
        }
        if (state.request > 0) {
            state.notice = null
            val tomorrow = try {
                withContext(Dispatchers.IO) { tools.make(w, state.meaning) }
            } catch (e: ReviewHttpError) {
                state.notice = if (e.code == 404) "Sync this Learning word first" else "Couldn’t make a picture"
                state.busy = false
                return@LaunchedEffect
            } catch (e: java.io.IOException) {
                state.notice = "Can’t reach the Words server"
                state.busy = false
                return@LaunchedEffect
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                state.notice = "Couldn’t make a picture"
                state.busy = false
                return@LaunchedEffect
            }
            state.hint = state.hint.copy(making = true)
            state.busy = false
            if (tomorrow) {
                state.notice = "Daily picture limit reached. Queued for tomorrow."
                return@LaunchedEffect
            }
        }
        repeat(37) { attempt ->
            if (attempt > 0) delay(5_000)
            val current = withContext(Dispatchers.IO) { runCatching { tools.refresh(w) }.getOrNull() }
            if (current != null) state.hint = current
            if (!state.hint.making) return@LaunchedEffect
        }
    }
    return state
}

private enum class Editor { Translation, Suggestions }

@Composable internal fun ReviewMenu(
    w: ScreenWord, tools: ReviewTools, illustration: Illustration, meaning: String, corrected: Boolean,
    known: Boolean, onStatus: (WordStatus) -> Unit, modifier: Modifier,
    sense: HomeSense?, examples: Examples?, onCardsSaved: (List<HomeSense>) -> Unit, onChat: () -> Unit, onEdit: (String?) -> Unit,
) {
    var expanded by remember(w) { mutableStateOf(false) }
    var editor by remember(w.lang, w.word) { mutableStateOf<Editor?>(null) }
    val pending = illustration.busy || illustration.hint.making
    Box {
        IconAction(LauncherIcons.Options, "More options", modifier = modifier, tint = Palette.label) { expanded = true }
        DropdownMenu(
            expanded = expanded, onDismissRequest = { expanded = false },
            containerColor = Color(0xFF242424), shape = RoundedCornerShape(18.dp),
        ) {
            DropdownMenuItem(
                text = { Text(if (known) "Return to learning" else if (sense != null) "Mark word known" else "Mark known", color = Palette.fg) },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_word_brain), null, Modifier.size(21.dp),
                        tint = if (known) Palette.accent else Color(0xFFFFAEC1))
                },
                onClick = {
                    expanded = false
                    onStatus(if (known) WordStatus.LEARNING else WordStatus.KNOWN)
                },
            )
            DropdownMenuItem(
                text = { Text("Edit translation", color = Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Sketchpad, null, Modifier.size(20.dp), tint = Palette.accent) },
                onClick = { expanded = false; editor = Editor.Translation },
            )
            DropdownMenuItem(
                text = { Text("Chat", color = Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Chat, null, Modifier.size(20.dp), tint = Color(0xFFC5ACFF)) },
                onClick = { expanded = false; onChat() },
            )
            if (tools.connected) DropdownMenuItem(
                text = { Text("Suggest cards", color = Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Sparkle, null, Modifier.size(20.dp), tint = Color(0xFFFFD48E)) },
                onClick = { expanded = false; editor = Editor.Suggestions },
            )
            if (w.lang != "en" && examples != null && examples.missing > 0 && tools.connected) DropdownMenuItem(
                text = { Text(when {
                    !examples.ready -> "Loading pictures…"
                    examples.busy -> "Making pictures…"
                    examples.missing == 1 -> "Make a picture"
                    else -> "Make ${examples.missing} pictures"
                }, color = if (examples.busy) Palette.dim else Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Picture, null, Modifier.size(20.dp), tint = Color(0xFF8CE6BF)) },
                enabled = !examples.busy,
                onClick = { expanded = false; examples.make() },
            )
            if (w.lang != "en" && sense == null) DropdownMenuItem(
                text = {
                    Text(when {
                        pending -> "Making a picture…"
                        illustration.hint.picture != null -> "New picture"
                        else -> "Make a picture"
                    }, color = if (pending) Palette.dim else Palette.fg)
                },
                leadingIcon = { Icon(LauncherIcons.Picture, null, Modifier.size(20.dp), tint = Color(0xFF8CE6BF)) },
                enabled = !pending,
                onClick = { expanded = false; illustration.make(meaning) },
            )
        }
    }
    val active = editor ?: return
    if (active == Editor.Translation && sense == null) {
        TranslationEditor(w, tools, meaning, illustration.hint, corrected, { editor = null }, onEdit, onCardsSaved)
    } else {
        SenseEditor(w, sense, tools, meaning, illustration.hint, suggest = active == Editor.Suggestions,
            dismiss = { editor = null }, saved = onCardsSaved)
    }
}

@Composable private fun TranslationEditor(
    w: ScreenWord, tools: ReviewTools, initial: String, hint: ReviewHint, corrected: Boolean,
    dismiss: () -> Unit, onEdit: (String?) -> Unit, onCardsSaved: (List<HomeSense>) -> Unit,
) {
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    var examples by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var suggestion by remember { mutableStateOf<String?>(null) }
    var thinking by remember { mutableStateOf(true) }
    // A picture refresh or a change to the field mustn't start another request.
    LaunchedEffect(w.lang, w.word) {
        val result = withContext(Dispatchers.IO) { runCatching { tools.suggest(w, hint.line) }.getOrNull() }
        thinking = false
        if (!touched && !saving && !result.isNullOrBlank() && result != initial) suggestion = result
    }
    fun save(value: String?) {
        if (saving) return
        saving = true
        scope.launch {
            if (withContext(Dispatchers.IO) { runCatching { tools.edit(w, value) }.isSuccess }) {
                onEdit(value)
                dismiss()
            } else {
                failed = true
                saving = false
            }
        }
    }
    if (examples) {
        // Keep unsaved wording here, out of both storage and AI requests.
        SenseEditor(w, null, tools, field.text.trim(), hint, suggest = false,
            dismiss = { examples = false }, saved = onCardsSaved)
        return
    }
    Dialog(onDismissRequest = { if (!saving) dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp)
            .clip(RoundedCornerShape(28.dp)).background(Palette.raised).testTag("translation-editor")) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(w.shown, color = Palette.fg, fontSize = 24.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, modifier = Modifier.weight(1f))
                IconAction(LauncherIcons.Close, "Cancel", tint = Palette.label, onClick = if (saving) null else dismiss)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                TextField(
                    value = field, onValueChange = {
                        if (it.text != field.text) { touched = true; suggestion = null }
                        field = it
                    },
                    label = { Text("Translation") }, enabled = !saving, singleLine = true,
                    shape = RoundedCornerShape(14.dp), colors = translationFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("translation-field"),
                )
                LaunchedEffect(focus) { focus.requestFocus() }
                if (thinking && !touched && !saving) {
                    Box(Modifier.padding(top = 10.dp)) { AskWaiting() }
                }
                suggestion?.let { text ->
                    TextButton(onClick = {
                        field = TextFieldValue(text, TextRange(text.length))
                        suggestion = null
                    }, enabled = !saving) { Text("Use “$text”", color = Palette.accent) }
                }
                if (corrected) TextButton(onClick = { save(null) }, enabled = !saving) {
                    Text("Use automatic translation", color = Palette.accent)
                }
                if (failed) Text("Couldn’t save translation", color = Color(0xFFFFAEC1))
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = if (hint.line.isBlank()) "Add examples" else "Edit examples"
                SenseButton(label, null, Modifier.weight(1.3f), false, !saving) { examples = true }
                SenseButton("Save", null, Modifier.weight(1f), true, !saving && field.text.isNotBlank()) {
                    save(field.text.trim())
                }
            }
        }
    }
}

@Composable internal fun ReviewPicture(picture: Bitmap) {
    Image(picture.asImageBitmap(), "Word picture", contentScale = ContentScale.Fit,
        modifier = Modifier.padding(vertical = 12.dp).heightIn(max = 190.dp).clip(RoundedCornerShape(12.dp)))
}

internal fun highlightedSentence(line: String, form: String) = buildAnnotatedString {
    append(line)
    val start = line.indexOf(form)
    if (start >= 0 && form.isNotEmpty()) {
        addStyle(SpanStyle(color = Palette.accent, fontWeight = FontWeight.SemiBold), start, start + form.length)
    }
}

@Composable internal fun PictureExample(hint: ReviewHint, state: Illustration?, taps: ReviewTaps, speak: (String) -> Unit) {
    val message = state?.notice ?: if (state?.busy == true || hint.making) "Making a picture…" else null
    if (message != null) Text(message, color = Palette.accent, fontSize = 14.sp,
        modifier = Modifier.padding(top = 10.dp), textAlign = TextAlign.Center)
    if (hint.line.isBlank() && hint.translation.isBlank() && hint.hook.isBlank()) return
    Column(
        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Palette.cell).then(taps.inside).padding(12.dp).testTag("picture-example"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (hint.line.isNotBlank()) {
            val example = highlightedSentence(hint.line, hint.form)
            key(hint.line) {
                SelectionContainer {
                    Text(example, color = Palette.fg, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().testTag("example-sentence")
                            .clickable(onClickLabel = "Hear sentence") { speak(hint.line) }
                            .heightIn(min = 48.dp).wrapContentHeight())
                }
            }
        }
        if (hint.translation.isNotBlank()) Text(hint.translation, color = Palette.label, fontSize = 15.sp,
            lineHeight = 21.sp, textAlign = TextAlign.Center)
        if (hint.hook.isNotBlank()) Text(hint.hook, color = Palette.dim, fontSize = 14.sp,
            lineHeight = 19.sp, textAlign = TextAlign.Center)
    }
}
