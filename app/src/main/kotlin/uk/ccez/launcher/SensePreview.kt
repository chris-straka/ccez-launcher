package uk.ccez.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.ccez.keys.core.HomeSense
import uk.ccez.keys.core.senseTerms

private val secondary = Color(0xFFABABAF)

@Composable internal fun SenseRecommendation(text: String) {
    Row(Modifier.padding(start = 22.dp, end = 20.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(LauncherIcons.Sparkle, null, tint = Palette.accent, modifier = Modifier.size(18.dp))
        Text(text, color = Palette.label, fontSize = 16.sp, lineHeight = 22.sp)
    }
}

/** Display each example under the gloss it teaches, in swipe order. Keep
 * every synonym visible even when a manual draft has fewer examples. */
@Composable internal fun SensePreview(word: String, rows: List<HomeSense>, edit: (Int) -> Unit) {
    val split = rows.size > 1
    Column(Modifier.fillMaxWidth().padding(horizontal = if (split) 16.dp else 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEachIndexed { index, row ->
            val panel = if (split) Modifier.background(Color(0xFF242426), RoundedCornerShape(Look.radius))
                .padding(horizontal = 16.dp, vertical = 14.dp) else Modifier
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Edit card") { edit(index) }.then(panel)) {
                if (row.known) Text("Known", color = Palette.dim, fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 6.dp))
                val terms = remember(row.meaning) { senseTerms(row.meaning) }
                val allNamed = terms.all { term -> row.examples.any { it.focus == term } }
                row.examples.forEachIndexed { i, example ->
                    if (i > 0) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp).heightIn(min = 1.dp)
                            .background(Color.White.copy(alpha = .10f)))
                    }
                    when {
                        terms.size > 1 && allNamed -> Gloss(example.focus)
                        terms.size > 1 -> Gloss(row.meaning, example.focus)
                        i == 0 -> Gloss(row.meaning)
                    }
                    if (example.line.isNotBlank()) {
                        Text(highlightedSentence(example.line, example.form.ifBlank { word }), color = Palette.fg, fontSize = 18.sp,
                            lineHeight = 25.sp, modifier = Modifier.padding(top = 6.dp))
                        if (example.translation.isNotBlank()) {
                            Text(example.translation, color = secondary, fontSize = 16.sp, lineHeight = 22.sp,
                                modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Gloss(text: String, focus: String? = null) {
    if (text.isBlank()) return
    Text(highlightedMeaning(text, focus), color = if (focus.isNullOrBlank()) Palette.accent else secondary,
        fontSize = 19.sp, fontWeight = FontWeight.Medium,
        lineHeight = 25.sp, modifier = Modifier.semantics { heading() })
}

@Composable internal fun SenseButton(
    text: String, icon: ImageVector?, modifier: Modifier, primary: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    val tint = if (!enabled) Palette.dim else if (primary) Color(0xFF0C2343) else Palette.fg
    val background = if (primary && enabled) Color(0xFFA6C8FF) else Color(0xFF2B2B2E)
    Row(modifier.heightIn(min = Look.field).clip(RoundedCornerShape(17.dp))
        .background(background).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)
    }
}
