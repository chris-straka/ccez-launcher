package uk.ccez.launcher

import android.Manifest
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

private val MicBlue = Color(0xFF98CFFF)
private val StopPink = Color(0xFFFFAEC1)

/** Keep unsent text on Home while the picture replaces the Ask field. */
internal class AskDraft {
    val text = mutableStateOf("")
    val dictated = mutableStateOf(false)
}

/** Only the text area can focus the IME. Ask submits its own final speech results. */
@Composable internal fun AskInput(
    modifier: Modifier = Modifier,
    homePresses: Int = 0,
    sending: Boolean = false,
    emptyThread: Boolean = true,
    tools: @Composable () -> Unit = {},
    draft: AskDraft = remember { AskDraft() },
    placeholder: String = "Ask",
    onFieldFocus: (Boolean) -> Unit = {},
    newMic: (Context, (VoiceState?) -> Unit, (String) -> Unit) -> AskMic = ::AskVoice,
    send: (String) -> Boolean,
) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    fun tap() = haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var text by draft.text
    var dictated by draft.dictated
    var voice by remember { mutableStateOf<VoiceState?>(null) }
    var requested by remember { mutableStateOf(false) }
    var granted by remember { mutableStateOf(false) }
    val sendVoice by rememberUpdatedState<(String) -> Boolean> { !sending && send(it) }
    val mic = remember(ctx, lifecycle) {
        newMic(ctx.applicationContext, { voice = it }, onFinal@{ result ->
            // Consume this capture before dispatch. Edits from the keyboard never take this path.
            val capture = voice ?: return@onFinal
            if (capture.problem != null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@onFinal
            voice = null
            val question = result.trim()
            if (question.isNotEmpty() && !sendVoice(question)) {
                text = question
                dictated = true
            }
        })
    }
    fun dismissKeyboard() {
        focus.clearFocus()
        keyboard?.hide()
    }
    fun cancel() {
        requested = false
        granted = false
        voice = null
        mic.close()
    }
    fun beginIfReady() {
        if (!granted || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        granted = false
        dismissKeyboard()
        try {
            mic.start()
        } catch (_: RuntimeException) {
            cancel()
            voice = VoiceState(false, problem = "error")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (requested) {
            requested = false
            granted = ok
            if (ok) beginIfReady() else voice = VoiceState(false, problem = "mic")
        }
    }
    DisposableEffect(lifecycle, homePresses, mic) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> beginIfReady()
                Lifecycle.Event.ON_PAUSE -> if (!requested) cancel()
                Lifecycle.Event.ON_STOP -> cancel()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            cancel()
        }
    }
    LaunchedEffect(emptyThread) { if (emptyThread) dismissKeyboard() }
    val live = voice
    val active = live != null && live.problem == null
    BackHandler(enabled = live != null) { cancel() }
    LaunchedEffect(live?.listening, live?.problem) {
        if (live == null) return@LaunchedEffect
        delay(when {
            live.problem != null -> 4_000L
            live.listening -> 65_000L
            else -> 30_000L
        })
        cancel()
    }
    fun submit() {
        val q = text.trim()
        if (q.isEmpty() || sending || active) return
        dismissKeyboard()
        if (send(q)) {
            text = ""
            dictated = false
        }
    }
    val shape = RoundedCornerShape(Look.radius)
    Row(modifier.testTag("ask-strip"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (live != null && (live.listening || live.heard.isNotBlank() || live.problem != null)) {
                Column(Modifier.fillMaxWidth().background(Palette.cell, shape).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (active && live.listening) VoiceMeter(live.levels)
                    val message = when (live.problem) {
                        "mic" -> "Allow microphone access in Launcher settings"
                        "none" -> "No speech heard"
                        "whisper" -> "Set up Whisper or an offline speech pack"
                        null -> live.heard
                        else -> "Couldn’t hear you. Try again."
                    }
                    if (live.problem != null) Text(message, color = Palette.fg, fontSize = Look.bodySize)
                    else if (message.isNotBlank()) LiveTranscript(message)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = Look.field).background(Palette.cell, shape),
                verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    IconAction(LauncherIcons.Close, "Cancel dictation") { tap(); cancel() }
                    Text(if (live.listening) "Listening…" else "Transcribing…", color = StopPink,
                        modifier = Modifier.weight(1f), fontSize = Look.bodySize, maxLines = 1)
                    if (live.listening) {
                        IconAction(LauncherIcons.Send, "Finish and send question", buttonDisc(StopPink), Palette.bg) {
                            tap()
                            mic.stopListening()
                        }
                    }
                } else {
                    if (dictated) IconAction(LauncherIcons.Close, "Discard draft") {
                        tap()
                        text = ""
                        dictated = false
                        dismissKeyboard()
                    }
                    PillField(
                        value = text,
                        onValueChange = {
                            text = it
                            if (it.isBlank()) dictated = false
                            if (voice != null) cancel()
                        },
                        placeholder = placeholder,
                        modifier = Modifier.weight(1f).testTag("llm-ask").onFocusChanged { onFieldFocus(it.isFocused) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submit() }),
                        maxLines = if (dictated) 3 else 1,
                    )
                    if (text.isBlank()) {
                        IconAction(LauncherIcons.Mic, "Dictate and send a question", tint = MicBlue) {
                            tap()
                            dismissKeyboard()
                            if (mic.allowed()) {
                                granted = true
                                beginIfReady()
                            } else if (!requested) {
                                requested = true
                                permission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    } else {
                        IconAction(LauncherIcons.Send, "Send question", buttonDisc(if (sending) Palette.dim else MicBlue),
                            Palette.bg, if (sending) null else ::submit)
                    }
                }
            }
        }
        if (!dictated && !active) tools()
    }
}

private fun buttonDisc(color: Color) =
    Modifier.size(48.dp).padding(5.dp).background(color, CircleShape)

/** Follow the newest lines without a scroll gesture competing with the drawer. */
@Composable private fun LiveTranscript(words: String) {
    val lineHeight = 24.sp
    val threeLines = with(LocalDensity.current) { (lineHeight * 3).toDp() }
    Text(words, color = Palette.fg, fontSize = 18.sp, lineHeight = lineHeight,
        modifier = Modifier.fillMaxWidth().heightIn(max = threeLines).clipToBounds()
            .wrapContentHeight(align = Alignment.Bottom, unbounded = true))
}

@Composable private fun VoiceMeter(levels: List<Float>) {
    Canvas(Modifier.fillMaxWidth().height(42.dp).testTag("voice-meter")) {
        // The first syllable appears in the middle and travels outwards.
        val radius = VoiceState.METER_BARS - 1
        val step = size.width / (radius * 2 + 1)
        val stroke = minOf(3.5.dp.toPx(), step * .65f)
        for (i in -radius..radius) {
            val level = levels.getOrNull(levels.lastIndex - kotlin.math.abs(i)) ?: 0f
            val x = center.x + step * i
            val h = level * (center.y - stroke / 2)
            drawLine(MicBlue, Offset(x, center.y - h), Offset(x, center.y + h), stroke, StrokeCap.Round)
        }
    }
}
