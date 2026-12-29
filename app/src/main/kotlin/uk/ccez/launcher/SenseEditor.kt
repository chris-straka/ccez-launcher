package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.senseDrafts
import uk.ccez.keys.core.senseTerms

/** A single save replaces the set. Closing a draft never changes the queue. */
@Composable internal fun SenseEditor(
    w: ScreenWord, sense: HomeSense?, tools: ReviewTools, meaning: String, initial: ReviewHint, suggest: Boolean,
    dismiss: () -> Unit, saved: (List<HomeSense>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<HomeSense>()) }
    var recommendation by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var original by remember { mutableStateOf(emptyList<HomeSense>()) }
    var saving by remember { mutableStateOf(false) }
    var suggesting by remember { mutableStateOf(suggest) }
    var restore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = saving || suggesting
    var draft by remember { mutableStateOf<List<HomeSense>?>(null) }
    val previewScroll = rememberScrollState()
    val editScroll = rememberScrollState()
    // A menu selection starts exactly one request. Recomposition, the preview
    // and manual edits never send another request or any unsaved wording.
    LaunchedEffect(attempt) {
        original = withContext(Dispatchers.IO) {
            if (sense != null) tools.senseEngine().homeSenses(w.lang, w.word).ifEmpty { listOf(sense) }
            else senseDrafts(meaning).mapIndexed { index, draft ->
                if (index == 0 && initial.line.isNotBlank()) draft.copy(examples = listOf(
                    HomeExample(initial.line, initial.translation, initial.form.takeIf { it in initial.line }.orEmpty(), ""),
                )) else draft
            }
        }
        if (!suggest) {
            draft = original
            return@LaunchedEffect
        }
        val split = sense != null && original.size > 1
        val proposals = withContext(Dispatchers.IO) {
            runCatching { tools.suggestSenses(w, meaning, onlyCurrent = split) }.getOrNull()
        }
        suggesting = false
        if (proposals.isNullOrEmpty()) {
            error = "Couldn’t suggest cards. Try again or edit manually."
            return@LaunchedEffect
        }
        when {
            split -> {
                rows = original.map { row ->
                    if (row.id == sense?.id) proposals.first().copy(id = row.id) else row
                }
                recommendation = "New examples for this meaning"
            }
            proposals.size == 1 -> {
                rows = listOf(proposals.first().copy(id = sense?.id ?: 0uL))
                recommendation = if (proposals.first().examples.size > 1) "These fit on one card" else "Keep one card"
            }
            else -> {
                rows = proposals
                recommendation = "Split into ${proposals.size} cards"
            }
        }
    }

    fun save(next: List<HomeSense>) {
        if (busy) return
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val engine = tools.senseEngine()
                if (engine.saveHomeSenses(w.lang, w.word, next)) engine.homeSenses(w.lang, w.word) else null
            }
            saving = false
            if (result != null) saved(result)
            else error = "Couldn’t save. Check for repeated meanings or sentences."
        }
    }

    fun back() {
        if (saving) return
        if (draft == null || rows.isEmpty()) dismiss() else {
            draft = null
            error = null
        }
    }
    if (!suggest && original.isEmpty()) return
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val working = draft
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp)
            .clip(RoundedCornerShape(28.dp)).background(Palette.raised).testTag("sense-editor")) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(w.shown, color = Palette.fg,
                    fontSize = if (working == null) 32.sp else 24.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconAction(LauncherIcons.Close, if (working == null) "Cancel" else "Cancel edits",
                    tint = Palette.label, onClick = if (saving) null else ::back)
            }
            if (suggesting) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AskWaiting()
                    Text("Suggesting cards…", color = Palette.label, fontSize = 16.sp)
                }
                return@Column
            }
            if (working == null) {
                recommendation?.let { SenseRecommendation(it) }
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(previewScroll)
                    .padding(top = if (recommendation != null) 16.dp else 6.dp, bottom = 12.dp)) {
                    SensePreview(w.word, rows)
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(editScroll)
                    .padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    working.forEachIndexed { index, row ->
                        SenseFields(index, row, working.size > 1,
                            remove = { draft = working.filterIndexed { i, _ -> i != index } },
                            change = { next ->
                                error = null
                                draft = working.toMutableList().apply { set(index, next) }
                            },
                        )
                    }
                    if (sense != null) TextButton(onClick = { restore = true }) {
                        Text("Restore original card", color = Palette.label)
                    }
                }
            }
            error?.let { Text(it, color = Color(0xFFFFB1AD), fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = Look.margin, vertical = 4.dp)) }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (working != null) {
                    SenseButton("Add card", LauncherIcons.Add, Modifier.weight(1f), false, true) {
                        draft = working + HomeSense(0uL, "", listOf(blankExample()))
                        scope.launch {
                            androidx.compose.runtime.withFrameNanos { }
                            editScroll.animateScrollTo(editScroll.maxValue)
                        }
                    }
                    SenseButton("Preview", null, Modifier.weight(1f), true, true) {
                        error = problem(working)
                        if (error == null) {
                            if (working != rows) {
                                recommendation = null
                                rows = working
                            }
                            scope.launch { previewScroll.scrollTo(0) }
                            draft = null
                        }
                    }
                } else {
                    SenseButton("Edit", LauncherIcons.Sketchpad, Modifier.weight(1f), false, !busy) {
                        error = null
                        draft = rows.ifEmpty { original }
                        scope.launch { editScroll.scrollTo(0) }
                    }
                    if (rows.isEmpty()) {
                        SenseButton("Retry", LauncherIcons.Refresh, Modifier.weight(1.55f), true, !busy) {
                            error = null
                            suggesting = true
                            attempt++
                        }
                    } else {
                        val label = if (saving) "Saving…" else if (rows.size == 1) "Save card" else "Save cards"
                        SenseButton(label, null, Modifier.weight(1.55f), true, !busy) { save(rows) }
                    }
                }
            }
        }
    }
    if (restore) AlertDialog(onDismissRequest = { restore = false }, containerColor = Palette.raised,
        title = { Text("Restore the original card?", color = Palette.fg) },
        text = { Text("This removes the separate meanings and sentences. The original review schedule returns.", color = Palette.label) },
        dismissButton = { TextButton(onClick = { restore = false }) { Text("Cancel", color = Palette.label) } },
        confirmButton = { TextButton(onClick = { restore = false; save(emptyList()) }) { Text("Restore", color = Palette.accent) } },
    )
}

private fun blankExample() = HomeExample("", "", "", "")

private fun problem(rows: List<HomeSense>): String? {
    rows.forEachIndexed { index, row ->
        val terms = senseTerms(row.meaning)
        if (terms.isEmpty()) return "Add a meaning for card ${index + 1}."
        row.examples.forEachIndexed { n, example ->
            if (example.line.isBlank()) return "Add a sentence for example ${n + 1} on card ${index + 1}."
            if (terms.size > 1 && example.focus !in terms) return "Choose a meaning for example ${n + 1} on card ${index + 1}."
        }
    }
    return null
}

@Composable internal fun translationFieldColors(): TextFieldColors {
    val fill = Color(0xFF252527)
    return TextFieldDefaults.colors(
        focusedTextColor = Palette.fg, unfocusedTextColor = Palette.fg,
        focusedLabelColor = Palette.accent, unfocusedLabelColor = Palette.label,
        focusedContainerColor = fill, unfocusedContainerColor = fill,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        cursorColor = Palette.accent,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SenseFields(
    index: Int, row: HomeSense, removable: Boolean, remove: () -> Unit, change: (HomeSense) -> Unit,
) {
    val terms = remember(row.meaning) { senseTerms(row.meaning) }
    @Composable fun field(label: String, value: String, tag: String, update: (String) -> Unit) {
        TextField(value, update, label = { Text(label) }, maxLines = 4,
            placeholder = if (tag == "Meaning") ({ Text("Synonyms separated by commas", color = Palette.dim) }) else null,
            modifier = Modifier.fillMaxWidth().testTag("sense-$index-$tag"), shape = RoundedCornerShape(14.dp),
            colors = translationFieldColors(),
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (removable) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Card ${index + 1}", color = Palette.fg, fontWeight = FontWeight.Medium,
                fontSize = 19.sp, modifier = Modifier.weight(1f))
            IconAction(LauncherIcons.Delete, "Remove card ${index + 1}", tint = Palette.label, onClick = remove)
        }
        field("Meaning", row.meaning, "Meaning") { text ->
            val labels = senseTerms(text)
            change(row.copy(meaning = text, examples = row.examples.map {
                it.copy(focus = labels.singleOrNull() ?: it.focus.takeIf(labels::contains).orEmpty())
            }))
        }
        row.examples.forEachIndexed { i, example ->
            fun edit(next: HomeExample) {
                change(row.copy(examples = row.examples.toMutableList().apply { set(i, next) }))
            }
            if (row.examples.size > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Example ${i + 1}", color = Palette.label, fontWeight = FontWeight.Medium,
                    fontSize = 16.sp, modifier = Modifier.weight(1f))
                IconAction(LauncherIcons.Remove, "Remove example ${i + 1}", tint = Palette.label) {
                    change(row.copy(examples = row.examples.filterIndexed { j, _ -> j != i }))
                }
            }
            field("Sentence", example.line, "line-$i") { line ->
                edit(example.copy(line = line, form = example.form.takeIf { it in line }.orEmpty()))
            }
            field("Translation (optional)", example.translation, "translation-$i") {
                edit(example.copy(translation = it))
            }
            if (terms.size > 1) {
                Text("Highlight", color = Palette.label, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (term in terms) {
                        val active = example.focus == term
                        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (active) Color(0xFF294875) else Color(0xFF252527))
                            .semantics { selected = active }.clickable(role = Role.RadioButton) {
                                edit(example.copy(focus = term))
                            }.padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(term, color = if (active) Color.White else Palette.label, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
        TextButton(onClick = {
            change(row.copy(examples = row.examples + blankExample().copy(focus = terms.singleOrNull().orEmpty())))
        }) { Text("+ Add example", color = Palette.accent) }
    }
}
