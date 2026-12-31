package uk.ccez.launcher

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.WordStatus

/** Keep an in-flight save with the card, even if the keyboard closes or
 * a different lock screen appears before the write finishes. */
internal class UnlockedWord(val card: LockLetter) {
    var status by mutableStateOf<WordStatus?>(null)
        private set
    var saving by mutableStateOf<WordStatus?>(null)
        private set

    suspend fun refresh() {
        if (saving != null) return
        val latest = withContext(Dispatchers.IO) {
            runCatching { Words.engine(App.instance).wordStatus(card.lang, card.vocabularyWord) }.getOrNull()
        }
        if (saving == null) status = latest
    }

    fun choose(target: WordStatus) {
        val before = status ?: return
        if (target == before || saving != null || lastLockWord.recent !== this) return
        saving = target
        val app = App.instance
        app.scope.launch(Dispatchers.Main) {
            val saved = withContext(Dispatchers.IO) { Words.saveLockStatus(card, before, target) }
            saving = null
            if (saved) status = target else {
                refresh()
                Toast.makeText(app, "Couldn’t change this word. Check Words.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** The word plays its pronunciation. Both choices stay in the date bubble. */
@Composable internal fun AskLockWord(word: UnlockedWord, modifier: Modifier) {
    val card = word.card
    LaunchedEffect(word) {
        WordSync.vocabularyChanges.collectLatest { word.refresh() }
    }
    Row(modifier.height(Look.field).testTag("ask-lock-word"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button) {
            val spoken = card.spoken()
            Speaker.say(App.instance, spoken.text, spoken.lang)
        }.padding(start = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text(card.word, color = Palette.fg, fontWeight = FontWeight.Medium,
                autoSize = TextAutoSize.StepBased(11.sp, 18.sp, 1.sp), lineHeight = 1.25.em,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(LauncherIcons.Speaker, "Hear lock screen word", Modifier.size(12.dp), tint = Palette.accent)
                val gloss = card.meaning.ifBlank { card.reading }
                if (gloss.isNotBlank()) Text(gloss, modifier = Modifier.padding(start = 2.dp), color = Palette.label,
                    autoSize = TextAutoSize.StepBased(10.sp, 12.sp, 1.sp), lineHeight = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        WordStatusChoices(word.status, word.saving, Palette.cell, choose = word::choose)
    }
}
