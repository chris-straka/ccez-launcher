package uk.ccez.launcher

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** An app on any profile, as stored: package, activity, user serial. */
data class AppId(val pkg: String, val cls: String, val user: Long) {
    fun key(): String = "$pkg/$cls@$user"

    companion object {
        fun parse(s: String): AppId {
            val at = s.lastIndexOf('@')
            require(at > 0) { "bad app id: $s" }
            val user = s.substring(at + 1).toLongOrNull() ?: throw IllegalArgumentException("bad app id: $s")
            val slash = s.indexOf('/')
            require(slash > 0) { "bad app id: $s" }
            return AppId(s.substring(0, slash), s.substring(slash + 1, at), user)
        }
    }
}

/** One slot on home: an app, a pinned shortcut, or a folder. */
sealed class Pin {
    data class App(val id: AppId) : Pin()
    data class Shortcut(val pkg: String, val shortcutId: String, val user: Long, val label: String) : Pin()
    data class FolderRef(val folderId: String) : Pin()

    fun toJson(): JSONObject = when (this) {
        is App -> JSONObject().put("t", "app").put("pkg", id.pkg).put("cls", id.cls).put("user", id.user)
        is Shortcut -> JSONObject().put("t", "shortcut").put("pkg", pkg).put("id", shortcutId).put("user", user).put("label", label)
        is FolderRef -> JSONObject().put("t", "folder").put("id", folderId)
    }

    companion object {
        fun parse(o: JSONObject): Pin = when (val t = o.getString("t")) {
            "app" -> App(AppId(o.getString("pkg"), o.getString("cls"), o.optLong("user")))
            "shortcut" -> Shortcut(o.getString("pkg"), o.getString("id"), o.optLong("user"), o.optString("label"))
            "folder" -> FolderRef(o.getString("id"))
            else -> error("bad pin type: $t")
        }
    }
}

data class Folder(val id: String, var name: String, val items: MutableList<Pin>)

/** A hosted widget (Stage 6): its system id and provider, in home order. */
data class WidgetEntry(val appWidgetId: Int, val pkg: String, val cls: String) {
    fun toJson(): JSONObject =
        JSONObject().put("id", appWidgetId).put("pkg", pkg).put("cls", cls)

    companion object {
        fun parse(o: JSONObject): WidgetEntry =
            WidgetEntry(o.getInt("id"), o.getString("pkg"), o.getString("cls"))
    }
}

/**
 * The layout as one JSON file (files/launcher/layout.json): pins in
 * order, folders, apps below the drawer divider, Private, word gates
 * and widgets. Validated whole before a restore writes anything.
 */
data class LayoutData(
    val pins: MutableList<Pin> = mutableListOf(),
    val folders: MutableMap<String, Folder> = mutableMapOf(),
    val hidden: MutableSet<String> = mutableSetOf(),
    val gates: MutableSet<String> = mutableSetOf(),
    var nextFolder: Int = 1,
    val widgets: MutableList<WidgetEntry> = mutableListOf(),
    val privateApps: MutableSet<String> = mutableSetOf(),
) {
    /** A copy whose lists and folders can change without touching this one. */
    fun copyDeep(): LayoutData = LayoutData(
        pins.toMutableList(),
        folders.mapValues { (_, f) -> Folder(f.id, f.name, f.items.toMutableList()) }.toMutableMap(),
        hidden.toMutableSet(),
        gates.toMutableSet(),
        nextFolder,
        widgets.toMutableList(),
        privateApps.toMutableSet(),
    )

    fun toJson(): String {
        val o = JSONObject()
        o.put("pins", JSONArray().apply { pins.forEach { put(it.toJson()) } })
        val fs = JSONObject()
        for ((id, f) in folders) {
            fs.put(id, JSONObject().put("name", f.name)
                .put("items", JSONArray().apply { f.items.forEach { put(it.toJson()) } }))
        }
        o.put("folders", fs)
        o.put("hidden", JSONArray(hidden.toList()))
        o.put("private", JSONArray(privateApps.toList()))
        o.put("gates", JSONArray(gates.toList()))
        o.put("nextFolder", nextFolder)
        o.put("widgets", JSONArray().apply { widgets.forEach { put(it.toJson()) } })
        return o.toString(2)
    }

    companion object {
        /** Throws on anything not shaped like a layout (restore relies on it). */
        fun parse(text: String): LayoutData = parse(JSONObject(text))

        fun parse(o: JSONObject, legacyLocked: Boolean = false): LayoutData {
            val d = LayoutData()
            val pins = o.optJSONArray("pins") ?: JSONArray()
            for (i in 0 until pins.length()) d.pins.add(Pin.parse(pins.getJSONObject(i)))
            val folders = o.optJSONObject("folders") ?: JSONObject()
            val fkeys = folders.keys()
            while (fkeys.hasNext()) {
                val id = fkeys.next()
                val fo = folders.getJSONObject(id)
                val items = mutableListOf<Pin>()
                val arr = fo.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val p = Pin.parse(arr.getJSONObject(i))
                    require(p !is Pin.FolderRef) { "a folder in a folder" }
                    items.add(p)
                }
                d.folders[id] = Folder(id, fo.optString("name"), items)
            }
            // A pin pointing at a folder that isn't there is a bad file.
            for (p in d.pins) {
                if (p is Pin.FolderRef) require(d.folders.containsKey(p.folderId)) { "pin for missing folder ${p.folderId}" }
            }
            fun readKeys(field: String, into: MutableSet<String>) {
                if (!o.has(field)) return
                val keys = o.getJSONArray(field)
                for (i in 0 until keys.length()) {
                    val key = keys.getString(i)
                    AppId.parse(key)
                    into.add(key)
                }
            }
            // A locked legacy page must not become searchable on upgrade or restore.
            readKeys("private", d.privateApps)
            readKeys("hidden", if (legacyLocked && !o.has("private")) d.privateApps else d.hidden)
            require(d.hidden.none { it in d.privateApps }) { "an app in both Hidden and Private" }
            // Old Hide removed the app pin but could leave shortcuts on home.
            if (d.privateApps.isNotEmpty()) LayoutOps.removePrivatePins(d)
            readKeys("gates", d.gates)
            d.nextFolder = o.optInt("nextFolder", 1).coerceAtLeast(1)
            val widgets = o.optJSONArray("widgets") ?: JSONArray()
            for (i in 0 until widgets.length()) d.widgets.add(WidgetEntry.parse(widgets.getJSONObject(i)))
            return d
        }
    }
}

class LayoutStore(
    dir: File,
    private val log: LauncherLog,
    private val legacyLocked: Boolean = false,
    private val onSaveFailure: () -> Unit = {},
) {
    private val file = File(dir, "layout.json")
    /** The layout as it was before the last save: the fallback for a bad file. */
    private val backup = File(dir, "layout.json.bak")

    /** True when no usable layout was there (first run, or nothing to fall back to): seed the pins. */
    var fresh: Boolean = false
        private set

    private var migrated = false
    val data = MutableStateFlow(load())

    private fun read(f: File): LayoutData {
        val json = JSONObject(f.readText())
        val layout = LayoutData.parse(json, legacyLocked)
        // Persist the choice once so changing the lock later cannot move apps.
        migrated = (layout.privateApps.isNotEmpty() || layout.hidden.isNotEmpty()) && !json.has("private")
        LayoutOps.tidyFolders(layout)
        return layout
    }

    private fun load(): LayoutData {
        if (!file.exists()) {
            fresh = !backup.exists()
            if (fresh) return LayoutData()
        } else {
            try {
                return read(file)
            } catch (e: Exception) {
                // Kept for a look, never overwritten by the next one.
                val bad = File(file.parentFile, "layout.json.bad-${System.currentTimeMillis()}")
                val kept = file.isFile && runCatching { file.renameTo(bad) }.getOrDefault(false)
                log.log("error", "layout-bad-file", "cause" to e.javaClass.simpleName,
                    "kept" to if (kept) bad.name else file.name)
            }
        }
        if (!backup.exists()) {
            fresh = true
            return LayoutData()
        }
        return try {
            read(backup).also { log.log("warn", "layout-from-backup") }
        } catch (e: Exception) {
            log.log("error", "layout-bad-backup", "error" to e.toString())
            fresh = true
            LayoutData()
        }
    }

    private fun save(d: LayoutData) {
        // Never replace a usable fallback with an unreadable primary. A failed
        // backup or quarantine must leave the original intact for the next try.
        if (file.exists()) {
            val text = file.readText()
            if (runCatching { LayoutData.parse(text) }.isSuccess) {
                writeSafely(backup, text)
            } else {
                val recovery = File(file.parentFile, "layout.json.bad-${java.util.UUID.randomUUID()}")
                java.nio.file.Files.copy(file.toPath(), recovery.toPath())
            }
        }
        writeSafely(file, d.toJson())
    }

    // Saves run on their own thread: update() is called from a pin drop and
    // the menus on the main thread, and a save is a read and two fsynced
    // writes (review 2026-11-14). One thread keeps them in order; changes
    // that come faster than the disk are written once, as the latest.
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "layout-save").apply { isDaemon = true }
    }
    private val queued = Any()
    private var pending: LayoutData? = null
    @Volatile private var failed: Exception? = null

    init {
        if (migrated) queueSave(data.value)
    }

    private fun queueSave(d: LayoutData) {
        val start = synchronized(queued) {
            val idle = pending == null
            pending = d
            idle
        }
        if (start) writer.execute {
            val next = synchronized(queued) { pending.also { pending = null } } ?: return@execute
            try {
                save(next)
                failed = null
            } catch (e: Exception) {
                val report = failed == null
                failed = e
                runCatching { log.log("error", "layout-save-failed", "cause" to e.javaClass.simpleName) }
                if (report) onSaveFailure()
            }
        }
    }

    /** Waits until every change so far is on disk, and throws if the last save failed (off the main thread: agents, restore, tests). */
    fun flush() {
        writer.submit {}.get()
        failed?.let { throw it }
    }

    /** Every change goes through here: mutate a copy's lists, publish, save. */
    @Synchronized fun update(block: (LayoutData) -> Unit) {
        // A copy changed, never the one on screen: changed in place, the old
        // value already held the change, Compose's remember keys saw no
        // difference and the open drawer kept a hidden app (2026-11-11).
        val d = data.value.copyDeep()
        block(d)
        data.value = d
        queueSave(d)
    }

    @Synchronized fun replace(d: LayoutData) {
        data.value = d
        queueSave(d)
    }
}
