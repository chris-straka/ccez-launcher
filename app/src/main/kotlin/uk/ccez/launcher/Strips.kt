package uk.ccez.launcher

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.ccez.keys.core.WordStatus

@Composable fun ClipStrip() {
    val app = App.instance
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var dismissed by remember { mutableStateOf("") }
    val clip by produceState(LastCopy.text, tick) {
        value = runCatching { LastCopy.read(ctx) }.getOrDefault("")
    }
    val text = clip.trim()
    if (text.isEmpty() || text.length > 48 || '\n' in text || text == dismissed) return
    if (text.split(Regex("\\s+")).size > 3) return
    val hit by produceState<WordHit?>(null, text) {
        value = withContext(Dispatchers.IO) {
            val e = Words.engineOrNull() ?: return@withContext null
            val langs = runCatching { e.settingStrings("languages.learning") }.getOrDefault(emptyList())
            var found: WordHit? = null
            for (lang in langs) {
                val card = runCatching { e.wordCard(lang, text, "") }.getOrNull()
                if (card != null) {
                    found = WordHit(lang, text, card)
                    break
                }
            }
            found
        }
    }
    // The lookup keeps the copy before's card until this one's is in: never
    // shown for this text (its Learning mark stuck to the new word).
    val word = hit?.takeIf { it.typed == text } ?: return
    val head = word.card.lemma.ifEmpty { word.card.word }
    var saved by remember(word) { mutableStateOf(word.card.status == WordStatus.LEARNING) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Look.margin, vertical = 4.dp)
            .clip(RoundedCornerShape(Look.radius)).background(Palette.cell)
            .padding(start = Look.inset, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("clip-strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                head, color = Palette.fg, fontSize = Look.bodySize, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            word.card.meanings.firstOrNull()?.let {
                Text(it, color = Palette.dim, fontSize = Look.smallSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (saved) {
            IconAction(LauncherIcons.Check, "Learning", Modifier.testTag("clip-save"), tint = Palette.dim, onClick = null)
        } else {
            IconAction(LauncherIcons.Add, "Save", Modifier.testTag("clip-save"), tint = Palette.accent) {
                Words.setStatus(ctx, word.lang, head, WordStatus.LEARNING, app.scope)
                saved = true
            }
        }
        IconAction(LauncherIcons.Close, "Dismiss", Modifier.testTag("clip-dismiss"), tint = Palette.faint) {
            dismissed = text
        }
    }
}

/**
 * Carry on in the app used last (owner, 2026-11-14: it only ever offered
 * ccez-tube): Android's usage record when the launcher may read it
 * (`appops set uk.ccez.launcher GET_USAGE_STATS allow`), else the last app
 * opened from here. Read again each time home comes back.
 */
@Composable fun ContinueStrip(showDate: Boolean, resumed: Int, onLaunch: (AppEntry) -> Unit) {
    val app = App.instance
    val ctx = LocalContext.current
    val apps by app.apps.apps.collectAsState()
    val layout by app.layout.data.collectAsState()
    val last by produceState<AppEntry?>(null, apps, resumed) {
        value = withContext(Dispatchers.IO) { LastApp.find(ctx, apps) }
    }
    val entry = last?.takeUnless { it.key in layout.privateApps || it.key in layout.hidden }
    val date = if (showDate) rememberHomeTime(resumed).toLocalDate() else null
    DateAndLastApp(date, entry, onLaunch)
}

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

/** The date is read-only. Only the app side can launch anything. */
@Composable internal fun DateAndLastApp(date: LocalDate?, entry: AppEntry?, onLaunch: (AppEntry) -> Unit) {
    if (entry == null && date == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Look.margin, vertical = 4.dp)
            .clip(RoundedCornerShape(Look.radius)).background(Palette.cell).testTag("date-and-app"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (date != null) {
            BoxWithConstraints(Modifier.weight(1f).testTag("home-date")) {
                val showIcon = maxWidth >= 54.dp + with(LocalDensity.current) { 98.sp.toDp() }
                Row(
                    Modifier.heightIn(min = Look.field).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showIcon) Icon(LauncherIcons.Calendar, null, Modifier.size(21.dp), tint = Palette.accent)
                    Text(remember(date) { shortDate.format(date) }, color = Palette.fg, fontSize = 15.sp,
                        fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (entry != null) {
            if (date != null) Spacer(Modifier.size(1.dp, 24.dp).background(Palette.line))
            Row(
                Modifier.weight(1f).testTag("continue-strip")
                    .clickable(role = Role.Button, onClickLabel = "Reopen app") { onLaunch(entry) }
                    .heightIn(min = Look.field).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIconImage(entry, Modifier.size(25.dp))
                Text(AppNames.nameFor(entry), color = Palette.fg, fontSize = 15.sp, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(LauncherIcons.Forward, null, Modifier.size(20.dp), tint = Palette.accent)
            }
        }
    }
}

/** The app used last, among the launchable ones (never this launcher or the keyboard). */
object LastApp {
    private val skip = setOf("uk.ccez.launcher", "uk.ccez.keys", "com.android.systemui", "com.sec.android.app.launcher")

    fun remember(ctx: android.content.Context, pkg: String) {
        ctx.getSharedPreferences("continue", android.content.Context.MODE_PRIVATE).edit().putString("last", pkg).apply()
    }

    fun find(ctx: android.content.Context, apps: List<AppEntry>): AppEntry? {
        val mine = apps.filter { !it.otherProfile && it.id.pkg !in skip }
        val byPkg = mine.associateBy { it.id.pkg }
        used(ctx, byPkg.keys)?.let { pkg -> byPkg[pkg]?.let { return it } }
        val opened = ctx.getSharedPreferences("continue", android.content.Context.MODE_PRIVATE).getString("last", null)
        return opened?.let { byPkg[it] }
    }

    /**
     * The newest package in [resumed] (oldest first) that has a drawer
     * entry: Recents, permission dialogs and the share sheet come to the
     * front too and would hide the app under them (review 2026-11-14).
     */
    fun lastLaunchable(resumed: List<String>, launchable: Set<String>): String? =
        resumed.lastOrNull { it in launchable && it !in skip }

    /**
     * The last launchable app brought to the front in the past six hours,
     * from Android's usage record; null without access or with none.
     * Six hours, not days: this runs on every return to home.
     */
    private fun used(ctx: android.content.Context, launchable: Set<String>): String? = runCatching {
        if (!usageAccess(ctx)) return null
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 6 * 3600_000L, now)
        val e = android.app.usage.UsageEvents.Event()
        val resumed = ArrayList<String>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) resumed.add(e.packageName)
        }
        lastLaunchable(resumed, launchable)
    }.getOrNull()
}

/** The Ask field: answered on home by ccez-llm's AskService (Ask.kt), else through its `ccez-llm://send?text=` link. */
@Composable fun LlmAskStrip(modifier: Modifier, homePresses: Int, tools: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val turns by Ask.turns.collectAsState()
    AskInput(modifier, homePresses, turns.any { !it.done }, turns.isEmpty(), tools) { question ->
        if (Ask.send(ctx, question)) true else runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("ccez-llm://send?text=${Uri.encode(question)}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            App.instance.launcherLog.log("warn", "llm-ask-failed", "error" to it.javaClass.simpleName, "chars" to question.length)
        }.isSuccess
    }
}

/**
 * The latest copy, read only when something new was copied: Android says
 * "ccez-launcher pasted from your clipboard" on every read, and home came
 * back many times a minute (2026-11-11). The clip's description (its time,
 * its kind) is read freely; the text only once per copy, and never what
 * isn't text.
 */
private object LastCopy {
    var text = ""
    private var seen = -1L

    fun read(ctx: android.content.Context): String {
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return ""
        val desc = cm.primaryClipDescription ?: return "".also { text = ""; seen = -1L }
        val at = desc.timestamp
        if (at == seen) return text
        seen = at
        text = if (desc.hasMimeType("text/*")) {
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
        } else {
            ""
        }
        return text
    }
}
