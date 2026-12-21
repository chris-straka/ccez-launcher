package uk.ccez.launcher

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class Item(val title: String, val pkg: String, val summary: String, val details: List<String>, val release: String = "")

private fun parseDirectory(body: String): List<Item> {
    val root = JSONObject(body)
    require(root.getInt("schema") == 1)
    val rows = root.getJSONArray("apps")
    return List(rows.length()) { i ->
        val row = rows.getJSONObject(i)
        fun field(k: String) = row.optString(k).takeUnless { it == "null" }.orEmpty()
        Item(row.getString("title"), field("package"), field("summary"), buildList {
            for ((k, label) in listOf("replaces" to "Replaces", "service" to "Service", "backup" to "Backup",
                    "sync" to "Last sync", "gap" to "Limit", "review" to "Reviewed")) {
                if (field(k).isNotBlank()) add("$label · ${field(k)}")
            }
            row.optJSONArray("commands")?.let { commands ->
                repeat(commands.length()) { add(commands.getString(it)) }
            }
        }, field("release"))
    }
}

@Composable fun MyAppsScreen(onBack: () -> Unit, onLaunch: (AppEntry) -> Unit) {
    BackHandler(onBack = onBack)
    val app = App.instance
    val context = LocalContext.current
    val apps by app.apps.apps.collectAsState()
    val layout by app.layout.data.collectAsState()
    val visible = apps.filter { !it.otherProfile && it.key !in layout.hidden && it.key !in layout.privateApps && it.user != app.apps.privateUser }
        .groupBy { it.id.pkg }
    val excluded = apps.filter { it.key in layout.hidden || it.key in layout.privateApps || it.user == app.apps.privateUser }.map { it.id.pkg }.toSet()
    val server = Dash.server()
    var remote by remember(server) { mutableStateOf(emptyList<Item>()) }
    var note by remember(server) { mutableStateOf("Checking directory…") }
    var refresh by remember { mutableIntStateOf(0) }
    val resumed = rememberResumeTick()
    LaunchedEffect(server, refresh, resumed) {
        if (server.isBlank()) {
            note = "On this phone · Set up Dash for the full directory"
            return@LaunchedEffect
        }
        val prefs = context.getSharedPreferences("directory", Context.MODE_PRIVATE)
        val saved = prefs.getString("server", null) == server
        if (saved) remote = runCatching { parseDirectory(prefs.getString("data", "")!!) }.getOrDefault(emptyList())
        val fresh = withContext(Dispatchers.IO) { runCatching { Dash.directory().let { it to parseDirectory(it) } }.getOrNull() }
        if (fresh != null) {
            remote = fresh.second
            prefs.edit().putString("server", server).putString("data", fresh.first).putLong("time", System.currentTimeMillis()).apply()
            note = "Updated just now"
        } else note = if (remote.isEmpty()) "Offline · On this phone" else
            "Offline · Saved " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(prefs.getLong("time", 0)))
    }
    val local = visible.keys.filter { pkg ->
        (pkg.startsWith("uk.ccez.") || pkg == "studio.ccez.app" || pkg == "dev.cstraka.keeps") && remote.none { it.pkg == pkg }
    }.map { pkg -> Item(visible.getValue(pkg).joinToString(" / ") { it.label }, pkg, "", emptyList()) }
    val rows = (remote + local).filter { it.pkg !in excluded || it.pkg in visible }.sortedBy { it.title }
    val versions by produceState<Map<String, String>>(emptyMap(), rows, resumed, apps) {
        value = withContext(Dispatchers.IO) {
            (rows.map { it.pkg } + context.packageName).filter { it.isNotEmpty() }.distinct().mapNotNull { pkg ->
                runCatching { pkg to (context.packageManager.getPackageInfo(pkg, 0).versionName ?: "Installed") }.getOrNull()
            }.toMap()
        }
    }
    val all = if (rows.none { it.pkg == context.packageName }) rows + Item("Launcher", context.packageName, "Home screen and app search", emptyList()) else rows
    Column(Modifier.fillMaxSize().background(Palette.bg).testTag("my-apps").padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction(LauncherIcons.Back, "Settings", tint = Palette.fg, onClick = onBack)
            Text("My apps", color = Palette.fg, fontSize = 22.sp, modifier = Modifier.weight(1f))
            if (server.isNotBlank()) TextButton(onClick = { refresh++ }) { Text("Refresh", color = Palette.fg) }
        }
        Text(note, color = Palette.dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((group, entries) in listOf(
                "On this phone" to all.filter { it.pkg in versions || it.pkg in visible },
                "More Android apps" to all.filter { it.pkg.isNotBlank() && it.pkg !in versions && it.pkg !in visible },
                "Desktop, web and services" to all.filter { it.pkg.isBlank() },
            )) {
                if (entries.isEmpty()) continue
                item { Text(group, color = Palette.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
                items(entries) { row ->
                    var expanded by remember(row) { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().background(Palette.cell, RoundedCornerShape(16.dp))
                        .clickable { expanded = !expanded }.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.title, Modifier.weight(1f), color = Palette.fg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                            Text(versions[row.pkg].orEmpty(), color = Palette.label, fontSize = 13.sp)
                            if (row.details.isNotEmpty()) Text(if (expanded) "  −" else "  +", color = Palette.dim)
                        }
                        if (row.summary.isNotEmpty()) Text(row.summary, color = Palette.label, fontSize = 14.sp)
                        if (row.release.isNotEmpty() && row.release.removePrefix("v") != versions[row.pkg])
                            Text("Published · ${row.release}", color = Palette.dim, fontSize = 13.sp)
                        if (expanded) row.details.forEach { Text(it, color = Palette.label, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
                        if (row.pkg != context.packageName) visible[row.pkg].orEmpty().forEach { entry ->
                            TextButton(onClick = { onLaunch(entry) }) { Text("Open ${entry.label}", color = Palette.fg) }
                        }
                    }
                }
            }
        }
    }
}
