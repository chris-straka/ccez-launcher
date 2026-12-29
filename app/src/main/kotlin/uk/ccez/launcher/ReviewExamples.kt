package uk.ccez.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord

internal class ExamplePage(val example: HomeExample, w: ScreenWord) {
    val cache = ReviewCache(null, ReviewHint(
        line = example.line, translation = example.translation, form = example.form.ifBlank { w.word },
    ), null)
    var id by mutableStateOf<Long?>(null)
    var shared = false
    var posting by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var request by mutableIntStateOf(0)
        private set
    val pending get() = posting || loading || (id != null && !failed && cache.picture == null)

    fun make() {
        if (pending || cache.picture != null) return
        posting = true
        request++
    }
}

internal class Examples(val pages: List<ExamplePage>, val pager: PagerState) {
    val current get() = pages[pager.currentPage]
    val hasPicture get() = pages.any { it.cache.picture != null }
    var ready by mutableStateOf(false)
}

/** One page index drives the image, answer, sentence, audio and chat.
 * Reopening can resume GETs. A page change can never enqueue paid work. */
@Composable internal fun rememberExamples(
    w: ScreenWord, sense: HomeSense, tools: ReviewTools, open: Boolean, initialPage: Int,
): Examples = key(w, sense, tools) {
    val pager = rememberPagerState(initialPage = initialPage) { sense.examples.size }
    val examples = remember { Examples(sense.examples.map { ExamplePage(it, w) }, pager) }
    LaunchedEffect(examples) {
        if (tools.connected) {
            val old = withContext(Dispatchers.IO) { tools.cached(w) }
            for (page in examples.pages) {
                val id = page.example.art?.toLong() ?: withContext(Dispatchers.IO) { tools.artId(w, sense.meaning, page.example) }
                val shared = page.example.picture?.toLong() ?: old?.takeIf { it.line == page.example.line }?.picture
                page.shared = id == null && shared != null
                page.id = id ?: shared
                page.cache.picture = withContext(Dispatchers.IO) {
                    page.id?.let { tools.cachedPicture(it, exact = !page.shared) }
                }
            }
        }
        examples.ready = true
    }
    for (page in examples.pages) {
        // A tap belongs to that sentence, even if the learner swipes or
        // hides the examples before the request finishes.
        LaunchedEffect(page, page.request) {
            if (page.request == 0) return@LaunchedEffect
            page.id = null
            page.shared = false
            page.failed = false
            try {
                page.id = withContext(Dispatchers.IO) { tools.makeExample(w, sense.meaning, page.example) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                page.failed = true
            } finally {
                page.posting = false
            }
        }
        LaunchedEffect(page, examples.ready, open, page.id, page.failed, page.posting) {
            val id = page.id ?: return@LaunchedEffect
            if (page.posting || !examples.ready || !open || page.failed || page.cache.picture != null) return@LaunchedEffect
            page.loading = true
            try {
                load@ for (attempt in 0 until 60) {
                    val image = withContext(Dispatchers.IO) { tools.picture(id, exact = !page.shared) }
                    if (image != null) {
                        page.cache.picture = image
                        return@LaunchedEffect
                    }
                    if (page.shared) break@load
                    delay(3_000)
                }
                page.failed = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                page.failed = true
            } finally {
                page.loading = false
            }
        }
    }
    examples
}

internal fun highlightedMeaning(meaning: String, focus: String?) = buildAnnotatedString {
    append(meaning)
    if (focus.isNullOrBlank()) return@buildAnnotatedString
    var start = 0
    for (term in meaning.split(", ")) {
        if (term == focus) {
            // A weight change can wrap a long gloss and move the word and grades.
            addStyle(SpanStyle(color = Palette.accent), start, start + term.length)
            break
        }
        start += term.length + 2
    }
}

@Composable internal fun ExamplePicture(examples: Examples, showExamples: Boolean, taps: ReviewTaps) {
    val pager = examples.pager
    val modifier = Modifier.fillMaxWidth().then(taps.inside).testTag("example-picture")
    // The sentence normally hosts the pager. A picture can still be swiped
    // when the sentence is hidden, using the same page and matching gloss.
    if (!showExamples) {
        HorizontalPager(state = pager, modifier = modifier) { i ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PagePicture(examples.pages[i])
            }
        }
        return
    }
    Box(modifier
        .scrollable(pager, Orientation.Horizontal, enabled = examples.pages.size > 1,
            reverseDirection = true, flingBehavior = PagerDefaults.flingBehavior(pager))
        .graphicsLayer {
            translationX = -size.width * pager.currentPageOffsetFraction
            alpha = (1f - 2 * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f)
        }, contentAlignment = Alignment.Center) {
        PagePicture(examples.current)
    }
}

@Composable private fun PagePicture(page: ExamplePage) {
    val picture = page.cache.picture
    if (picture != null) ReviewPicture(picture)
    else Box(Modifier.height(170.dp), contentAlignment = Alignment.Center) {
        Text(if (page.pending) "Making a picture…" else "No picture for this example", color = Palette.dim)
    }
}

@Composable internal fun ExamplePages(
    examples: Examples, taps: ReviewTaps, visible: Boolean, showSource: Boolean, actions: SentenceActions,
) {
    fun hint(page: ExamplePage) = page.cache.hint.let { if (showSource) it else it.copy(line = "") }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Hold the tallest page's space so a swipe never moves a grade target.
        if (!visible || examples.pages.size > 1) for (page in examples.pages) {
            PictureExample(hint(page), taps, false, actions)
        }
        if (visible) HorizontalPager(state = examples.pager,
            modifier = Modifier.fillMaxWidth().then(taps.inside).testTag("example-pages"),
            pageSpacing = 12.dp, verticalAlignment = Alignment.Top) { i ->
            PictureExample(hint(examples.pages[i]), taps, true, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ExampleControls(
    examples: Examples, taps: ReviewTaps, suggestPicture: Boolean,
) {
    val pager = examples.pager
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().then(taps.inside), horizontalAlignment = Alignment.CenterHorizontally) {
        val page = examples.current
        val multiple = pager.pageCount > 1
        val offerPicture = examples.ready && page.cache.picture == null &&
            (suggestPicture || page.posting || page.request > 0)
        if (multiple || offerPicture) Row(
            Modifier.widthIn(max = 340.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        ) {
            @Composable fun arrow(step: Int, label: String) {
                val to = pager.currentPage + step
                val enabled = to in examples.pages.indices
                Box(Modifier.size(48.dp).clip(CircleShape)
                    .testTag(if (step < 0) "example-previous" else "example-next")
                    .clickable(enabled = enabled, role = Role.Button, onClickLabel = label) {
                        scope.launch { pager.animateScrollToPage(to) }
                    }, contentAlignment = Alignment.Center) {
                    Text(if (step < 0) "‹" else "›", fontSize = 24.sp, color = if (enabled) Palette.accent else Palette.faint)
                }
            }
            // Keep the navigation targets clear of the paid action, including
            // on a second tap as a page changes or a picture finishes loading.
            if (multiple) arrow(-1, "Previous example")
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                if (multiple) Text("${pager.currentPage + 1} / ${pager.pageCount}", color = Palette.label, fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.CenterVertically).testTag("example-count"))
                if (offerPicture) PictureButton(
                    if (page.failed) "Retry picture" else "Make a picture",
                    pending = page.pending, enabled = !pager.isScrollInProgress, onClick = page::make,
                )
            }
            if (multiple) arrow(1, "Next example")
        }
    }
}
