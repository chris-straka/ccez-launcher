package uk.ccez.launcher

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One unlock, kept in memory. Leaving Ask while a save runs must not lose the
 * write or apply its result to the word from a subsequent unlock. */
internal class UnlockedWord(val card: LockLetter) {
    var marked by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    fun resetExample() { marked = false }

    fun toggle() {
        if (saving || lastLockWord.recent !== this) return
        val known = !marked
        if (card.savedWord == null) {
            val hidden = LockVocabulary.hiddenExamples
            LockVocabulary.hiddenExamples = if (known) hidden + card.exampleId else hidden - card.exampleId
            marked = known
            return
        }
        saving = true
        val app = App.instance
        app.scope.launch(Dispatchers.Main) {
            val saved = withContext(Dispatchers.IO) { Words.saveLockStatus(card, known) }
            saving = false
            if (saved) marked = known
            else Toast.makeText(app, "Couldn’t change this word. Check Words.", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Only Home's empty, focused Ask field offers this local action. Nothing enters the draft. */
@Composable internal fun AskLockWord(word: UnlockedWord) {
    val card = word.card
    val status = when {
        !word.marked -> card.meaning.ifBlank { card.reading }
        card.savedWord == null -> "Hidden on lock screen"
        else -> "Known in Words"
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(Palette.raised, RoundedCornerShape(Look.radius)).padding(end = 6.dp)
            .testTag("ask-lock-word"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(LauncherIcons.Speaker, "Hear lock screen word", tint = Palette.accent) {
            val spoken = card.spoken()
            Speaker.say(App.instance, spoken.text, spoken.lang)
        }
        Column(Modifier.weight(1f).padding(vertical = 7.dp, horizontal = 4.dp)) {
            Text(card.word, color = Palette.fg, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status.isNotBlank()) Text(status, color = Palette.label, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.clip(RoundedCornerShape(18.dp))
            .clickable(enabled = !word.saving, role = Role.Button, onClick = word::toggle)
            .heightIn(min = 48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(when {
                word.saving -> "Saving…"
                word.marked -> "Undo"
                card.savedWord == null -> "I know this"
                else -> "Mark known"
            }, color = Palette.accent, fontWeight = FontWeight.Medium, fontSize = 15.sp)
        }
    }
}
