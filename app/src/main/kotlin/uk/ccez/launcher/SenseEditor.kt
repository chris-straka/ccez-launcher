package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    w: ScreenWord, sense: HomeSense?, tools: ReviewTools, meaning: String, initial: ReviewHint,
    dismiss: () -> Unit, saved: (List<HomeSense>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<HomeSense>()) }
    var recommendation by remember { mutableStateOf<String?>(null) }
    var edited by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var suggesting by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = saving || suggesting
    val scroll = rememberScrollState()
    LaunchedEffect(w) {
        rows = withContext(Dispatchers.IO) {
            if (sense != null) tools.senseEngine().homeSenses(w.lang, w.word)
            else senseDrafts(meaning).mapIndexed { index, draft ->
                if (index == 0 && initial.line.isNotBlank()) draft.copy(examples = listOf(
                    HomeExample(initial.line, initial.translation, initial.form.takeIf { it in initial.line }.orEmpty(), ""),
                )) else draft
            }
        }
    }
    fun update(next: List<HomeSense>) {
        recommendation = null
        rows = next
        error = null
        edited = true
    }
    fun suggest() {
        suggesting = true
        error = null
        scope.launch {
            val split = sense != null && rows.size > 1
            val drafts = withContext(Dispatchers.IO) {
                runCatching { tools.suggestSenses(w, meaning, onlyCurrent = split) }.getOrNull()
            }
            suggesting = false
            when {
                drafts.isNullOrEmpty() -> error = "No suggestions. You can write your own examples."
                split -> {
                    update(rows.map { row -> if (row.id == sense?.id) drafts.first().copy(id = row.id) else row })
                    recommendation = "New examples for this meaning"
                }
                drafts.size == 1 -> {
                    update(listOf(drafts.first().copy(id = sense?.id ?: 0uL)))
                    recommendation = "Keep one card · ${drafts.first().examples.size} examples"
                }
                else -> {
                    update(drafts)
                    recommendation = "Split into ${drafts.size} cards for distinct meanings"
                }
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
    Dialog(onDismissRequest = { if (!saving) dismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 22.dp)
            .background(Palette.raised, RoundedCornerShape(24.dp)).testTag("sense-editor")) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(w.shown, color = Palette.fg, fontWeight = FontWeight.Medium, fontSize = 23.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconAction(LauncherIcons.Close, "Cancel", onClick = if (saving) null else dismiss)
            }
            Text("Separate synonyms with commas. Use a new card for a different meaning.", color = Palette.label, fontSize = 14.sp,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tools.connected && !edited) {
                    TextButton(onClick = ::suggest, enabled = !busy && rows.isNotEmpty()) {
                        Text(when {
                            suggesting -> "Grouping meanings…"
                            sense != null && rows.size > 1 -> "Suggest examples"
                            else -> "Suggest cards"
                        }, color = Palette.accent)
                    }
                }
                recommendation?.let {
                    Text(it, color = Color(0xFF96E3C7), fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp))
                }
                rows.forEachIndexed { index, row ->
                    SenseFields(index, row, busy, rows.size > 1,
                        remove = { update(rows.filterIndexed { i, _ -> i != index }) },
                        change = { replacement -> update(rows.toMutableList().apply { set(index, replacement) }) },
                    )
                }
                if (sense != null) TextButton(onClick = { restore = true }, enabled = !busy) {
                    Text("Restore original card", color = Palette.label)
                }
            }
            error?.let { Text(it, color = Color(0xFFFFB1AD), fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    update(rows + HomeSense(0uL, "", listOf(blankExample())))
                    scope.launch {
                        androidx.compose.runtime.withFrameNanos { }
                        scroll.animateScrollTo(scroll.maxValue)
                    }
                }, enabled = !busy && rows.isNotEmpty()) { Text("+ Add card", color = Palette.label) }
                val enabled = !busy && rows.isNotEmpty() && rows.all { row ->
                    val terms = senseTerms(row.meaning)
                    terms.isNotEmpty() && row.examples.all {
                        it.line.isNotBlank() && (terms.size == 1 || it.focus in terms)
                    }
                }
                TextButton(onClick = { save(rows) }, enabled = enabled) {
                    Text(if (rows.size == 1) "Save card" else "Save cards", color = if (enabled) Palette.accent else Palette.dim)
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

@Composable private fun SenseFields(
    index: Int, row: HomeSense, busy: Boolean, removable: Boolean,
    remove: () -> Unit, change: (HomeSense) -> Unit,
) {
    var page by remember(index, row.id) { mutableIntStateOf(0) }
    val at = page.coerceIn(row.examples.indices)
    val example = row.examples[at]
    val terms = remember(row.meaning) { senseTerms(row.meaning) }
    fun edit(next: HomeExample) {
        change(row.copy(examples = row.examples.toMutableList().apply { set(at, next) }))
    }
    @Composable fun field(label: String, value: String, update: (String) -> Unit) {
        OutlinedTextField(
            value, update, enabled = !busy, label = { Text(label) }, maxLines = 3,
            modifier = Modifier.fillMaxWidth().testTag("sense-$index-$label"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Palette.fg, unfocusedTextColor = Palette.fg,
                focusedLabelColor = Palette.accent, unfocusedLabelColor = Palette.label,
                focusedBorderColor = Palette.accent, unfocusedBorderColor = Palette.faint, cursorColor = Palette.accent,
            ),
        )
    }
    Column(Modifier.fillMaxWidth().background(Palette.cell, RoundedCornerShape(16.dp))
        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Card ${index + 1}", color = Palette.accent, fontSize = 14.sp,
                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (removable && !busy) IconAction(LauncherIcons.Remove, "Remove card ${index + 1}", onClick = remove)
        }
        field("Meaning", row.meaning) { text ->
            val labels = senseTerms(text)
            change(row.copy(meaning = text, examples = row.examples.map {
                it.copy(focus = if (labels.size == 1) labels.first() else it.focus.takeIf(labels::contains).orEmpty())
            }))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Example", color = Palette.label, fontSize = 14.sp)
                row.examples.indices.forEach { i ->
                    val current = i == at
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (current) Color(0xFF233650) else Color.Transparent)
                        .semantics { selected = current }.clickable(enabled = !busy, role = Role.Tab) { page = i }
                        .testTag("example-tab-$index-$i"), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = if (current) Palette.accent else Palette.label, fontSize = 15.sp)
                    }
                }
            }
            if (!busy) {
                if (row.examples.size > 1) IconAction(LauncherIcons.Delete, "Remove example", tint = Palette.dim) {
                    change(row.copy(examples = row.examples.filterIndexed { i, _ -> i != at }))
                    page = (at - 1).coerceAtLeast(0)
                }
                IconAction(LauncherIcons.Add, "Add example", tint = Palette.accent) {
                    change(row.copy(examples = row.examples + blankExample().copy(focus = terms.singleOrNull().orEmpty())))
                    page = row.examples.size
                }
            }
        }
        key(at) {
            if (terms.size > 1) {
                Text("Highlight in this example", color = Palette.label, fontSize = 13.sp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (term in terms) {
                        val active = example.focus == term
                        Box(Modifier.height(42.dp).padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (active) Color(0xFF294875) else Palette.raised)
                            .semantics { selected = active }.clickable(enabled = !busy, role = Role.RadioButton) {
                                edit(example.copy(focus = term))
                            }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(term, color = if (active) Color.White else Palette.label, fontSize = 14.sp)
                        }
                    }
                }
            }
            field("Example sentence", example.line) { line ->
                edit(example.copy(line = line, form = example.form.takeIf { it in line }.orEmpty()))
            }
            field("English translation (optional)", example.translation) { edit(example.copy(translation = it)) }
        }
    }
}
