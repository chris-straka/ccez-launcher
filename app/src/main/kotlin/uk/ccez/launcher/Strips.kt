package uk.ccez.launcher

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Carry on in the app used last (owner, 2026-11-14: it only ever offered
 * ccez-tube): Android's usage record when the launcher may read it
 * (`appops set uk.ccez.launcher GET_USAGE_STATS allow`), else the last app
 * opened from here. Read again each time home comes back.
 */
@Composable internal fun rememberLastApp(resumed: Int): AppEntry? {
    val app = App.instance
    val ctx = LocalContext.current
    val apps by app.apps.apps.collectAsState()
    val layout by app.layout.data.collectAsState()
    val last by produceState<AppEntry?>(null, apps, resumed) {
        value = withContext(Dispatchers.IO) { LastApp.find(ctx, apps) }
    }
    return last?.takeUnless { it.key in layout.privateApps || it.key in layout.hidden }
}

private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

/** The date is read-only. Only the app side can launch anything. */
@Composable internal fun DateAndLastApp(
    date: LocalDate?, entry: AppEntry?, word: UnlockedWord? = null, onLaunch: (AppEntry) -> Unit,
) {
    if (entry == null && date == null && word == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Look.margin, vertical = 4.dp).testTag("date-and-app"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bubble = Modifier.weight(1f).clip(RoundedCornerShape(Look.radius)).background(Palette.cell)
        if (word != null) {
            AskLockWord(word, bubble)
        } else if (date != null) {
            BoxWithConstraints(bubble.testTag("home-date"), contentAlignment = Alignment.Center) {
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
            Row(
                bubble.testTag("continue-strip")
                    .clickable(role = Role.Button, onClickLabel = "Reopen app") { onLaunch(entry) }
                    .heightIn(min = Look.field).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                AppIconImage(entry, Modifier.size(25.dp))
                Text(AppNames.nameFor(entry), color = Palette.fg, fontSize = 15.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED && isAppVisit(e.packageName, e.className)) {
                resumed.add(e.packageName)
            }
        }
        lastLaunchable(resumed, launchable)
    }.getOrNull()
}

/** Back can hide the keyboard without clearing focus. Require both to replace the date. */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LlmAskStrip(
    modifier: Modifier, homePresses: Int, draft: AskDraft, date: LocalDate?, lastApp: AppEntry?,
    onLaunch: (AppEntry) -> Unit, tools: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val turns by Ask.turns.collectAsState()
    var focused by remember { mutableStateOf(false) }
    Column(modifier) {
        val word = if (focused && WindowInsets.isImeVisible) lastLockWord.recent else null
        DateAndLastApp(date, lastApp, word, onLaunch)
        AskInput(Modifier.fillMaxWidth().padding(horizontal = Look.margin), homePresses,
            turns.any { !it.done }, turns.isEmpty(), tools, draft,
            onFieldFocus = { focused = it }) { question ->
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
}
