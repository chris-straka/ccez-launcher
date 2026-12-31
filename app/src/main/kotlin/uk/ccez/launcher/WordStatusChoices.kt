package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uk.ccez.keys.core.WordStatus

/** Shared by the Ask date bubble and the inline sentence review. */
@Composable internal fun WordStatusChoices(
    status: WordStatus?, saving: WordStatus?, background: Color,
    modifier: Modifier = Modifier, gap: Dp = 0.dp, choose: (WordStatus) -> Unit,
) {
    @Composable fun choice(target: WordStatus, label: String, icon: Int, ink: Color) {
        val active = status == target
        val enabled = status != null && saving == null && !active
        Box(Modifier.size(48.dp).clip(CircleShape)
            .semantics { selected = active; contentDescription = label }
            .clickable(enabled = enabled, role = Role.Button) { choose(target) },
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = ink)
            if (active) {
                Box(Modifier.size(34.dp).border(1.dp, ink.copy(alpha = .65f), RoundedCornerShape(11.dp)))
                Box(Modifier.size(40.dp)) {
                    Icon(LauncherIcons.Check, null, Modifier.align(Alignment.BottomEnd)
                        .size(14.dp).testTag("status-check").background(background, CircleShape).padding(1.dp), tint = ink)
                }
            } else if (saving == target) {
                CircularProgressIndicator(Modifier.size(32.dp), color = ink, strokeWidth = 1.5.dp)
            }
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        choice(WordStatus.LEARNING, "Learning", R.drawable.ic_word_seed, Color(0xFF98D99D))
        choice(WordStatus.KNOWN, "Known", R.drawable.ic_word_brain, Color(0xFFF59DAC))
    }
}
