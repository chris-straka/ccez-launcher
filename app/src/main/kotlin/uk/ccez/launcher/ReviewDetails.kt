package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.rubySplit

/** Always annotate the spelling tapped on home. The dictionary head can
 * include a second spelling, or be the lemma of the selected form. */
internal fun reviewRuby(engine: Engine, lang: String, word: String, reading: String): List<Ruby> {
    if (lang != "ja" && lang != "zh") return emptyList()
    if (lang == "ja" && reading.isNotBlank()) return rubySplit(word, reading)
    // Keys tokenizes compounds and places tone-marked syllables above Han characters.
    val parts = engine.stripWords(lang, word).flatMap { it.ruby }
    if (parts.any { it.rt.isNotBlank() } && parts.joinToString("") { it.text } == word) return parts
    return if (reading.isNotBlank()) listOf(Ruby(word, reading)) else emptyList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ReadingHead(parts: List<Ruby>) {
    FlowRow(Modifier.fillMaxWidth().testTag("reading-head")) {
        for (part in parts) {
            Column(Modifier.align(Alignment.Bottom), horizontalAlignment = Alignment.CenterHorizontally) {
                if (part.rt.isNotEmpty()) {
                    Text(part.rt, color = Palette.accent, fontSize = 18.sp, lineHeight = 24.sp,
                        modifier = Modifier.padding(horizontal = 2.dp).testTag("pronunciation"))
                }
                Text(part.text, color = Palette.fg, fontSize = 32.sp, lineHeight = 40.sp)
            }
        }
    }
}

@Composable internal fun ReviewDetails(w: ScreenWord, onStatusChanged: (Job) -> Unit) {
    val app = App.instance
    var attempt by remember(w) { mutableIntStateOf(0) }
    var loading by remember(w) { mutableStateOf(true) }
    var hit by remember(w) { mutableStateOf<WordHit?>(null) }
    var ruby by remember(w) { mutableStateOf(emptyList<Ruby>()) }
    var retry by remember(w) { mutableStateOf(false) }
    LaunchedEffect(w, attempt) {
        loading = true
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val engine = Words.engine(app)
                Dictionaries.ensure(app, w.lang, retry = true)
                val card = engine.wordCard(w.lang, w.word, "")
                val reading = card?.takeIf { it.lemma.isEmpty() || it.lemma == w.word }?.reading.orEmpty()
                val parts = reviewRuby(engine, w.lang, w.word, reading)
                Triple(card?.let { WordHit(w.lang, w.word, it) }, parts, !engine.dictionaryReady(w.lang))
            }.getOrNull()
        }
        hit = result?.first
        ruby = result?.second.orEmpty()
        retry = result?.third ?: true
        loading = false
    }
    val card = hit
    if (card != null) {
        WordCardRow(card, ruby = ruby, onStatusChanged = onStatusChanged)
    } else {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Look.margin)
                .background(Palette.cell, RoundedCornerShape(Look.radius)).padding(20.dp),
        ) {
            if (ruby.isNotEmpty()) ReadingHead(ruby) else Text(w.word, color = Palette.fg, fontSize = 30.sp)
            if (w.meaning.isNotBlank()) Text(w.meaning, color = Palette.label, fontSize = 17.sp)
            when {
                loading -> Text("Opening dictionary…", color = Palette.dim)
                retry -> Text("Retry dictionary download", color = Palette.accent,
                    modifier = Modifier.clickable { attempt++ }.padding(vertical = 14.dp))
                ruby.isEmpty() -> Text("No dictionary entry", color = Palette.dim)
            }
        }
    }
}
