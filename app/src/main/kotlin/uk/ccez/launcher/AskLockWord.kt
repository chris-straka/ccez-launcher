package uk.ccez.launcher

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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

/** Share the date bubble's footprint. The word and speaker form one large play target. */
@Composable internal fun AskLockWord(word: UnlockedWord, modifier: Modifier) {
    val card = word.card
    val status = when {
        !word.marked -> card.meaning.ifBlank { card.reading }
        card.savedWord == null -> "Hidden"
        else -> "Known"
    }
    val action = when {
        word.saving -> "Saving…"
        word.marked -> "Undo"
        card.savedWord == null -> "I know this"
        else -> "Mark known"
    }
    Row(modifier.height(Look.field).testTag("ask-lock-word"), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) {
                val spoken = card.spoken()
                Speaker.say(App.instance, spoken.text, spoken.lang)
            }.padding(start = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LauncherIcons.Speaker, "Hear lock screen word", Modifier.size(18.dp), tint = Palette.accent)
            Column(Modifier.weight(1f).padding(start = 7.dp)) {
                Text(card.word, color = Palette.fg, fontWeight = FontWeight.Medium,
                    autoSize = TextAutoSize.StepBased(12.sp, 18.sp, 1.sp), lineHeight = 1.25.em,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (status.isNotBlank()) Text(status, color = Palette.label, fontSize = 12.sp,
                    lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.size(48.dp).clickable(enabled = !word.saving, role = Role.Button, onClick = word::toggle),
            contentAlignment = Alignment.Center) {
            Icon(if (word.marked) LauncherIcons.Undo else LauncherIcons.Check, action,
                Modifier.size(30.dp).background(Palette.accent.copy(alpha = .14f), CircleShape).padding(5.dp),
                tint = if (word.saving) Palette.dim else Palette.accent)
        }
    }
}
