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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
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

/** One visit owns the editable original and the AI draft. Saving is always explicit. */
@Composable internal fun TranslationEditor(
    w: ScreenWord, sense: HomeSense?, cards: List<HomeSense>, tools: ReviewTools, meaning: String, initial: ReviewHint,
    corrected: Boolean, dismiss: () -> Unit, onEdit: (String?) -> Unit, saved: (List<HomeSense>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var translation by remember { mutableStateOf(TextFieldValue(meaning, TextRange(0, meaning.length))) }
    // Freeze the identity and text we opened. The group can change on sync.
    val opened = remember { cards.toList() }
    var current by remember { mutableStateOf(opened) }
    val original = remember { opened.firstOrNull { it.id == sense?.id } ?: sense }
    var single by remember { mutableStateOf(original) }
    var overview by remember { mutableStateOf(false) }
    var proposals by remember { mutableStateOf(emptyList<HomeSense>()) }
    var recommendation by remember { mutableStateOf<String?>(null) }
    var showProposal by remember { mutableStateOf(false) }
    var interacted by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var suggesting by remember { mutableStateOf(sense == null) }
    var saving by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<List<HomeSense>?>(null) }
    var scrollToCard by remember { mutableStateOf<Int?>(null) }
    val previewScroll = rememberScrollState()
    val editScroll = rememberScrollState()
    val rows = if (showProposal) proposals else current

    // Only the saved context at open goes to the model. Never send typed edits,
    // re-request when the picture loads, or replace a field the learner is using.
    val context = remember { initial }
    val gloss = remember { if (corrected) w.meaning else meaning }
    LaunchedEffect(attempt) {
        // A saved set is already prepared. Opening it is an offline read.
        if (sense != null) return@LaunchedEffect
        val result = withContext(Dispatchers.IO) {
            runCatching { tools.suggestSenses(w, gloss, sentence = context.line) }.getOrNull()
        }
        suggesting = false
        if (result.isNullOrEmpty()) return@LaunchedEffect
        when {
            result.size == 1 -> {
                proposals = result
                recommendation = if (result.first().examples.size > 1) "These fit on one card" else "Keep one card"
            }
            else -> {
                proposals = result
                recommendation = "Split into ${result.size} cards"
            }
        }
        if (!interacted && !saving && draft == null) showProposal = true
    }

    fun correct(value: String?) {
        if (saving) return
        saving = true
        scope.launch {
            if (withContext(Dispatchers.IO) { runCatching { tools.correctOriginal(w, value) }.isSuccess }) {
                onEdit(value)
                dismiss()
            } else {
                saving = false
                error = "Couldn’t save translation"
            }
        }
    }

    fun save(next: List<HomeSense>) {
        if (saving) return
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val engine = tools.senseEngine()
                val ok = if (original != null && !overview) engine.saveHomeSense(w.lang, w.word, original, next.single())
                    else engine.replaceHomeSenses(w.lang, w.word, opened, next)
                if (ok) engine.homeSenses(w.lang, w.word) else null
            }
            saving = false
            if (result != null) {
                WordSync.soon(App.instance)
                saved(result)
            }
            else error = "Couldn’t save. Check for duplicates or reopen the card if it changed."
        }
    }

    fun edit(index: Int) {
        if (saving) return
        interacted = true
        error = null
        scrollToCard = index
        draft = rows.ifEmpty {
            senseDrafts(translation.text).mapIndexed { i, row ->
                if (i == 0 && context.line.isNotBlank()) row.copy(examples = listOf(
                    HomeExample(context.line, context.translation, context.form.takeIf { it in context.line }.orEmpty(), ""),
                )) else row
            }
        }
    }
    fun back() {
        if (saving) return
        error = null
        when {
            draft != null -> draft = null
            overview -> overview = false
            else -> dismiss()
        }
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val working = draft
        val card = single?.takeUnless { overview }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 18.dp)
            .clip(RoundedCornerShape(28.dp)).background(Palette.raised).testTag("sense-editor")) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (overview && working == null) {
                    IconAction(LauncherIcons.Back, "Back to this card", onClick = if (saving) null else ::back)
                }
                Text(w.shown, color = Palette.fg,
                    fontSize = if (working == null) 32.sp else 24.sp, lineHeight = 38.sp, fontWeight = FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (working == null && proposals.isNotEmpty()) {
                    TextButton(enabled = !saving, onClick = {
                        interacted = true
                        showProposal = !showProposal
                        error = null
                        scope.launch { previewScroll.scrollTo(0) }
                    }) { Text(if (showProposal) "Current" else "Suggested", color = Palette.accent) }
                }
                IconAction(LauncherIcons.Close, if (working == null) "Cancel" else "Cancel edits",
                    tint = Palette.label, onClick = if (saving) null else if (working != null) ::back else dismiss)
            }
            if (card != null) {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp)) {
                    SenseFields(0, card, false, Modifier, remove = {}, change = {
                        single = it
                        error = null
                    })
                }
            } else if (working == null) {
                if (showProposal) recommendation?.let { SenseRecommendation(it) }
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(previewScroll)
                    .padding(top = if (showProposal) 14.dp else 6.dp, bottom = 6.dp)) {
                    if (rows.isEmpty()) {
                        TextField(
                            value = translation, onValueChange = {
                                interacted = true
                                translation = it
                                error = null
                            },
                            label = { Text("Translation") }, enabled = !saving, singleLine = true,
                            shape = RoundedCornerShape(14.dp), colors = translationFieldColors(),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                                .onFocusChanged { if (it.isFocused) interacted = true }.testTag("translation-field"),
                        )
                        val short = proposals.singleOrNull()?.meaning
                        if (short != null && short != translation.text) {
                            TextButton(modifier = Modifier.padding(horizontal = 16.dp), enabled = !saving, onClick = {
                                translation = TextFieldValue(short, TextRange(short.length))
                            }) { Text("Use “$short”", color = Palette.accent) }
                        }
                        if (corrected) TextButton(modifier = Modifier.padding(horizontal = 16.dp),
                            onClick = { correct(null) }, enabled = !saving) {
                            Text("Use automatic translation", color = Palette.accent)
                        }
                    } else {
                        SensePreview(w.word, rows, ::edit)
                    }
                    if (suggesting) {
                        Row(Modifier.padding(start = 22.dp, top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AskWaiting()
                            Text("Suggesting cards…", color = Palette.label, fontSize = 15.sp)
                        }
                    } else if (sense == null && proposals.isEmpty() && tools.connected) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("No suggestions", color = Palette.dim, modifier = Modifier.weight(1f))
                            TextButton(enabled = !saving, onClick = { suggesting = true; attempt++ }) {
                                Text("Retry", color = Palette.accent)
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(editScroll)
                    .padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    working.forEachIndexed { index, row ->
                        val target = if (index == scrollToCard) Modifier.onGloballyPositioned {
                            val y = it.positionInParent().y.toInt()
                            scrollToCard = null
                            scope.launch { editScroll.scrollTo(y.coerceAtLeast(0)) }
                        } else Modifier
                        SenseFields(index, row, working.size > 1, target,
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
                if (card != null) {
                    val link = if (cards.size > 1) "View all ${cards.size} meanings" else "Manage cards"
                    TextButton(enabled = !saving, modifier = Modifier.weight(1.3f), onClick = {
                        current = opened.map { if (it.id == card.id) card else it }
                        error = null
                        overview = true
                    }) { Text(link, color = Palette.accent) }
                    SenseButton(if (saving) "Saving…" else "Save card", null, Modifier.weight(1f), true, !saving) {
                        error = problem(listOf(card))
                        if (error == null) save(listOf(card))
                    }
                } else if (working != null) {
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
                                if (showProposal) {
                                    recommendation = null
                                    proposals = working
                                } else current = working
                            }
                            scope.launch { previewScroll.scrollTo(0) }
                            draft = null
                        }
                    }
                } else if (rows.isEmpty()) {
                    val label = if (context.line.isBlank()) "Add examples" else "Edit examples"
                    SenseButton(label, null, Modifier.weight(1.3f), false, !saving) { edit(0) }
                    SenseButton("Save", null, Modifier.weight(1f), true, !saving && translation.text.isNotBlank()) {
                        correct(translation.text.trim())
                    }
                } else {
                    SenseButton("Edit", LauncherIcons.Sketchpad, Modifier.weight(1f), false, !saving) {
                        edit(rows.indexOfFirst { it.id == sense?.id }.coerceAtLeast(0))
                    }
                    val label = if (saving) "Saving…" else if (rows.size == 1) "Save card" else "Save cards"
                    SenseButton(label, null, Modifier.weight(1.55f), true, !saving) {
                        error = problem(rows)
                        if (error == null) save(rows)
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
    if (rows.all { it.known }) return "Return a meaning to learning first."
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

@Composable private fun translationFieldColors(): TextFieldColors {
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
    index: Int, row: HomeSense, removable: Boolean, modifier: Modifier, remove: () -> Unit, change: (HomeSense) -> Unit,
) {
    val terms = remember(row.meaning) { senseTerms(row.meaning) }
    @Composable fun field(label: String, value: String, tag: String, update: (String) -> Unit) {
        TextField(value, update, label = { Text(label) }, maxLines = 4,
            placeholder = if (tag == "Meaning") ({ Text("Synonyms separated by commas", color = Palette.dim) }) else null,
            modifier = Modifier.fillMaxWidth().testTag("sense-$index-$tag"), shape = RoundedCornerShape(14.dp),
            colors = translationFieldColors(),
        )
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (removable) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Card ${index + 1}", color = Palette.fg, fontWeight = FontWeight.Medium,
                fontSize = 19.sp, modifier = Modifier.weight(1f))
            if (row.known) TextButton(onClick = { change(row.copy(known = false)) }) {
                Text("Return to learning", color = Palette.accent)
            }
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
                edit(example.copy(line = line, form = example.form.takeIf { it in line }.orEmpty(),
                    picture = example.picture.takeIf { example.line == line }))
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
