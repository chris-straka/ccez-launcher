package uk.ccez.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.HomeCard
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.homeCardWithSenses
import uk.ccez.keys.core.homeReviewForm
import uk.ccez.keys.core.homeSenseAnswer
import uk.ccez.keys.core.WordStatus

/** Observe, never consume. The word and its actions mark their own touches
 * before the down event bubbles back to home. Other controls still get
 * their first tap, and scrolling an example isn't a dismissal. */
internal class ReviewTaps(val pictureOpacity: () -> Float = { 1f }) {
    var showing by mutableStateOf(false)
    var dismiss by mutableStateOf<(() -> Unit)?>(null)
    var pictureVisible by mutableStateOf(false)
    var restingArea = Rect.Zero
    var chatting = false
    private var hit = false
    var wordTouch = false
        private set

    val heading = Modifier.pointerInput(this) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            wordTouch = true
        }
    }

    val inside = Modifier.pointerInput(this) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            hit = true
        }
    }

    val watch = Modifier.pointerInput(this) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            wordTouch = false
            val close = dismiss ?: return@awaitEachGesture
            hit = false
            awaitPointerEvent(PointerEventPass.Main)
            if (hit) return@awaitEachGesture
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: break
                if (change.id != down.id || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                if (change.changedToUpIgnoreConsumed()) {
                    close()
                    break
                }
            }
        }
    }
}

private const val BACK_STEPS = 3
private class PreviousWord(val word: HomeCard, val answer: Deferred<Words.SavedGrade?>?)

private fun HomeCard.sameWord(other: HomeCard?) =
    other != null && face.lang == other.face.lang && face.word == other.face.word

private fun HomeCard.matches(other: HomeCard?) = sameWord(other) && sense?.id == other?.sense?.id

@Composable internal fun HomeWordLayer(taps: ReviewTaps, modifier: Modifier = Modifier, closeKey: Int = 0) {
    val app = App.instance
    val settings by app.settings.version.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var word by remember(settings, closeKey) { mutableStateOf<HomeCard?>(null) }
    val studyVersion by WordSync.studyChanges.collectAsState()
    var loadedVersion by remember { mutableStateOf(WordSync.studyChanges.value) }
    var skip by remember { mutableStateOf<HomeCard?>(null) }
    var saving by remember { mutableStateOf<Job?>(null) }
    var next by remember { mutableIntStateOf(0) }
    var history by remember(settings, closeKey) { mutableStateOf(emptyList<PreviousWord>()) }
    var steps by remember(settings, closeKey) { mutableIntStateOf(0) }

    // Keep the live word and its turn in place while browsing or hiding the card.
    fun forgetHistory() {
        steps = 0
        history = emptyList()
    }
    // A microphone permission prompt pauses Home. Keep the selected
    // card until the chat actually leaves the screen.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (!taps.chatting) forgetHistory() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        forgetHistory()
        word = null
    }

    LaunchedEffect(settings, lifecycle, next, closeKey, taps.showing) {
        saving?.join()
        saving = null
        if (app.settings.number("words.count") == 0 || app.settings.reviewLanguages().isEmpty()) {
            word = null
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            WordSync.maybe(app)
            // Reopening the same card is neither a skip nor another turn.
            if (!taps.showing || word != null) return@repeatOnLifecycle
            while (true) {
                val turn = Words.homeTurn
                loadedVersion = WordSync.studyChanges.value
                val pick = withContext(Dispatchers.IO) { Words.review(turn, skip) }
                word = pick
                // Wait for the first sync without cycling past an unfamiliar word.
                if (pick != null) {
                    Words.homeTurn++
                    break
                }
                delay(3_000)
            }
        }
    }

    // A download can finish after we drew a dictionary-only prompt. Rebind
    // that same card without taking another turn or replacing an open answer.
    LaunchedEffect(studyVersion, word, steps, taps.dismiss != null) {
        val live = word ?: return@LaunchedEffect
        if (steps != 0 || taps.dismiss != null || loadedVersion == studyVersion) return@LaunchedEffect
        val refreshed = withContext(Dispatchers.IO) {
            val face = live.face
            val rows = Words.engine(app).homeSenses(face.lang, face.word)
            homeCardWithSenses(face, live.sense?.id ?: 0uL, rows)
        }
        if (word === live && taps.dismiss == null && steps == 0) {
            loadedVersion = studyVersion
            word = refreshed
        }
    }

    Box(modifier.testTag("home-words"), contentAlignment = Alignment.Center) {
        if (taps.showing && steps < history.size && taps.dismiss == null) {
            IconAction(
                LauncherIcons.Back, "Previous word",
                Modifier.align(Alignment.TopStart).zIndex(1f).testTag("previous-word"),
                tint = Palette.dim,
            ) { if (steps < history.size) steps++ }
        }
        val index = history.size - steps
        val previous = history.getOrNull(index)
        val current = previous?.word ?: word ?: return@Box
        val w = current.face
        var original by remember(previous) { mutableStateOf<Words.SavedGrade?>(null) }
        var ready by remember(previous) { mutableStateOf(previous?.answer == null) }
        if (!ready) {
            LaunchedEffect(previous) {
                original = previous?.answer?.await()
                ready = true
            }
            return@Box
        }
        fun advance(grade: Grade? = null, status: WordStatus? = null, retire: Boolean = false) {
            if (history.getOrNull(history.size - steps) !== previous) return
            if (previous == null && word != current) return
            if (previous != null) {
                steps = 0
                // Swiping out or confirming the highlighted answer writes nothing.
                if (!retire && status == null && (grade == null || grade == original?.grade)) return
            }
            val answer = grade?.let { Words.grade(app, w, it, app.scope, original, current.sense?.id) }
            history = when {
                status != null -> emptyList()
                retire -> history.filterNot { it.word.sameWord(current) }
                previous != null -> history.toMutableList().apply { set(index, PreviousWord(current, answer)) }
                else -> history.takeLast(BACK_STEPS - 1).filterNot { it.word.matches(current) } + PreviousWord(current, answer)
            }
            // A skipped word may already have come around again.
            if (previous != null && word != null) {
                val affectsLive = if (status == null && !retire) current.matches(word) else current.sameWord(word)
                if (!affectsLive) return
            }
            word = null
            skip = current
            saving = answer
            next++
        }
        // A refresh can swap the live word without an empty frame. Rebind
        // every gesture and grade button to the word and visit on screen.
        key(settings, closeKey, current, previous) {
            var attempt by remember(w) { mutableIntStateOf(0) }
            val entry = rememberReviewEntry(w, attempt)
            val feedback = LocalHapticFeedback.current
            val view = rememberCoroutineScope()
            var pending by remember { mutableStateOf(false) }
            // The write survives leaving home. Only this visit may confirm
            // it and advance. A failed write leaves the same card available.
            fun changeStatus(status: WordStatus?) {
                if (pending) return
                pending = true
                val write = if (status != null) Words.setStatus(app, w.lang, w.word, status, app.scope)
                    else Words.retireMeaning(app, w, requireNotNull(current.sense).id, app.scope)
                saving = write
                view.launch {
                    val saved = write.await()
                    pending = false
                    if (saved) {
                        feedback.performHapticFeedback(HapticFeedbackType.Confirm)
                        advance(status = status, retire = status == null)
                    }
                }
            }
            // Keep the pending save alive if the card is hidden before it finishes.
            if (taps.showing) ReviewWord(
                w, entry, taps, onRetry = { attempt++ }, onSkip = { if (!pending) advance() }, closeKey = closeKey,
                onGrade = { if (!pending) advance(grade = it) }, previousGrade = original?.grade,
                onStatus = ::changeStatus,
                sense = current.sense,
                promptPage = current.promptPage?.toInt(),
                onMeaningKnown = if (current.otherMeanings) ({ changeStatus(null) }) else null,
                onCardsSaved = { rows ->
                    // Show the edited card immediately. Drop only stale visits to this headword.
                    history = history.filterNot { it.word.sameWord(current) }
                    steps = 0
                    word = homeCardWithSenses(w, current.sense?.id ?: 0uL, rows)
                },
                say = { text, lang -> Speaker.say(app, text, lang) },
            )
        }
    }
}

/** Like Keys, use one short physical click. Some phones suppress the
 * view's Confirm effect even when the vibrator is available. */
private fun gradeClick(): Boolean = runCatching {
    val app = App.instance
    val motor = if (Build.VERSION.SDK_INT >= 31) app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") app.getSystemService(Vibrator::class.java)
    if (motor == null || !motor.hasVibrator()) return false
    val click = when {
        Build.VERSION.SDK_INT >= 30 && motor.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK) ->
            VibrationEffect.startComposition().addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.8f).compose()
        Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        else -> VibrationEffect.createOneShot(16L, VibrationEffect.DEFAULT_AMPLITUDE)
    }
    motor.vibrate(click)
    true
}.getOrDefault(false)

@Composable internal fun ReviewWord(
    w: ScreenWord, entry: ReviewEntry, taps: ReviewTaps, onRetry: () -> Unit, onSkip: () -> Unit,
    onGrade: (Grade) -> Unit, onStatus: (WordStatus) -> Unit, say: (String, String) -> Unit,
    tools: ReviewTools = rememberReviewTools(), closeKey: Int = 0,
    previousGrade: Grade? = null,
    clickMotor: () -> Boolean = ::gradeClick,
    onMeaningKnown: (() -> Unit)? = null,
    sense: HomeSense? = null, onCardsSaved: (List<HomeSense>) -> Unit = {},
    promptPage: Int? = null,
) {
    var open by remember(w, closeKey) { mutableStateOf(false) }
    var showExamples by remember(w, sense, closeKey, open) { mutableStateOf(open) }
    val known = entry.card?.status == WordStatus.KNOWN
    val examples = sense?.let { rememberExamples(w, it, tools, open, promptPage ?: 0, known) }
    val prompt = if (promptPage != null) examples?.current?.cache?.hint else null
    val cache = examples?.current?.cache ?: rememberReviewCache(w, tools)
    var chat by remember(w, closeKey) { mutableStateOf<WordTopic?>(null) }
    val readings = remember(w, closeKey, tools) { mutableStateMapOf<SentenceSelection, SelectionState>() }
    var lookup by remember(w, closeKey, tools, open, showExamples, cache?.hint?.line) { mutableStateOf<SentenceLookup?>(null) }
    val selected = lookup
    val sentenceActions = SentenceActions(w.lang, tools, say, selected, readings) {
        val current = lookup?.word
        lookup = if (current?.start == it.start && current.offset == it.offset && current.hint == it.hint) null
            else SentenceLookup(it, w.lang, readings.getOrPut(it.selection(w.lang)) { SelectionState() })
    }
    if (open && cache != null && sense == null) refreshIllustration(w, tools, cache)
    val picture = if (open) cache?.picture else null
    // Choose once per reveal, after local data is ready. An empty dictionary
    // result can still fill in. Saving or clearing an edit takes effect now.
    val automatic = sense?.meaning ?: cache?.hint?.pictureMeaning?.takeIf { cache.picture != null }
        ?: entry.meaning.ifBlank { entry.card?.meanings?.firstOrNull().orEmpty() }
    val meaning = cache?.correction ?: if (open && cache != null && automatic.isNotBlank()) {
        remember(cache) { automatic }
    } else ""
    // Keep the complete list for the editor. A page answers just its own
    // question, including when the learner hides the example.
    val focus = examples?.current?.example?.focus
    val answerText = if (sense == null) meaning else remember(sense.meaning, focus) {
        homeSenseAnswer(sense.meaning, focus.orEmpty())
    }
    // Prepare the same heading before the reveal and keep it paired with
    // the frozen answer. Review identity and grading use the original word.
    val gloss = meaning.ifBlank { automatic }
    val form = remember(w, entry.card, gloss) { homeReviewForm(w, entry.card, gloss) }
    // On a sentence card the icons describe the word as it stands there.
    val grammar by produceState(emptyList<String>(), prompt?.line, prompt?.form, w, entry.card, form) {
        value = if (prompt == null) form.grammar else withContext(Dispatchers.IO) {
            runCatching { tools.senseEngine().promptGrammar(w.lang, prompt.line, prompt.form, w.word, form.grammar) }
                .getOrDefault(form.grammar)
        }
    }
    val displayed = if (w.shown == form.shown) w else w.copy(shown = form.shown)
    // Only a decoded picture takes over Home. Leaving the word for any
    // reason (including a grade or skip) releases the space again.
    if (open && (picture != null || examples?.hasPicture == true)) DisposableEffect(taps) {
        taps.pictureVisible = true
        onDispose { taps.pictureVisible = false }
    }
    val haptics = LocalHapticFeedback.current
    fun startChat(topic: WordTopic) {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        chat = topic
    }
    fun hear() {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        say(prompt?.line ?: entry.spoken(w), w.lang)
    }
    fun grade(answer: Grade) {
        if (!clickMotor()) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        onGrade(answer)
    }
    fun copy() {
        App.instance.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Word", w.word))
    }
    val markKnown = onMeaningKnown ?: { onStatus(WordStatus.KNOWN) }
    BackHandler(enabled = open) {
        open = false
        taps.showing = false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (chat == null) open = false }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        open = false
        chat = null
    }
    val inspect = letterActions(open, w.lang, displayed.shown, say, ::hear, ::copy)
    BackHandler(enabled = selected != null) { lookup = null }
    if (selected != null) loadLookup(selected, tools, answerText)
    chat?.let { topic ->
        DisposableEffect(taps) {
            taps.chatting = true
            onDispose { taps.chatting = false }
        }
        WordChat(topic) { chat = null }
    }
    if (open) DisposableEffect(taps, w, closeKey) {
        taps.dismiss = { open = false }
        onDispose { taps.dismiss = null }
    }
    // A picture borrows the clock and dock space. Keep the original
    // word area as the reference for both centering and type size.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = constraints.maxHeight
        val resting = taps.restingArea.takeIf {
            taps.pictureVisible && !it.isEmpty && it.width.roundToInt() == constraints.maxWidth && it.bottom <= viewport
        }
        val height = resting?.height?.roundToInt() ?: viewport
        val top = resting?.top?.roundToInt() ?: 0
        val compact = height < with(LocalDensity.current) { 226.dp.roundToPx() }
        val tight = height < with(LocalDensity.current) { 166.dp.roundToPx() }
        val scroll = rememberScrollState()
        val headingScroll = rememberScrollState()
        val exampleScroll = rememberScrollState()
        val hintScroll = rememberScrollState()
        LaunchedEffect(open) { if (!open) scroll.scrollTo(0) }
        // Don't turn a slightly moving grade tap into a drag on a page that fits.
        Layout(modifier = Modifier.fillMaxWidth().verticalScroll(scroll, enabled = scroll.maxValue > 0), content = {
            Column(
                Modifier.fillMaxWidth()
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction("Next word") { onSkip(); true })
                    }
                    .padding(horizontal = Look.margin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Keep the same space above the word before and after a tap.
                Box(Modifier.height(48.dp)) {
                    if (selected != null) {
                        LookupToolbar(selected, sentenceActions, taps, dismiss = { lookup = null }) {
                            lookup = null
                            startChat(it)
                        }
                    } else if (open && cache != null) ReviewToolbar(if (prompt == null) form.grammar else grammar, taps) {
                        val line = cache.hint.line
                        if (line.isNotBlank() && (prompt != null || showExamples)) {
                            IconAction(LauncherIcons.Speaker, "Hear sentence", taps.inside, Palette.accent) { say(line, w.lang) }
                        }
                        ReviewMenu(displayed, tools, cache.hint, meaning, cache.correction != null,
                            known = known,
                            onToggleKnown = { if (known) onStatus(WordStatus.LEARNING) else markKnown() },
                            modifier = taps.inside, sense = sense,
                            onCardsSaved = { rows ->
                                open = false
                                onCardsSaved(rows)
                            },
                            onChat = { startChat(WordTopic(displayed, entry.ruby, answerText, cache.hint)) },
                        ) { cache.correction = it }
                    }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(headingScroll, enabled = headingScroll.maxValue > 0),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        taps.inside.then(taps.heading).skipOnSwipe(w, onSkip).combinedClickable(
                            role = Role.Button, onClickLabel = when {
                                prompt != null -> if (open) "Hear sentence" else "Hear sentence and reveal meaning"
                                open -> "Hear word"
                                else -> "Hear word and reveal meaning"
                            },
                            onClick = {
                                hear()
                                open = true
                                if (entry.retry) onRetry()
                            },
                            onLongClickLabel = "Copy word", onLongClick = ::copy,
                        )
                            .testTag("word:${w.lang}:${w.word}")
                            .padding(vertical = if (compact) 2.dp else 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val oneLine = !w.showReadingOnHome && fitsOneLine(displayed.shown)
                        val size = when {
                            tight -> 34
                            compact -> 46
                            w.showReadingOnHome || oneLine -> 72
                            else -> 48
                        }
                        val answer = when {
                            !open || meaning.isBlank() -> Modifier.clearAndSetSemantics {}.drawWithContent {}
                            examples != null || cache?.hint?.hasExample == true ->
                                Modifier.testTag("review-meaning").clickable(
                                    role = Role.Button,
                                    onClickLabel = if (showExamples) "Hide examples" else "Show examples",
                                ) { showExamples = !showExamples }
                            else -> Modifier.testTag("review-meaning")
                        }
                        val glossText = highlightedMeaning(answerText,
                            if (showExamples || picture != null) focus else null)
                        if (prompt != null) {
                            SentencePrompt(prompt, open, compact, sentenceActions) {
                                val glossSize = if (compact) 16.sp else 18.sp
                                if (selected != null) LookupMeaning(selected, Modifier.padding(vertical = 6.dp), glossSize)
                                else Text(glossText, color = Palette.accent, fontSize = glossSize, lineHeight = 23.sp,
                                    textAlign = TextAlign.Center, modifier = answer.padding(vertical = 6.dp))
                            }
                        } else {
                            if (w.showReadingOnHome && entry.ruby.isNotEmpty()) ReadingHead(entry.ruby, size, w.lang, inspect)
                            else ReviewHeading(displayed.shown, size, inspect, maxLines = if (oneLine) 1 else 2)
                            // A dictionary gloss can still arrive after the first tap.
                            val lines = if (compact || sense != null) 1 else 2
                            Text(glossText, color = Palette.label, fontSize = if (compact) 16.sp else 20.sp,
                                textAlign = TextAlign.Center, minLines = lines, maxLines = if (sense == null) lines else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().padding(top = if (compact) 2.dp else 8.dp).then(answer))
                        }
                    }
                    if (examples != null) {
                        ExamplePages(examples, taps, open && showExamples, showSource = prompt == null, sentenceActions)
                    } else if (tools.connected) {
                        // Older shared illustrations can arrive late and replace both lines.
                        Box(Modifier.fillMaxWidth().height(112.dp)
                            .verticalScroll(hintScroll, enabled = hintScroll.maxValue > 0)) {
                            cache?.hint?.let { hint ->
                                PictureExample(hint, taps, open && showExamples, sentenceActions)
                            }
                        }
                    }
                }
                val controls = Modifier.padding(top = if (compact) 4.dp else 20.dp)
                if (selected == null) {
                    // Recall first, then grade. A revisited word keeps its grade in view.
                    ReviewGrades({ grade(it) }, markKnown, Modifier.skipOnSwipe(w, onSkip).then(controls), previousGrade,
                        shown = open || previousGrade != null)
                } else {
                    LookupActions(selected, sentenceActions, taps.inside.then(controls))
                }
            }
            Box(Modifier.fillMaxWidth().padding(horizontal = Look.margin)
                .graphicsLayer { alpha = taps.pictureOpacity() }, contentAlignment = Alignment.BottomCenter) {
                if (open && taps.pictureVisible) {
                    if (examples != null) ExamplePicture(examples, showExamples, taps)
                    else if (picture != null) ReviewPicture(picture)
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Look.margin)
                    .verticalScroll(exampleScroll, enabled = exampleScroll.maxValue > 0),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (selected?.letter != null) {
                    Column(taps.inside) { LetterBreakdown(w.lang, selected.letter, say) }
                }
                if (open && entry.retry) {
                    Text("Retry dictionary download", color = Palette.accent,
                        modifier = taps.inside.clickable(onClick = onRetry).padding(vertical = 10.dp))
                }
                if (open && showExamples && examples != null) ExampleControls(examples, taps)
            }
        }) { children, limits ->
            val prompt = children[0].measure(limits.copy(maxHeight = height))
            val start = top + (height - prompt.height) / 2
            val end = start + prompt.height
            // Keep example navigation below the fixed grade row.
            val above = start >= 108.dp.roundToPx()
            val image = children[1].measure(if (above) limits.copy(maxHeight = start) else limits)
            val exampleTop = end + if (above) 0 else image.height
            val space = viewport - exampleTop
            val exampleHeight = if (space >= 72.dp.roundToPx()) space else viewport
            val example = children[2].measure(limits.copy(maxHeight = exampleHeight))
            layout(limits.maxWidth, maxOf(viewport, exampleTop + example.height)) {
                prompt.placeRelative(0, start)
                image.placeRelative(0, if (above) start - image.height else end)
                example.placeRelative(0, exampleTop)
            }
        }
    }
}

/** Only intercept once this is a skip. Consuming at touch slop loses
 * grade taps that move slightly, even when they end inside the button. */
private fun Modifier.skipOnSwipe(w: ScreenWord, onSkip: () -> Unit) = pointerInput(w) {
    val distance = 32.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var swiping = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (change.isConsumed) break
            val moved = change.position - down.position
            val across = abs(moved.x) >= distance && abs(moved.x) > abs(moved.y)
            if (!swiping && change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
            if (across) swiping = true
            if (swiping) change.consume()
            if (change.changedToUpIgnoreConsumed()) {
                if (swiping && across) onSkip()
                break
            }
        }
    }
}

@Composable private fun SentencePrompt(
    prompt: ReviewHint, open: Boolean, compact: Boolean, actions: SentenceActions, gloss: @Composable () -> Unit,
) {
    val center = remember(prompt.line, prompt.form, actions.lookup) { mutableStateOf<Float?>(null) }
    @Composable fun line(sentence: AnnotatedString, modifier: Modifier, onLayout: (TextLayoutResult) -> Unit = {}) {
        Text(
            sentence,
            modifier = modifier.fillMaxWidth().testTag("review-context"),
            autoSize = TextAutoSize.StepBased(16.sp, if (compact) 24.sp else 30.sp, 1.sp),
            lineHeight = 1.23.em, color = Palette.fg, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
            onTextLayout = { center.value = it.highlightCenter(); onLayout(it) },
        )
    }
    Layout(content = {
        Box {
            if (open) key(prompt.line) {
                SelectableSentence(prompt, actions) { text, modifier, onLayout -> line(text, modifier, onLayout) }
            } else line(actions.sentence(prompt), Modifier)
        }
        gloss()
    }) { children, limits ->
        val source = children[0].measure(limits)
        val label = children[1].measure(limits.copy(minWidth = 0))
        // Anchor the last line of the gloss just above the word. A second
        // line grows upward into the reserved space instead of moving the text.
        val room = maxOf(label.height, 46.sp.roundToPx() + 12.dp.roundToPx())
        layout(source.width, room + source.height) {
            val x = (center.value ?: (source.width / 2f)) - label.width / 2f
            // Text layout reports physical positions, including for RTL runs.
            label.place(x.roundToInt().coerceIn(0, source.width - label.width), room - label.height)
            source.place(0, room)
        }
    }
}

private fun TextLayoutResult.highlightCenter(): Float? {
    val match = layoutInput.text.spanStyles.firstOrNull { it.item.color == Palette.accent } ?: return null
    val line = getLineForOffset(match.start)
    val end = minOf(match.end, getLineEnd(line, visibleEnd = true))
    if (end <= match.start) return null
    return getPathForRange(match.start, end).getBounds().center.x
}

/** One big line, unless a phrase needs two. Two lines at full size could
 * break a long word in the middle. */
internal fun fitsOneLine(text: String) = text.length <= 16 || ' ' !in text

/** Keeps its space while hidden, so revealing it moves nothing. */
internal fun Modifier.visibleIf(shown: Boolean) = if (shown) this else clearAndSetSemantics {}.drawWithContent {}

@Composable internal fun ReviewHeading(text: String, maxSize: Int, inspect: LetterActions? = null, maxLines: Int = 2) {
    LetterTarget(text, inspect) { target, laidOut ->
        Text(
            text, autoSize = TextAutoSize.StepBased(21.sp, maxSize.sp, 2.sp), lineHeight = 1.2.em,
            color = Palette.fg, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis,
            modifier = target.testTag("review-spelling"), onTextLayout = laidOut,
        )
    }
}

@Composable internal fun ReviewGrades(
    onGrade: (Grade) -> Unit, onKnown: () -> Unit, modifier: Modifier = Modifier, previousGrade: Grade? = null,
    shown: Boolean = true,
) {
    Row(modifier.visibleIf(shown).widthIn(max = 356.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun Answer(label: String, icon: ImageVector, tint: Color, grade: Grade) {
            val markKnown = if (grade == Grade.EASY) onKnown else null
            val shape = RoundedCornerShape(16.dp)
            val highlight = if (previousGrade == grade) Modifier
                .background(tint.copy(alpha = 0.15f))
                .border(1.dp, tint.copy(alpha = 0.65f), shape)
                .semantics { selected = true }
            else Modifier.background(Palette.fg.copy(alpha = 0.09f))
            Row(
                Modifier.weight(1f).clip(shape).then(highlight)
                    .combinedClickable(
                        enabled = shown, role = Role.Button,
                        onClick = { onGrade(grade) },
                        onLongClick = markKnown, onLongClickLabel = if (markKnown != null) "Mark known" else null,
                    )
                    .heightIn(min = 52.dp).testTag("review-${label.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            ) {
                BoxWithConstraints {
                    if (maxWidth >= with(LocalDensity.current) { 50.sp.toDp() } + 30.dp) {
                        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                }
                Text(label, color = Palette.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Answer("Again", LauncherIcons.Refresh, Color(0xFFFFAEC1), Grade.AGAIN)
        Answer("Good", LauncherIcons.Check, Color(0xFF8CE6BF), Grade.GOOD)
        Answer("Easy", LauncherIcons.Easy, Color(0xFF98CFFF), Grade.EASY)
    }
}
