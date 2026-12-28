package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/** The last lock example has its own help, independent of grades. */
@Composable fun LetterHelp() {
    val example by LockLetters.current.collectAsState()
    val e = example ?: return
    val ctx = LocalContext.current
    val family = remember(e.style) { FontFamily(Font(e.style.font)) }
    var open by remember(e) { mutableStateOf(false) }
    val shape = RoundedCornerShape(Look.radius)
    androidx.compose.foundation.layout.Box(
        Modifier.padding(start = 8.dp).size(Look.field).clip(shape).background(Palette.cell)
            .clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = "Lock screen letter ${e.letter}" }
            .testTag("letter-help"),
        contentAlignment = Alignment.Center,
    ) {
        val ink = e.focusInk?.let { Color(it) } ?: Palette.label
        Text(e.letter, fontFamily = family, color = ink, fontSize = 24.sp)
    }
    if (open) Dialog(onDismissRequest = { open = false }) {
        Column(
            Modifier.clip(shape).background(Palette.raised).verticalScroll(rememberScrollState())
                .padding(horizontal = 30.dp, vertical = 22.dp).testTag("letter-example"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (e.parts.isNotEmpty()) {
                CompoundHelp(e, family) {
                    Speaker.say(ctx, if (e.lang == "ja") e.reading.ifBlank { e.word } else e.word, e.lang)
                }
                return@Column
            }
            val accent = Color(requireNotNull(e.style.accent))
            Text(e.letter, fontFamily = family, color = accent, fontSize = 60.sp)
            if (e.sound.isNotBlank()) Text(e.sound, color = Palette.label, fontSize = 18.sp)
            // Keep the example a single run, including Arabic joins and vowel marks.
            val word = buildAnnotatedString {
                append(e.word)
                val start = e.word.indexOf(e.highlight)
                if (start >= 0) addStyle(SpanStyle(color = accent), start, start + e.highlight.length)
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(word, fontFamily = family, color = Palette.fg, fontSize = 34.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                IconAction(LauncherIcons.Listen, "Hear word", tint = Palette.accent) {
                    Speaker.say(ctx, e.word, e.lang)
                }
            }
            if (e.reading.isNotBlank()) {
                val pronunciation = buildAnnotatedString {
                    append(e.reading)
                    val range = e.readingHighlight
                    if (!range.isEmpty()) addStyle(SpanStyle(color = accent), range.first, range.last + 1)
                }
                Text(pronunciation, color = Palette.label, fontSize = 18.sp)
            }
            if (e.meaning.isNotBlank()) Text(e.meaning, color = Palette.dim, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable private fun CompoundHelp(e: LockLetter, family: FontFamily, listen: () -> Unit) {
    val word = buildAnnotatedString {
        for (part in e.parts) {
            val start = length
            append(part.glyph)
            addStyle(SpanStyle(color = Color(part.ink)), start, length)
        }
        append(e.trailingKana)
    }
    Column(Modifier.widthIn(max = 256.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(word, fontFamily = family, color = Palette.fg, fontSize = (224 / e.word.length).coerceIn(22, 52).sp,
            textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.meaning, fontSize = 19.sp, color = Palette.fg, modifier = Modifier.weight(1f, fill = false))
            IconAction(LauncherIcons.Listen, "Hear word", tint = Palette.label, onClick = listen)
        }
        val details = e.parts.filter { it.reading.isNotEmpty() || it.gloss.isNotEmpty() }
        if (details.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Palette.cell)
        for (part in details) {
            val ink = Color(part.ink)
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(part.glyph, fontFamily = family, fontSize = 28.sp, color = ink, modifier = Modifier.width((part.glyph.length * 32 + 10).coerceAtMost(106).dp))
                Text(part.reading, fontSize = 17.sp, color = ink, modifier = Modifier.weight(1f))
                Text(part.gloss, fontSize = 16.sp, color = Palette.label,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1.65f))
            }
        }
    }
}
