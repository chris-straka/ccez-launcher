package uk.ccez.launcher

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/** The few settings, on the phone. Agents set the same ones over adb. */
@Composable fun SettingsScreen(
    onBack: () -> Unit,
    onSetHome: () -> Unit,
    onAddWidget: () -> Unit = {},
    onMyApps: () -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val app = App.instance
    val ctx = LocalContext.current
    val tick by app.settings.version.collectAsState()
    val resumed = rememberResumeTick()
    val isHome = remember(tick, resumed) { app.apps.isDefaultHome() }
    val lockReady = remember(tick, resumed) { LockService.enabled(ctx) }
    var hiddenExamples by remember { mutableStateOf(LockVocabulary.hiddenExamples) }
    var credits by remember { mutableStateOf(false) }
    if (credits) AlertDialog(onDismissRequest = { credits = false }, containerColor = Palette.raised,
        title = { Text("Dictionary credits", color = Palette.fg) },
        text = {
            Text("Wiktionary contributors via kaikki.org\nJMdict (EDRDG)\nCC-CEDICT (MDBG)\n\nCC BY-SA 4.0",
                color = Palette.label)
        },
        confirmButton = { TextButton(onClick = { credits = false }) { Text("Close", color = Palette.accent) } },
    )

    Column(Modifier.fillMaxSize().background(Palette.bg).testTag("settings")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(LauncherIcons.Back, "Home", Modifier.testTag("settings-back"), tint = Palette.fg, onClick = onBack)
            Text("Settings", color = Palette.fg, fontSize = 20.sp, modifier = Modifier.padding(start = 4.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = SettingDefs.ACCENT) {
                SettingRow(SettingDefs.accent, tick)
            }
            item {
                SettingAction(
                    "Home app",
                    if (isHome) "This launcher" else "Not this launcher",
                    "setting-home",
                ) { onSetHome() }
            }
            item {
                SettingAction("My apps", "Open apps, check versions and services", "setting-my-apps", onMyApps)
            }
            item {
                SettingAction(ctx.getString(R.string.letter_wallpaper), "Tap Ask after unlocking to hear or mark the last word known.", "setting-letters") {
                    chooseLetterWallpaper(ctx)
                }
                if (hiddenExamples.isNotEmpty()) {
                    SettingAction("Restore hidden examples", "Show all built-in lock screen examples again.", "restore-lock-examples") {
                        LockVocabulary.hiddenExamples = emptySet()
                        hiddenExamples = emptySet()
                        lastLockWord.recent?.takeIf { it.card.savedWord == null }?.resetExample()
                    }
                }
            }
            items(SettingDefs.rows, key = { it.key }) { def ->
                SettingRow(def, tick)
            }
            item {
                SettingAction(
                    "Lock service",
                    if (lockReady) "On" else "Off",
                    "setting-lock-service",
                ) {
                    runCatching {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            item {
                SettingAction("Add widget", "", "setting-widget") {
                    onAddWidget()
                }
            }
            item {
                SettingAction("Check for update", "", "setting-update") {
                    Updater.force(ctx)
                }
            }
            item {
                SettingAction("Dictionary credits", "", "setting-dictionaries") { credits = true }
            }
            item {
                Text(
                    BuildConfig.VERSION_NAME,
                    color = Palette.faint,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable private fun SettingAction(title: String, sub: String, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp).testTag(tag),
    ) {
        Text(title, color = Palette.fg, fontSize = 16.sp)
        if (sub.isNotBlank()) Text(sub, color = Palette.dim, fontSize = 13.sp)
    }
}

@Composable private fun SettingRow(def: SettingDefs.Def, tick: Int) {
    val app = App.instance
    fun commit(value: String) {
        try {
            app.settings.set(def.key, value)
        } catch (_: Exception) {
            android.widget.Toast.makeText(app, "Couldn’t save this setting", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        app.settingsChanged()
    }
    if (def.kind == SettingDefs.Kind.Accent) {
        val current = remember(tick) { app.settings.get(def.key) }
        Row(Modifier.widthIn(max = 380.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .selectableGroup().testTag("setting:${def.key}")) {
            for ((name, color) in Palette.accents) {
                val active = current == name
                Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                    .selectable(active, role = Role.RadioButton) { if (!active) commit(name) }
                    .semantics { contentDescription = "${name.replaceFirstChar { it.uppercase() }} accent" }
                    .testTag("accent:$name"), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(32.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                        if (active) Icon(LauncherIcons.Check, null, Modifier.size(21.dp), tint = Palette.bg)
                    }
                }
            }
        }
        return
    }
    if (def.kind == SettingDefs.Kind.Languages) {
        ReviewLanguageFlags(def.label, remember(tick) { app.settings.reviewLanguages() }) { code ->
            val current = app.settings.reviewLanguages()
            commit(JSONArray(if (code in current) current - code else current + code).toString())
        }
        return
    }
    if (def.kind == SettingDefs.Kind.Text) {
        var text by androidx.compose.runtime.remember(tick, def.key) {
            androidx.compose.runtime.mutableStateOf(app.settings.get(def.key) as String)
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("setting:${def.key}"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(def.label, color = Palette.fg, fontSize = 16.sp)
            // Saved on Done and when the field loses focus (backing out
            // of it dropped the edit, review 2026-11-14).
            fun save() {
                val v = text.trim()
                if (v == app.settings.get(def.key)) return
                commit(org.json.JSONObject.quote(v))
            }
            // And when Settings goes (Back, or the home button, which shows
            // home): a focused field never hears it lost focus then.
            val saveNow by androidx.compose.runtime.rememberUpdatedState { save() }
            androidx.compose.runtime.DisposableEffect(def.key) { onDispose { saveNow() } }
            var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged {
                    if (focused && !it.isFocused) save()
                    focused = it.isFocused
                },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { save() }),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Palette.fg,
                    unfocusedTextColor = Palette.fg,
                    focusedBorderColor = Palette.dim,
                    unfocusedBorderColor = Palette.line,
                    cursorColor = Palette.accent,
                ),
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("setting:${def.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(def.label, color = Palette.fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
        when (val k = def.kind) {
            SettingDefs.Kind.Bool -> {
                val v = remember(tick, def.key) { app.settings.bool(def.key) }
                Switch(
                    checked = v,
                    onCheckedChange = { commit(it.toString()) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Palette.bg,
                        checkedTrackColor = Palette.accent,
                        uncheckedThumbColor = Palette.dim,
                        uncheckedTrackColor = Palette.cell,
                    ),
                )
            }
            is SettingDefs.Kind.IntRange -> {
                val v = remember(tick, def.key) { app.settings.number(def.key) }
                IconAction(
                    LauncherIcons.Remove, "Fewer", Modifier.testTag("less:${def.key}"),
                    tint = if (v > k.min) Palette.accent else Palette.faint,
                    onClick = if (v > k.min) ({ commit((v - 1).toString()) }) else null,
                )
                Text(v.toString(), color = Palette.fg, fontSize = 16.sp)
                IconAction(
                    LauncherIcons.Add, "More", Modifier.testTag("more:${def.key}"),
                    tint = if (v < k.max) Palette.accent else Palette.faint,
                    onClick = if (v < k.max) ({ commit((v + 1).toString()) }) else null,
                )
            }
            SettingDefs.Kind.Text, SettingDefs.Kind.Languages, SettingDefs.Kind.Accent -> Unit
        }
    }
}

/** The ROLE_HOME ask, or the settings page on old Android. */
fun requestHomeRole(ctx: Context) {
    val app = App.instance
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
            !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        ) {
            runCatching {
                ctx.startActivity(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME))
                return
            }
        }
    }
    runCatching { ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { app.launcherLog.log("warn", "home-role-failed", "error" to it.toString()) }
}

/** Same flags, order and one-tap filtering as Keys' Preview setting. */
@Composable internal fun ReviewLanguageFlags(title: String, chosen: List<String>, toggle: (String) -> Unit) {
    val ctx = LocalContext.current
    val labels = remember {
        val data = ctx.assets.open("languages.json").bufferedReader().use { JSONObject(it.readText()) }
        val rows = data.getJSONArray("languages")
        (0 until rows.length()).associate {
            val row = rows.getJSONArray(it)
            row.getString(0) to (row.getString(1) to row.getString(3))
        }
    }
    val shape = RoundedCornerShape(10.dp)
    val flagSize = with(LocalDensity.current) { 22.dp.toSp() }
    Column(Modifier.fillMaxWidth().testTag("setting:${SettingDefs.REVIEW_LANGUAGES}")
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = Palette.fg, fontSize = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
        for (row in SettingDefs.studyLanguages.chunked(6)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (code in row) {
                    val (name, flag) = labels.getValue(code)
                    val on = code in chosen
                    Box(Modifier.weight(1f).height(44.dp).clip(shape)
                        .background(if (on) Palette.accent.copy(alpha = 0.20f) else Palette.bg)
                        .border(1.dp, if (on) Palette.accent else Palette.line, shape)
                        .toggleable(on, role = Role.Checkbox) { toggle(code) }
                        .semantics { contentDescription = name }.testTag("review-language:$code"),
                        contentAlignment = Alignment.Center) {
                        Text(flag, fontSize = flagSize, modifier = Modifier.alpha(if (on) 1f else 0.38f))
                    }
                }
            }
        }
    }
}
