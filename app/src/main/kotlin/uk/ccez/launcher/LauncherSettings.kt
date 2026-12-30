package uk.ccez.launcher

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every launcher setting in one JSON file the app watches
 * (files/launcher/settings.json), so agents run the launcher from outside
 * (`scripts/launcher.ts get|set`, through Control). One table here,
 * like the core's Settings: a new setting shows up in the settings
 * screen, the schema and the CLI at once.
 */
object SettingDefs {
    sealed class Kind {
        data object Bool : Kind()
        data class IntRange(val min: Int, val max: Int) : Kind()
        data object Text : Kind()
        data object Languages : Kind()
        data object Accent : Kind()
    }

    /**
     * [label] is what the settings screen shows: a few words, no helper
     * line under it (owner's rule). [about] is for agents only (`launcher
     * schema`).
     */
    data class Def(val key: String, val kind: Kind, val default: Any, val label: String, val about: String)

    // Launcher supports the core's study languages in their usual order.
    val studyLanguages = "fr de es zh ja ko pt ar hi ru pl id tr it no cs el fa th vi ro bg hu hy".split(" ")
    const val REVIEW_LANGUAGES = "words.review_languages"
    const val ACCENT = "home.accent"

    val accent = Def(ACCENT, Kind.Accent, "blue", "Accent", "Highlights words and controls on Home and Arabic and Hindi letters on the lock screen.")
    val rows = listOf(
        Def("home.clock", Kind.Bool, true, "Clock", "The clock and date on home."),
        Def("home.draw", Kind.Bool, true, "Sketchpad button", "Show the button beside Ask that switches between word review and drawing."),
        Def("search.apps_only", Kind.Bool, true, "Search apps only", "Turn off to include sums, conversions and Android settings pages."),
        Def("drawer.by_use", Kind.Bool, true, "Drawer by use", "The drawer puts apps used lately and often first, rarely used ones last, never used ones last in A–Z (off: A–Z). From Android's usage record when allowed (`appops set uk.ccez.launcher GET_USAGE_STATS allow`), else launches from here."),
        Def("hidden.biometric", Kind.Bool, false, "Fingerprint for Private", "Ask for a fingerprint before showing the Private page."),
        Def("gestures.notifications", Kind.Bool, true, "Swipe down for notifications", "Swipe down on home pulls the notifications down."),
        Def("gestures.double_tap_lock", Kind.Bool, false, "Double-tap to lock", "Double-tap on home locks (needs the accessibility service on)."),
        Def("words.count", Kind.IntRange(0, 12), 4, "Review batch size", "How many due words to request for app gates and the screen command. Zero also turns off home review."),
        Def(REVIEW_LANGUAGES, Kind.Languages, JSONArray(listOf("fr")), "Review languages",
            "Languages for Home, app gates and the screen command. Choose language codes or use [] to pause reviews."),
        Def("words.app_name_langs", Kind.Bool, false, "Translated app names", "App names in the learning languages (Stage 5)."),
        Def("words.clock_lang", Kind.Bool, false, "Clock in words", "The clock written out in a learning language (Stage 5)."),
        Def("updates.self", Kind.Bool, false, "Self-update", "The launcher installs releases itself from GitHub."),
        Def("words.server", Kind.Text, "", "Words server", "The Words server, shared with the keyboard. Empty: words stay on the phone."),
        Def("ask.reset_minutes", Kind.IntRange(1, 60), 5, "Ask resets after (min)", "Minutes without activity before the Ask panel on home clears (LLM keeps the thread)."),
        Def("dash.server", Kind.Text, "", "Status server", "z's status feed (Dash) over the tailnet, for home's status strip: machines, jobs, games, a rebuild button. Empty: no strip."),
    )

    val ALL = listOf(accent) + rows
    fun def(key: String): Def? = ALL.firstOrNull { it.key == key }

    /** Checked value for [def] from a JSON value, or an error saying why not. */
    fun checked(def: Def, v: Any?): Any {
        return when (val k = def.kind) {
            Kind.Accent -> {
                require(v is String && v in Palette.accents) { "Choose one of ${Palette.accents.keys.joinToString()}" }
                v
            }
            Kind.Bool -> v as? Boolean ?: error("${def.key} takes true or false")
            is Kind.IntRange -> {
                val n = (v as? Number)?.toInt() ?: error("${def.key} takes a number from ${k.min} to ${k.max}")
                require(n in k.min..k.max) { "${def.key} takes a number from ${k.min} to ${k.max}" }
                n
            }
            Kind.Languages -> {
                require(v is JSONArray && v.length() <= studyLanguages.size) { "Expected a list of review languages" }
                val codes = List(v.length()) { v.getString(it) }
                require(codes.all { it in studyLanguages }) { "Choose supported review languages" }
                JSONArray(studyLanguages.filter { it in codes })
            }
            Kind.Text -> v as? String ?: error("${def.key} takes a string")
        }
    }

    fun schema(): String {
        val a = JSONArray()
        for (d in ALL) {
            val kind: Any = when (val k = d.kind) {
                Kind.Accent -> JSONObject().put("enum", JSONArray(Palette.accents.keys))
                Kind.Bool -> "bool"
                is Kind.IntRange -> JSONObject().put("int", JSONArray().put(k.min).put(k.max))
                Kind.Languages -> JSONObject().put("languages", JSONArray(studyLanguages))
                Kind.Text -> "string"
            }
            a.put(JSONObject().put("key", d.key).put("kind", kind).put("default", d.default).put("about", d.about))
        }
        return a.toString(2)
    }

    /** A whole settings object checked key by key (backup restore uses this first). */
    fun validated(o: JSONObject): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            // Older backups may contain retired settings, including the first-N language limit.
            if (key == "search.contacts" || key == "words.langs") continue
            val d = def(key) ?: error("no setting called $key; `launcher schema` lists them")
            out[key] = checked(d, o.get(key))
        }
        return out
    }
}

class LauncherSettings(dir: File, private val log: LauncherLog, private val onAccent: (String) -> Unit = {}) {
    private val file = File(dir, "settings.json")
    /**
     * Held here: a FileObserver nobody references is collected and stops
     * watching. Declared before init, which sets it.
     */
    private var observer: android.os.FileObserver? = null
    private val values = HashMap<String, Any>()

    /** Bumped on every change, from the screen, `launcher set` or the file itself. */
    val version = MutableStateFlow(0)

    init {
        load()
        watch()
    }

    @Synchronized fun get(key: String): Any {
        val d = SettingDefs.def(key) ?: error("no setting called $key; `launcher schema` lists them")
        return values[key] ?: d.default
    }

    /** One setting as JSON, as `launcher get <key>` shows it. */
    fun getJson(key: String): String {
        val v = get(key)
        return if (v is String) JSONObject.quote(v) else v.toString()
    }

    fun reviewLanguages(): List<String> {
        val codes = get(SettingDefs.REVIEW_LANGUAGES) as JSONArray
        return List(codes.length()) { codes.getString(it) }
    }

    fun bool(key: String): Boolean = get(key) as Boolean
    fun number(key: String): Int = (get(key) as Number).toInt()

    /** Sets one setting from JSON (`true`, `4`); a bare word is a string. Returns it as stored. */
    @Synchronized fun set(key: String, jsonValue: String): String {
        val d = SettingDefs.def(key) ?: error("no setting called $key; `launcher schema` lists them")
        // A text setting given bare is taken whole: JSON would read "https://z:8454" as "https".
        val parsed: Any = if (d.kind == SettingDefs.Kind.Text && !jsonValue.trimStart().startsWith("\"")) jsonValue
            else runCatching { org.json.JSONTokener(jsonValue).nextValue() }.getOrDefault(jsonValue)
        val v = SettingDefs.checked(d, parsed)
        persist(values + (key to v))
        log.log("info", "setting", "key" to key)
        return if (v is String) JSONObject.quote(v) else v.toString()
    }

    @Synchronized fun replaceAll(checkedValues: Map<String, Any>) {
        persist(checkedValues)
    }

    private fun persist(next: Map<String, Any>) {
        writeSafely(file, encode(next))
        values.clear()
        values.putAll(next)
        onAccent(get(SettingDefs.ACCENT) as String)
        version.value += 1
    }

    @Synchronized fun toJson(): String = encode(values)

    private fun encode(source: Map<String, Any>): String {
        val o = JSONObject()
        for (d in SettingDefs.ALL) o.put(d.key, source[d.key] ?: d.default)
        return o.toString(2)
    }

    @Synchronized private fun load() {
        values.clear()
        val text = runCatching { file.readText() }.getOrNull()
        if (!text.isNullOrBlank()) {
            val o = runCatching { JSONObject(text) }.getOrNull()
            if (o != null) {
                for (d in SettingDefs.ALL) {
                    if (o.has(d.key)) runCatching { values[d.key] = SettingDefs.checked(d, o.get(d.key)) }
                }
            } else {
                log.log("warn", "settings-bad-file")
            }
        }
        onAccent(get(SettingDefs.ACCENT) as String)
    }


    private fun watch() {
        runCatching {
            val flags = android.os.FileObserver.CLOSE_WRITE or android.os.FileObserver.MOVED_TO
            @Suppress("DEPRECATION")
            val w = object : android.os.FileObserver(file.parentFile, flags) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == file.name) {
                        load()
                        version.value += 1
                    }
                }
            }
            w.startWatching()
            observer = w
        }
    }
}
