package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/** The last lock example has its own help, independent of vocabulary and grades. */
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
        Text(e.letter, fontFamily = family, color = Palette.label, fontSize = 24.sp)
    }
    if (open) Dialog(onDismissRequest = { open = false }) {
        Column(
            Modifier.clip(shape).background(Palette.raised).verticalScroll(rememberScrollState())
                .padding(horizontal = 30.dp, vertical = 22.dp).testTag("letter-example"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(e.letter, fontFamily = family, color = Palette.accent, fontSize = 60.sp)
            Text(e.sound, color = Palette.label, fontSize = 18.sp)
            // Keep the example a single run, including Arabic joins and vowel marks.
            val word = buildAnnotatedString {
                append(e.word)
                val start = e.word.indexOf(e.highlight)
                if (start >= 0) addStyle(SpanStyle(color = Palette.accent), start, start + e.highlight.length)
            }
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(word, fontFamily = family, color = Palette.fg, fontSize = 34.sp)
                IconAction(LauncherIcons.Listen, "Hear word", tint = Palette.accent) {
                    // Read the chosen kana even if the kanji have another pronunciation.
                    Speaker.say(ctx, if (e.lang == "ja") e.reading else e.word, e.lang)
                }
            }
            Text(e.reading, color = Palette.label, fontSize = 18.sp)
            Text(e.meaning, color = Palette.dim, fontSize = 16.sp, textAlign = TextAlign.Center)
        }
    }
}
