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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord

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
        if (!tools.connected) return@LaunchedEffect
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

@Composable internal fun ReviewMenu(
    w: ScreenWord, tools: ReviewTools, illustration: Illustration, meaning: String, corrected: Boolean,
    known: Boolean, thisMeaningOnly: Boolean, onToggleKnown: () -> Unit, modifier: Modifier,
    examples: Examples?, suggestPicture: Boolean,
    sense: HomeSense?, onCardsSaved: (List<HomeSense>) -> Unit, onChat: () -> Unit, onEdit: (String?) -> Unit,
) {
    var expanded by remember(w) { mutableStateOf(false) }
    var editing by remember(w.lang, w.word) { mutableStateOf(false) }
    // Count the same saved set the editor opens, including meanings it can restore.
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
                text = {
                    Column {
                        Text(if (known) "Return to learning" else "Mark known", color = Palette.fg)
                        if (!known && (cards?.size ?: 0) > 1) {
                            Text(if (thisMeaningOnly) "This meaning" else "Whole word",
                                color = Palette.label, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_word_brain), null, Modifier.size(21.dp),
                        tint = if (known) Palette.accent else Color(0xFFFFAEC1))
                },
                onClick = { expanded = false; onToggleKnown() },
            )
            DropdownMenuItem(
                text = {
                    Text(when (val count = cards?.size) {
                        null -> "Loading cards…"
                        0 -> "Edit translation"
                        1 -> "Edit card"
                        else -> "Edit $count cards"
                    }, color = Palette.fg)
                },
                enabled = cards != null,
                leadingIcon = { Icon(LauncherIcons.Sketchpad, null, Modifier.size(20.dp), tint = Palette.accent) },
                onClick = { expanded = false; editing = true },
            )
            DropdownMenuItem(
                text = { Text("Chat", color = Palette.fg) },
                leadingIcon = { Icon(LauncherIcons.Chat, null, Modifier.size(20.dp), tint = Color(0xFFC5ACFF)) },
                onClick = { expanded = false; onChat() },
            )
            // Keep an explicit request available even on a brand new card.
            val page = examples?.current
            val manual = if (examples == null) illustration.hint.hasExample && !illustration.hint.making
                else !suggestPicture && examples.ready && page?.cache?.picture == null
            if (tools.connected && w.lang != "en" && manual) {
                DropdownMenuItem(
                    text = { Text(if (page == null) "New illustrated example" else "Make a picture", color = Palette.fg) },
                    leadingIcon = { Icon(LauncherIcons.Picture, null, Modifier.size(20.dp), tint = Palette.accent) },
                    enabled = !illustration.busy && page?.pending != true && examples?.pager?.isScrollInProgress != true,
                    onClick = {
                        expanded = false
                        if (page != null) page.make() else illustration.make(meaning)
                    },
                )
            }
        }
    }
    if (editing) TranslationEditor(w, sense, checkNotNull(cards), tools, meaning, illustration.hint, corrected,
        dismiss = { editing = false }, onEdit = onEdit, saved = onCardsSaved)
}

@Composable internal fun ReviewPicture(picture: Bitmap) {
    Image(picture.asImageBitmap(), "Word picture", contentScale = ContentScale.Fit,
        modifier = Modifier.padding(vertical = 12.dp).heightIn(max = 190.dp).clip(RoundedCornerShape(12.dp)))
}

internal fun highlightedSentence(line: String, form: String) = buildAnnotatedString {
    append(line)
    val start = line.indexOf(form, ignoreCase = true)
    if (start >= 0 && form.isNotEmpty()) {
        addStyle(SpanStyle(color = Palette.accent, fontWeight = FontWeight.SemiBold), start, start + form.length)
    }
}

@Composable internal fun PictureButton(
    label: String, pending: Boolean, enabled: Boolean = true, onClick: () -> Unit,
) {
    val color = if (pending) Palette.label else Palette.accent
    TextButton(onClick = onClick, enabled = enabled && !pending) {
        Icon(LauncherIcons.Picture, null, Modifier.size(18.dp), tint = color)
        Text(if (pending) "Making a picture…" else label, color = color,
            modifier = Modifier.padding(start = 6.dp), fontSize = 14.sp)
    }
}

internal val ReviewHint.hasExample get() = line.isNotBlank() || translation.isNotBlank() || hook.isNotBlank()

@Composable internal fun PictureExample(
    hint: ReviewHint, taps: ReviewTaps, visible: Boolean, speak: (String) -> Unit,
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
            val example = highlightedSentence(hint.line, hint.form)
            @Composable fun sentence(modifier: Modifier) {
                Text(example, color = Palette.fg, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
                    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight())
            }
            if (visible) key(hint.line) {
                SelectionContainer {
                    sentence(Modifier.testTag("example-sentence").clickable(onClickLabel = "Hear sentence") { speak(hint.line) })
                }
            } else sentence(label)
        }
        if (hint.translation.isNotBlank()) Text(hint.translation,
            modifier = if (visible) Modifier.testTag("example-translation") else label,
            color = Palette.label, fontSize = 17.sp, lineHeight = 23.sp, textAlign = TextAlign.Center)
        if (hint.hook.isNotBlank()) Text(hint.hook, modifier = label, color = Palette.dim, fontSize = 14.sp,
            lineHeight = 19.sp, textAlign = TextAlign.Center)
    }
}
