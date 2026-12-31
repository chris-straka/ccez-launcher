package uk.ccez.launcher

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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

@Composable private fun LockStatusButton(
    word: UnlockedWord, target: WordStatus, label: String, icon: Int, ink: Color,
) {
    val active = word.status == target
    val enabled = word.status != null && word.saving == null && !active
    Box(Modifier.size(48.dp).clip(CircleShape)
        .semantics { selected = active; contentDescription = label }
        .clickable(enabled = enabled, role = Role.Button) { word.choose(target) },
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = ink)
        if (active) {
            Box(Modifier.size(34.dp).border(1.dp, ink.copy(alpha = .65f), RoundedCornerShape(11.dp)))
            Box(Modifier.size(40.dp)) {
                Icon(LauncherIcons.Check, null, Modifier.align(Alignment.BottomEnd)
                    .size(14.dp).background(Palette.cell, CircleShape).padding(1.dp), tint = ink)
            }
        } else if (word.saving == target) {
            CircularProgressIndicator(Modifier.size(32.dp), color = ink, strokeWidth = 1.5.dp)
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
        LockStatusButton(word, WordStatus.LEARNING, "Learning", R.drawable.ic_word_seed, Color(0xFF98D99D))
        LockStatusButton(word, WordStatus.KNOWN, "Known", R.drawable.ic_word_brain, Color(0xFFF59DAC))
    }
}
