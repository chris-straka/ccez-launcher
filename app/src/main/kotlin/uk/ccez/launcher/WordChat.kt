package uk.ccez.launcher

import androidx.compose.foundation.background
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
    val context = buildString {
        val language = Locale.forLanguageTag(w.lang).getDisplayLanguage(Locale.ENGLISH).ifBlank { w.lang }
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
    val session = remember(topic) { AskSession(topic.context) }
    DisposableEffect(session) { onDispose { session.clear(ctx, "word chat closed") } }
    val turns by session.turns.collectAsState()
    var unavailable by remember(topic) { mutableStateOf(false) }
    fun send(question: String): Boolean {
        val accepted = session.send(ctx, question)
        unavailable = !accepted
        return accepted
    }

    Dialog(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().background(Palette.raised, RoundedCornerShape(22.dp)).testTag("word-chat")) {
            Row(Modifier.fillMaxWidth().padding(start = Look.inset, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (topic.reading.isNotBlank()) Text(topic.reading, color = Palette.accent, fontSize = 14.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(topic.heading, color = Palette.fg, fontSize = 24.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (topic.meaning.isNotBlank()) Text(topic.meaning, color = Palette.label, fontSize = 16.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                IconAction(LauncherIcons.Close, "Back to word", tint = Palette.label, onClick = dismiss)
            }
            Hairline()
            val body = Modifier.fillMaxWidth().weight(1f, fill = false)
            if (turns.isEmpty()) {
                Column(body.verticalScroll(rememberScrollState())) {
                    val check = if (topic.meaning.isBlank()) "What does this mean?" else "Is this translation right?"
                    for (question in listOf(check, "How would I use it?")) {
                        Text(question, color = Palette.accent, fontSize = Look.bodySize,
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { send(question) }
                                .heightIn(min = 48.dp).padding(horizontal = Look.inset, vertical = 14.dp))
                    }
                    if (unavailable) Text("Can’t reach LLM. Check that it’s installed and up to date.",
                        color = Palette.label, modifier = Modifier.padding(horizontal = Look.inset, vertical = 8.dp))
                }
            } else {
                AskMessages(turns, body, session::retry)
            }
            AskInput(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                sending = turns.any { !it.done }, emptyThread = turns.isEmpty(), send = ::send)
        }
    }
}
