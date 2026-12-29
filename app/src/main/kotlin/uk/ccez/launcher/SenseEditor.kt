package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.senseDrafts

/** A single save replaces the set. Closing a draft never changes the queue. */
@Composable internal fun SenseEditor(
    w: ScreenWord, sense: HomeSense?, tools: ReviewTools, meaning: String,
    dismiss: () -> Unit, saved: (List<HomeSense>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<HomeSense>()) }
    var edited by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var suggesting by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = saving || suggesting
    val scroll = rememberScrollState()
    LaunchedEffect(w) {
        rows = withContext(Dispatchers.IO) {
            if (sense == null) senseDrafts(meaning)
            else tools.senseEngine().homeSenses(w.lang, w.word)
        }
    }
    fun update(next: List<HomeSense>) {
        rows = next
        error = null
        edited = true
    }
    fun suggest() {
        suggesting = true
        error = null
        scope.launch {
            val drafts = withContext(Dispatchers.IO) { runCatching { tools.suggestSenses(w, meaning) }.getOrNull() }
            suggesting = false
            if (drafts == null || drafts.size < 2) error = "No suggestions. You can write your own examples."
            else update(drafts)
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
            else error = "Couldn’t save. Give each card a different meaning and sentence."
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
            Text("Each sentence gets its own review on this device.", color = Palette.label, fontSize = 14.sp,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sense == null && tools.connected && !edited) {
                    TextButton(onClick = ::suggest, enabled = !busy && rows.isNotEmpty()) {
                        Text(if (suggesting) "Writing examples…" else "Suggest cards", color = Palette.accent)
                    }
                }
                rows.forEachIndexed { index, row ->
                    Column(Modifier.fillMaxWidth().background(Palette.cell, RoundedCornerShape(16.dp))
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Card ${index + 1}", color = Palette.accent, fontSize = 14.sp,
                                fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (rows.size > 2 && !busy) IconAction(LauncherIcons.Remove, "Remove card ${index + 1}") {
                                update(rows.filterIndexed { i, _ -> i != index })
                            }
                        }
                        @Composable fun field(label: String, value: String, change: (String) -> HomeSense) {
                            OutlinedTextField(
                                value, { text -> update(rows.toMutableList().apply { set(index, change(text)) }) },
                                enabled = !busy, label = { Text(label) }, maxLines = 3,
                                modifier = Modifier.fillMaxWidth().testTag("sense-$index-$label"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Palette.fg, unfocusedTextColor = Palette.fg,
                                    focusedLabelColor = Palette.accent, unfocusedLabelColor = Palette.label,
                                    focusedBorderColor = Palette.accent, unfocusedBorderColor = Palette.faint,
                                    cursorColor = Palette.accent,
                                ),
                            )
                        }
                        field("Meaning", row.meaning) { row.copy(meaning = it) }
                        field("Example sentence", row.line) { row.copy(line = it) }
                        field("English translation (optional)", row.translation) { row.copy(translation = it) }
                    }
                }
                if (sense != null) TextButton(onClick = { restore = true }, enabled = !busy) {
                    Text("Restore original card", color = Palette.label)
                }
            }
            error?.let { Text(it, color = androidx.compose.ui.graphics.Color(0xFFFFB1AD), fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    update(rows + HomeSense(0uL, "", "", ""))
                    scope.launch {
                        androidx.compose.runtime.withFrameNanos { }
                        scroll.animateScrollTo(scroll.maxValue)
                    }
                }, enabled = !busy && rows.isNotEmpty()) { Text("+ Add card", color = Palette.label) }
                val enabled = !busy && rows.size >= 2 && rows.all { it.line.isNotBlank() && it.meaning.isNotBlank() }
                TextButton(onClick = { save(rows) }, enabled = enabled) {
                    Text("Save cards", color = if (enabled) Palette.accent else Palette.dim)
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
