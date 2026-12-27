package uk.ccez.launcher

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

/** One word at a time, like Keys. Only an explicit answer changes the schedule. */
@Composable fun HomeWordLayer(modifier: Modifier = Modifier) {
    val app = App.instance
    val settings by app.settings.version.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var word by remember { mutableStateOf<ScreenWord?>(null) }
    var skip by remember { mutableStateOf<ScreenWord?>(null) }
    var saving by remember { mutableStateOf<Job?>(null) }
    var next by remember { mutableIntStateOf(0) }
    var details by remember { mutableStateOf<WordHit?>(null) }

    LaunchedEffect(settings, lifecycle, next) {
        saving?.join()
        saving = null
        if (app.settings.number("words.count") == 0) {
            word = null
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            WordSync.maybe(app)
            while (true) {
                val pick = withContext(Dispatchers.IO) { Words.review(app, skip) }
                word = pick
                // A first sync or dictionary install can finish while home is up.
                if (pick != null && pick.meaning.isNotBlank()) break
                delay(3_000)
            }
        }
    }

    BoxWithConstraints(modifier.testTag("home-words"), contentAlignment = Alignment.Center) {
        val w = word ?: return@BoxWithConstraints
        val compact = maxHeight < 190.dp
        fun advance(save: (() -> Job)? = null) {
            if (word !== w) return
            word = null
            skip = w
            saving = save?.invoke()
            next++
        }
        fun grade(g: Grade) = advance { Words.grade(app, w, g, app.scope) }
        Column(
            Modifier.fillMaxWidth()
                .pointerInput(w) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (abs(dx) >= 32.dp.toPx()) advance() },
                    ) { _, delta -> dx += delta }
                }
                .semantics {
                    customActions = listOf(CustomAccessibilityAction("Next word") { advance(); true })
                }
                .padding(horizontal = Look.margin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val hit = remember(w) { mutableStateOf<WordHit?>(null) }
            LaunchedEffect(w) {
                hit.value = withContext(Dispatchers.IO) {
                    runCatching { Words.engine(app).wordCard(w.lang, w.word, "") }.getOrNull()
                        ?.let { WordHit(w.lang, w.word, it) }
                }
            }
            Column(
                Modifier.weight(1f, fill = false)
                    .combinedClickable(
                        onClick = { details = hit.value },
                        onLongClick = {
                            app.getSystemService(ClipboardManager::class.java)
                                .setPrimaryClip(ClipData.newPlainText("Word", w.word))
                        },
                    )
                    .testTag("word:${w.lang}:${w.word}")
                    .padding(vertical = if (compact) 2.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!compact) {
                    val language = remember(w.lang) { Locale.forLanguageTag(w.lang).displayLanguage }
                    Text(language, color = Palette.dim, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
                }
                Text(
                    w.shown, fontSize = if (compact) 22.sp else 36.sp, fontWeight = FontWeight.Medium,
                    color = Palette.fg, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val meaning = w.meaning.ifBlank { hit.value?.card?.meanings?.firstOrNull().orEmpty() }
                if (meaning.isNotBlank()) {
                    Text(
                        meaning, color = Palette.label, fontSize = if (compact) 15.sp else 19.sp,
                        textAlign = TextAlign.Center, maxLines = if (compact) 1 else 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = if (compact) 2.dp else 6.dp).testTag("review-meaning"),
                    )
                }
            }
            Row(
                Modifier.padding(top = if (compact) 4.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ReviewButton("Easy", LauncherIcons.Easy, Color(0xFF8FD3A8), onKnown = {
                    advance { Words.setStatus(app, w.lang, w.word, WordStatus.KNOWN, app.scope) }
                }) { grade(Grade.EASY) }
                ReviewButton("Medium", LauncherIcons.Check, Color(0xFFE6C979)) { grade(Grade.GOOD) }
                ReviewButton("Hard", LauncherIcons.Refresh, Color(0xFFFF8A80)) { grade(Grade.AGAIN) }
            }
        }
    }

    details?.let { hit ->
        Dialog(onDismissRequest = { details = null }) {
            Box(Modifier.verticalScroll(rememberScrollState())) {
                WordCardRow(hit, onStatusChanged = { save ->
                    details = null
                    word = null
                    saving = save
                    next++
                })
            }
        }
    }
}

@Composable private fun ReviewButton(
    label: String,
    icon: ImageVector,
    color: Color,
    onKnown: (() -> Unit)? = null,
    onGrade: () -> Unit,
) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Palette.raised)
            .combinedClickable(
                role = Role.Button, onClick = onGrade, onLongClick = onKnown,
                onLongClickLabel = if (onKnown != null) "Mark known" else null,
            ).testTag("review-${label.lowercase()}"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = color, modifier = Modifier.size(24.dp))
    }
}
