package uk.ccez.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.util.Locale
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.ScreenWord

/** Freeze what the learner saw. A picture arriving later must not change the question. */
internal class WordTopic(w: ScreenWord, ruby: List<Ruby>, val meaning: String, hint: ReviewHint) {
    val heading = if (ruby.isEmpty()) w.shown else ruby.joinToString("") { it.text }
    val reading = if (ruby.none { it.rt.isNotBlank() }) "" else
        ruby.joinToString(if (w.lang == "zh") " " else "") { it.rt.ifBlank { it.text } }
    val hasExample = hint.line.isNotBlank()
    val context = buildString {
        val language = Locale.forLanguageTag(w.lang).getDisplayLanguage(Locale.ENGLISH).ifBlank { w.lang }
        append("Be a friendly language tutor. Give short, conversational explanations with natural examples.\n")
        append("$language flashcard · $heading")
        if (reading.isNotBlank()) append(" ($reading)")
        if (heading != w.word) append("\nHeadword · ${w.word}")
        if (meaning.isNotBlank()) append("\nThe card gives “$meaning” as the English meaning.")
        if (hint.line.isNotBlank()) {
            append("\nExample · ${hint.line}")
            if (hint.translation.isNotBlank()) append(" — ${hint.translation}")
        }
    }
}

@Composable internal fun WordChat(topic: WordTopic, dismiss: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val session = remember(topic) { AskSession(topic.context) }
    DisposableEffect(session) { onDispose { session.clear(ctx, "word chat closed") } }
    val turns by session.turns.collectAsState()
    var unavailable by remember(topic) { mutableStateOf(false) }
    fun send(question: String): Boolean {
        val accepted = session.send(ctx, question)
        if (!accepted) haptics.performHapticFeedback(HapticFeedbackType.Reject)
        unavailable = !accepted
        return accepted
    }

    var draftKey by remember(topic) { mutableStateOf(0) }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        // The dialog owns focus, including while the keyboard changes height.
        AskFeedback(turns)
        Column(Modifier.fillMaxSize().background(Palette.bg).testTag("word-chat")
            .safeDrawingPadding().wrapContentWidth().widthIn(max = 600.dp).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 5.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (topic.reading.isNotBlank()) Text(topic.reading, color = Palette.accent, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(topic.heading, color = Palette.fg, fontSize = 22.sp, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (topic.meaning.isNotBlank()) Text(topic.meaning, color = Palette.label, fontSize = 15.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconAction(LauncherIcons.Refresh, "Reset chat", tint = Palette.accent, onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    session.clear(ctx, "word chat reset")
                    unavailable = false
                    draftKey++
                })
                IconAction(LauncherIcons.Close, "Back to word", tint = Palette.label) {
                    haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    dismiss()
                }
            }
            Hairline()
            val scroll = rememberScrollState()
            LaunchedEffect(turns.size, turns.lastOrNull()?.text, unavailable) {
                if (turns.isEmpty() && !unavailable) scroll.scrollTo(0)
                else scroll.animateScrollTo(scroll.maxValue)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .padding(horizontal = 14.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (turns.isEmpty()) {
                    val starters = listOfNotNull(
                        if (topic.meaning.isBlank()) "What does this mean?" else "Is this translation right?",
                        if (topic.hasExample) "Is this example sentence correct?" else null,
                        if (topic.hasExample) "Walk me through the sentence." else "How would I use it?",
                        "What other meanings does it have?",
                        "Help me remember it.",
                        "Quiz me on this word.",
                    )
                    Column(Modifier.align(Alignment.End).padding(start = 20.dp),
                        horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (question in starters) {
                            val shape = RoundedCornerShape(18.dp)
                            Text(question, color = Color(0xFFC8DBFF), fontSize = 15.sp, lineHeight = 20.sp,
                                modifier = Modifier.clip(shape).background(Color(0xFF1B2535))
                                    .border(1.dp, Color(0xFF344864), shape)
                                    .clickable(role = Role.Button) { send(question) }
                                    .heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 14.dp))
                        }
                    }
                    if (unavailable) Reply {
                        Text("Can’t reach LLM. Check that it’s installed and up to date.", color = Palette.label)
                    }
                } else for (turn in turns) {
                    if (turn.user) {
                        Text(turn.text, fontSize = 16.sp, lineHeight = 22.sp, color = Color.White,
                            modifier = Modifier.align(Alignment.End).padding(start = 40.dp)
                                .background(Color(0xFF315A97), RoundedCornerShape(19.dp, 19.dp, 5.dp, 19.dp))
                                .padding(horizontal = 15.dp, vertical = 11.dp))
                    } else Reply { AskAnswer(turn, session::retry) }
                }
            }
            key(draftKey) {
                AskInput(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    sending = turns.any { !it.done }, emptyThread = turns.isEmpty(), placeholder = "Ask a question", send = ::send)
            }
        }
    }
}

@Composable private fun Reply(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom) {
        Canvas(Modifier.size(30.dp)) {
            val d = size.width
            val ink = Color(0xFF302152)
            drawCircle(Color(0xFFC5ACFF))
            for (x in listOf(.35f, .65f)) drawCircle(ink, .045f * d, Offset(d * x, d * .41f))
            drawArc(ink, 22f, 136f, false, Offset(.30f * d, .35f * d), Size(.40f * d, .35f * d),
                style = Stroke(width = d * .055f, cap = StrokeCap.Round))
        }
        Column(Modifier.background(Color(0xFF282A30), RoundedCornerShape(19.dp, 19.dp, 19.dp, 5.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { content() }
    }
}
