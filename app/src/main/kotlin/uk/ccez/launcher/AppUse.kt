package uk.ccez.launcher

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Scene Viewer can briefly resume as Android returns home. It shares the
// Google app's package, but reopening that package would open Search.
internal fun isAppVisit(pkg: String, activity: String?): Boolean =
    pkg != "com.google.android.googlequicksearchbox" || activity != "com.google.android.apps.search.sceneviewer.ViewerActivity"

/**
 * How the drawer ranks apps by use (owner, 2026-12-03: "the apps that I
 * most recently use to hover the top of my app drawer and apps I rarely use
 * to go to the bottom"). Each time an app came to the front counts, worth
 * half as much a day later: an app used today or every day sits near the
 * top, one last used weeks ago near the bottom, one never used at the
 * bottom with the rest in A–Z. Pure, so it's tested without Android.
 */
object UseRank {
    const val DAY_MS = 24 * 3600_000L
    const val HALF_LIFE_MS = DAY_MS
    /** Times older than this are dropped. */
    const val WINDOW_MS = 14 * DAY_MS
    /** Back in the app within this of its last counted time: the same visit. */
    const val SAME_VISIT_MS = 60_000L

    /** [pkg] came to the front at [at]; counted unless it's the same visit. */
    fun add(opens: MutableMap<String, MutableList<Long>>, pkg: String, at: Long) {
        val list = opens.getOrPut(pkg) { ArrayList() }
        val last = list.lastOrNull()
        if (last != null && at - last < SAME_VISIT_MS) return
        list.add(at)
    }

    fun prune(opens: MutableMap<String, MutableList<Long>>, now: Long) {
        val cutoff = now - WINDOW_MS
        val it = opens.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            e.value.removeAll { t -> t < cutoff }
            if (e.value.isEmpty()) it.remove()
        }
    }

    fun score(times: List<Long>, now: Long): Double =
        times.sumOf { Math.pow(0.5, (now - it).coerceAtLeast(0L).toDouble() / HALF_LIFE_MS) }

    /**
     * [items] (in A–Z) with the most used first; ties, and apps never
     * used, keep their A–Z places among themselves.
     */
    fun <T> ordered(items: List<T>, opens: Map<String, List<Long>>, now: Long, pkg: (T) -> String): List<T> {
        if (opens.isEmpty()) return items
        val scores = HashMap<String, Double>()
        return items.sortedByDescending { item ->
            val p = pkg(item)
            scores.getOrPut(p) { opens[p]?.let { score(it, now) } ?: 0.0 }
        }
    }
}

/** Whether the launcher may read Android's usage record (`appops set uk.ccez.launcher GET_USAGE_STATS allow`). */
fun usageAccess(ctx: Context): Boolean = runCatching {
    val ops = ctx.getSystemService(android.app.AppOpsManager::class.java)
    ops.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName) ==
        android.app.AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

/**
 * When each app came to the front over the past two weeks, for the drawer's
 * order. From Android's usage record when the launcher may read it (apps
 * opened from notifications, links and Recents count too), else from the
 * launches made here, kept on disk. Read again each time home comes back:
 * only what's new since the last read.
 */
class AppUse(private val ctx: Context, private val scope: CoroutineScope, private val log: LauncherLog) {
    /** Package → times it came to the front, oldest first. A new map on every change. */
    val opens = MutableStateFlow<Map<String, List<Long>>>(emptyMap())
    /** The first read is in. */
    val loaded = MutableStateFlow(false)

    private val lock = Mutex()
    private val prefs by lazy { ctx.getSharedPreferences("use", Context.MODE_PRIVATE) }
    private val map = HashMap<String, MutableList<Long>>()
    /** Which source [map] holds: null before the first read. */
    private var fromRecord: Boolean? = null
    /** The usage record read up to here, and the app in front then. */
    private var readTo = 0L
    private var front: String? = null

    fun refresh() {
        scope.launch(Dispatchers.IO) { lock.withLock { read() } }
    }

    /**
     * A launch from here: counted at once (the record shows it a moment
     * later as the same visit), and kept on disk whether or not the record
     * is read, in case access goes.
     */
    fun launched(pkg: String) {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                val now = System.currentTimeMillis()
                val here = loadHere()
                UseRank.add(here, pkg, now)
                UseRank.prune(here, now)
                saveHere(here)
                if (fromRecord != null) {
                    UseRank.add(map, pkg, now)
                    publish()
                }
            }
        }
    }

    private fun read() {
        val started = System.nanoTime()
        val now = System.currentTimeMillis()
        val record = usageAccess(ctx)
        val first = fromRecord != record
        if (first) {
            map.clear()
            readTo = 0L
            front = null
            if (!record) map.putAll(loadHere())
            fromRecord = record
        }
        if (record) readRecord(now)
        UseRank.prune(map, now)
        publish()
        loaded.value = true
        if (first) {
            log.log(
                "info", "use",
                "from" to if (record) "usage record" else "launches here",
                "apps" to map.size,
                "ms" to (System.nanoTime() - started) / 1_000_000,
            )
        }
    }

    private fun readRecord(now: Long) {
        runCatching {
            val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java) ?: return
            val from = if (readTo == 0L) now - UseRank.WINDOW_MS else readTo
            val events = usm.queryEvents(from, now) ?: return
            val e = android.app.usage.UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType != android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) continue
                val pkg = e.packageName ?: continue
                if (!isAppVisit(pkg, e.className)) continue
                // One app's screens one after another: one visit.
                if (pkg != front && pkg != ctx.packageName) UseRank.add(map, pkg, e.timeStamp)
                front = pkg
            }
            readTo = now
        }.onFailure { log.log("warn", "use-read-failed", "error" to it.javaClass.simpleName) }
    }

    private fun publish() {
        opens.value = map.mapValues { it.value.toList() }
    }

    /** Launches made here, as `pkg time` lines. */
    private fun loadHere(): HashMap<String, MutableList<Long>> {
        val out = HashMap<String, MutableList<Long>>()
        prefs.getString("here", null)?.lineSequence()?.forEach { line ->
            val sp = line.lastIndexOf(' ')
            if (sp <= 0) return@forEach
            val t = line.substring(sp + 1).toLongOrNull() ?: return@forEach
            out.getOrPut(line.substring(0, sp)) { ArrayList() }.add(t)
        }
        out.values.forEach { it.sort() }
        return out
    }

    private fun saveHere(here: Map<String, List<Long>>) {
        val text = here.entries.joinToString("\n") { (pkg, times) -> times.joinToString("\n") { "$pkg $it" } }
        prefs.edit().putString("here", text).apply()
    }
}
