package uk.ccez.launcher

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Swipe up for the drawer. Swipe right for Private, which has its own
 * optional lock and never contributes to the grid or search results.
 */
@Composable fun DrawerScreen(
    onClose: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
) {
    // Back goes one step at a time: out of Private to the list,
    // a typed search cleared (DrawerPage), then closed.
    // The later a handler is added, the sooner it is asked.
    BackHandler(onBack = onClose)
    val pager = rememberPagerState(initialPage = 1, pageCount = { 2 })
    val scope = rememberCoroutineScope()
    BackHandler(enabled = pager.currentPage == 0) { scope.launch { pager.animateScrollToPage(1) } }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage == 0) keyboard?.hide()
    }
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().background(Palette.bg)) { page ->
        if (page == 0) {
            PrivatePage(onLaunch = onLaunch, onMenu = onMenu)
        } else {
            DrawerPage(inFront = pager.currentPage == 1, onClose = onClose, onLaunch = onLaunch, onMenu = onMenu)
        }
    }
}

/** A search result that isn't an app: the answer, and its kind quietly on the right. */
@Composable private fun ResultRow(title: String, sub: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick)
            .padding(horizontal = Look.margin + Look.inset, vertical = 10.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            title, color = Palette.fg, fontSize = Look.bodySize,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (sub.isNotBlank()) Text(sub, color = Palette.faint, fontSize = Look.smallSize, maxLines = 1)
    }
}

/** A sum or a conversion: the answer large, what was asked under it. */
@Composable private fun AnswerRow(answer: String, asked: String, tag: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = Look.margin + Look.inset, vertical = 12.dp).testTag(tag),
    ) {
        Text(answer, color = Palette.fg, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light)
        if (asked.isNotBlank()) Text(asked, color = Palette.faint, fontSize = Look.smallSize)
    }
}

/** An app found by search: its icon on the field's text line, then its name. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable private fun AppResultRow(entry: AppEntry, name: String, onLongClick: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Look.margin + Look.inset, vertical = 8.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("result-app"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AppIconImage(entry, Modifier.size(36.dp))
        Text(
            name, color = Palette.fg, fontSize = Look.bodySize,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (entry.otherProfile) Text("Work", color = Palette.faint, fontSize = Look.smallSize)
    }
}

@Composable private fun DrawerPage(
    /** This page is the one showing (not Private beside it). */
    inFront: Boolean,
    onClose: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
) {
    val app = App.instance
    val ctx = LocalContext.current
    val apps by app.apps.apps.collectAsState()
    val layout by app.layout.data.collectAsState()
    val settingsTick by app.settings.version.collectAsState()
    var query by remember { mutableStateOf("") }
    // Back with a search typed clears it; the next one closes the drawer.
    BackHandler(enabled = inFront && query.isNotEmpty()) { query = "" }
    // Opening the drawer leaves search alone: no focus, no keyboard
    // (owner, 2026-11-12). A tap on the field brings both.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboard?.hide() }

    val privateUser = app.apps.privateUser
    val shownNames by AppNames.shown.collectAsState()
    val byUse = remember(settingsTick) { app.settings.bool("drawer.by_use") }
    // Read once as the drawer opens (home's return read what's new): a list
    // reordered under the finger would also scroll away from its top, since
    // the grid follows its first app by key.
    val opens = remember { app.use.opens.value }
    // Hide moves an app below the divider. Search ranks all drawer
    // apps together, so a hidden exact match can still be launched with Enter.
    val searchable = remember(apps, layout.privateApps, privateUser) {
        apps.filter { it.user != privateUser && it.key !in layout.privateApps }
    }
    val (visible, hidden) = remember(searchable, layout.hidden, byUse) {
        val (main, bottom) = searchable.partition { it.key !in layout.hidden }
        val ordered = if (byUse) UseRank.ordered(main, opens, System.currentTimeMillis()) { it.id.pkg } else main
        ordered to bottom
    }
    fun menu(e: AppEntry) {
        onMenu(MenuTarget.DrawerApp(e, if (e.key in layout.hidden) AppMenu.Place.Hidden else AppMenu.Place.Drawer))
    }
    val appsOnly = remember(settingsTick) { app.settings.bool("search.apps_only") }
    val extras = !appsOnly && query.isNotBlank()
    val calc = if (extras) remember(query) { Calc.eval(query) } else null
    val unit = if (extras) remember(query) { Units.convert(query) } else null
    val settingsHits = if (extras) remember(query) { settingsMatches(query) } else emptyList()
    val wordCard = if (extras) rememberWordCard(query) else null

    // Search finds an app by its usual name or the name shown today.
    val appHits = remember(searchable, query, shownNames) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = normalized(query)
            searchable.mapNotNull { e ->
                val r = listOf(
                    matchRank(e.label, q),
                    matchRank(shownNames[e.key] ?: e.label, q),
                ).filter { it >= 0 }.minOrNull()
                r?.let { it to e }
            }.sortedWith(compareBy({ it.first }, { normalized(it.second.label) })).map { it.second }
        }
    }
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().testTag("drawer")) {
        PillField(
            value = query,
            onValueChange = { query = it },
            placeholder = if (appsOnly) "Search apps" else "Search",
            modifier = Modifier.padding(start = Look.margin, end = Look.margin, top = 12.dp, bottom = 8.dp)
                .testTag("search"),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                appHits.firstOrNull()?.let { first ->
                    onLaunch(first)
                    onClose()
                }
            }),
        )
        val close by rememberUpdatedState(onClose)
        val gridState = rememberLazyGridState()
        if (query.isBlank()) {
            AppGrid(
                visible,
                Modifier.fillMaxSize().drawerSwipeClose(gridState) { close() }.testTag("drawer-grid"),
                state = gridState,
                belowDivider = hidden,
            ) { e, w ->
                AppCell(
                    e,
                    onClick = { onLaunch(e); onClose() },
                    onLongClick = { menu(e) },
                    labelOverride = shownNames[e.key],
                    width = w,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().testTag("search-results"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
            ) {
                if (calc != null) {
                    item {
                        AnswerRow(calc, query.trim(), "result-calc") {
                            clipboard.setText(AnnotatedString(calc))
                            Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                            app.launcherLog.log("info", "search-calc")
                        }
                    }
                }
                if (unit != null) {
                    item {
                        AnswerRow(unit.text, "", "result-unit") {
                            clipboard.setText(AnnotatedString(unit.value + " " + unit.unit))
                            Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
                            app.launcherLog.log("info", "search-unit")
                        }
                    }
                }
                items(appHits, key = { it.key }) { e ->
                    AppResultRow(e, shownNames[e.key] ?: e.label, onLongClick = { menu(e) }) {
                        onLaunch(e)
                        onClose()
                    }
                }
                // Stage 3 word card slots in here (WordCardUi.kt).
                wordCard?.let { wc ->
                    item { WordCardRow(wc) }
                }
                items(settingsHits, key = { it.action }) { p ->
                    ResultRow(p.name, "Settings", "result-settings") {
                        openSettingsPage(ctx, p)
                        onClose()
                    }
                }
            }
        }
    }
}

/** The Private page's lock, when its fingerprint setting is on: opened by a fingerprint, shut again by leaving. */
class PrivateLock {
    var unlocked by mutableStateOf(false)
}

/** Whether the phone can ask for a fingerprint or its screen lock (without either, the space has no lock). */
@Composable private fun rememberCanAuthenticate(): Boolean {
    val ctx = LocalContext.current
    return remember {
        BiometricManager.from(ctx).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
}

@Composable internal fun PrivatePage(
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
    lock: PrivateLock = remember { PrivateLock() },
    canAuthenticate: Boolean = rememberCanAuthenticate(),
) {
    val app = App.instance
    val ctx = LocalContext.current
    val apps by app.apps.apps.collectAsState()
    val layout by app.layout.data.collectAsState()
    val settingsTick by app.settings.version.collectAsState()
    val gateOn = remember(settingsTick) { app.settings.bool("hidden.biometric") }
    // Unlocked only while the launcher stays in front (owner, 2026-12-11):
    // a private app opened, another app, Recents or the screen going off
    // locks it again. It used to stay open as long as the drawer did.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, lock) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) lock.unlocked = false }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val locked = gateOn && canAuthenticate && !lock.unlocked

    fun askFingerprint() {
        val activity = ctx as? FragmentActivity ?: return
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(ctx),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    lock.unlocked = true
                    app.launcherLog.log("info", "hidden-unlocked")
                }
                override fun onAuthenticationError(code: Int, msg: CharSequence) {
                    app.launcherLog.log("info", "hidden-unlock-failed", "code" to code)
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Private")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
            )
            .build()
        prompt.authenticate(info)
    }

    Column(Modifier.fillMaxSize().testTag("hidden")) {
        // Where search sits in the drawer, the space's name: same height, same line.
        Box(
            Modifier.fillMaxWidth().padding(start = Look.margin, end = Look.margin, top = 12.dp, bottom = 8.dp)
                .heightIn(min = Look.field),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                "Private", color = Palette.dim, fontSize = Look.bodySize, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = Look.inset).semantics { heading() },
            )
        }
        if (locked) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                QuietButton("Unlock", Modifier.testTag("hidden-unlock")) { askFingerprint() }
            }
            return@Column
        }
        val privateUser = app.apps.privateUser
        val privateApps = apps.filter { it.user == privateUser || it.key in layout.privateApps }
        AppGrid(privateApps, Modifier.fillMaxWidth().weight(1f).testTag("hidden-grid")) { e, w ->
            AppCell(
                e,
                onClick = { onLaunch(e) },
                onLongClick = {
                    val place = if (e.user == privateUser) AppMenu.Place.PrivateProfile else AppMenu.Place.Private
                    onMenu(MenuTarget.DrawerApp(e, place))
                },
                width = w,
            )
        }
        if (privateUser != null && app.apps.isQuiet(privateUser)) {
            Hairline(Modifier.padding(horizontal = Look.margin))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Look.margin + Look.inset, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Private space", color = Palette.dim, fontSize = 15.sp, modifier = Modifier.weight(1f))
                QuietButton("Unlock", Modifier.testTag("private-unlock")) { app.apps.requestProfileUnlock(privateUser) }
            }
        } else if (privateUser != null) {
            Text(
                "Private space",
                color = Palette.faint,
                fontSize = Look.smallSize,
                modifier = Modifier.padding(horizontal = Look.margin + Look.inset, vertical = 12.dp),
            )
        }
    }
}

/**
 * A swipe down on the drawer's list closes the drawer whenever the list is
 * already at its top when the finger lands. Watched on the Initial pass, like
 * [Modifier.homeSwipes], so a downward drag at the top is taken before the
 * grid's scrollable stretches it; a drag that starts below the top, or moves
 * up or sideways first, stays the grid's or the pager's.
 */
private fun Modifier.drawerSwipeClose(
    state: LazyGridState,
    onClose: () -> Unit,
): Modifier = pointerInput(state) {
    val distance = 70f
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (state.canScrollBackward) return@awaitEachGesture
        val holdMs = viewConfiguration.longPressTimeoutMillis
        val slop = viewConfiguration.touchSlop
        var taken = false
        var dy = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val moved = change.position - down.position
            if (change.changedToUpIgnoreConsumed()) {
                if (taken) {
                    change.consume()
                    dy = moved.y
                }
                break
            }
            if (taken) {
                change.consume()
                continue
            }
            if (change.isConsumed) break
            if (change.uptimeMillis - down.uptimeMillis >= holdMs) break
            if (abs(moved.x) > slop || abs(moved.y) > slop) {
                if (moved.y > slop && moved.y > 2 * abs(moved.x)) {
                    taken = true
                    change.consume()
                } else {
                    break
                }
            }
        }
        if (taken && dy > distance) onClose()
    }
}

/**
 * Apps in even columns whose first and last icons sit on the margins, as
 * the dock's do; rows a steady 8 dp apart.
 */
@Composable fun AppGrid(
    apps: List<AppEntry>,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    belowDivider: List<AppEntry> = emptyList(),
    cell: @Composable (AppEntry, Dp) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val columns = Look.drawerColumns(maxWidth)
        val side = Look.gridPad(maxWidth, columns)
        val cellW = (maxWidth - side * 2) / columns
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(start = side, end = side, top = 0.dp, bottom = 16.dp),
        ) {
            items(apps, key = { it.key }) { e ->
                Box(contentAlignment = Alignment.Center) { cell(e, cellW) }
            }
            if (belowDivider.isNotEmpty()) {
                item(key = "hidden-divider", span = { GridItemSpan(maxLineSpan) }) {
                    Hairline(Modifier.padding(horizontal = Look.margin - side, vertical = 12.dp).testTag("hidden-divider"))
                }
                items(belowDivider, key = { it.key }) { e ->
                    Box(contentAlignment = Alignment.Center) { cell(e, cellW) }
                }
            }
        }
    }
}

/** The few buttons here: a quiet outlined pill. */
@Composable fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(Look.radius))
            .border(1.dp, Palette.line, RoundedCornerShape(Look.radius))
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Palette.fg, fontSize = 15.sp)
    }
}
