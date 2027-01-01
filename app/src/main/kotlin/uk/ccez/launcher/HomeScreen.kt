package uk.ccez.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Columns that fit the width: phones get 5, wide screens more. */
fun columnsFor(widthDp: Int): Int = (widthDp / 76).coerceIn(4, 8)

/**
 * The dock keeps one row when one more column still leaves 64 dp a cell:
 * six pins on a phone sit in a row, not five and one alone.
 */
fun dockColumns(widthDp: Int, pins: Int): Int {
    val base = columnsFor(widthDp)
    return if (pins == base + 1 && widthDp / pins >= 64) pins else base
}

/** A lifted pin let go on another's lit icon: the two make a folder, or it joins the one there (LayoutOps.drop). */
fun pinDrop(store: LayoutStore, from: Int, to: Int) {
    store.update { d -> LayoutOps.drop(d, from, to) }
}

/**
 * Swipe up anywhere on home opens the drawer, swipe down pulls the shade:
 * over the pins, the strips and the Ask field too. Watched on the way in
 * (Initial pass), so a vertical swipe is taken from whatever is under the
 * finger before its tap or hold fires. A hold that reaches the long-press
 * time first stays the child's (a pin's lift and drag, the home menu).
 * One that starts where [draws] says so is a line being drawn (Ink.kt).
 */
fun Modifier.homeSwipes(
    onUp: () -> Unit, onDown: () -> Unit, draws: (Offset) -> Boolean = { false },
    startsOnWord: () -> Boolean = { false },
): Modifier = pointerInput(Unit) {
    val upThreshold = maxOf(18.dp.toPx(), viewConfiguration.touchSlop)
    val downThreshold = maxOf(70f, viewConfiguration.touchSlop)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (draws(down.position)) return@awaitEachGesture
        val holdMs = viewConfiguration.longPressTimeoutMillis
        // A small shift inside a button is still a tap. Taking the drag
        // at touch slop would cancel that tap before a swipe can act.
        var taken = false
        var shade = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            val moved = change.position - down.position
            if (taken) {
                change.consume()
                if (change.changedToUpIgnoreConsumed()) {
                    if (shade && moved.y > downThreshold) onDown()
                    break
                }
                continue
            }
            if (change.isConsumed) break
            if (change.uptimeMillis - down.uptimeMillis >= holdMs) break
            // Open during the gesture. Consume the rest, including release,
            // so the button underneath can't also fire on a short flick.
            if (-moved.y >= upThreshold && -moved.y > 1.25f * abs(moved.x)) {
                taken = true
                change.consume()
                onUp()
                if (change.changedToUpIgnoreConsumed()) break
            } else if (change.changedToUpIgnoreConsumed()) {
                break
            } else if (moved.y > downThreshold && moved.y > 2 * abs(moved.x)) {
                taken = true
                shade = true
                change.consume()
            } else if (startsOnWord() && -moved.y >= viewConfiguration.touchSlop && -moved.y > 1.25f * abs(moved.x)) {
                // Reserve this upward drag before a nested vertical scroll can
                // claim it at touch slop. The drawer still waits for 18 dp.
                change.consume()
            } else if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) {
                // An inline example has started scrolling.
                break
            }
        }
    }
}

@Composable internal fun rememberHomeTime(resumed: Int): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    // Read again on every return to home, then each minute: the wait to the
    // next minute doesn't count time the phone slept, so after a sleep the
    // clock could stand at the old time for most of a minute.
    LaunchedEffect(resumed) {
        while (true) {
            now = LocalDateTime.now()
            val intoMinute = (now.second * 1000 + now.nano / 1_000_000).toLong()
            delay((60_000 - intoMinute).coerceAtLeast(250))
        }
    }
    return now
}

@Composable fun ClockText(resumed: Int) {
    val app = App.instance
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val settingsTick by app.settings.version.collectAsState()
    val inLang = remember(settingsTick) { app.settings.bool("words.clock_lang") }
    val now = rememberHomeTime(resumed)
    // The learning language of the day, once the core is up; picked again
    // when the day turns (it rotates daily, PLAN Stage 5).
    val today = now.toLocalDate()
    val lang by androidx.compose.runtime.produceState<String?>(null, inLang, today) {
        if (!inLang) return@produceState
        repeat(24) {
            val l = LangOfDay.todayFromCore()
            if (l != null) {
                Speaker.warm(ctx, l)
                value = l
                return@produceState
            }
            delay(500)
        }
    }
    val spoken = lang?.takeIf { inLang }
    val time: String
    val date: String
    if (spoken != null) {
        time = remember(now, spoken) { ClockWords.time(spoken, now) }
        date = remember(now, spoken) { ClockWords.date(spoken, now.toLocalDate()) }
    } else {
        // The phone's own 12/24-hour setting, read with the time: a change
        // there shows on the way back to home.
        time = remember(now) {
            val pattern = if (android.text.format.DateFormat.is24HourFormat(ctx)) "H:mm" else "h:mm a"
            now.format(DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH))
        }
        date = remember(now) {
            now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.ENGLISH))
        }
    }
    val saying by rememberUpdatedState(spoken to "$time. $date")
    // Big, thin, on the left margin. Its scale follows the font size only so
    // far: past 1.3x it would wrap a four-digit time.
    val fontScale = LocalDensity.current.fontScale
    val cap = if (fontScale > 1.3f) 1.3f / fontScale else 1f
    // AM/PM rides small beside the digits, so a 12-hour time is no wider
    // than a 24-hour one.
    val shown = remember(time, spoken, cap) {
        val cut = time.lastIndexOf(' ')
        if (spoken != null || cut < 0) {
            androidx.compose.ui.text.AnnotatedString(time)
        } else {
            androidx.compose.ui.text.buildAnnotatedString {
                append(time.substring(0, cut))
                pushStyle(
                    androidx.compose.ui.text.SpanStyle(
                        fontSize = 26.sp * cap, fontWeight = FontWeight.Light, letterSpacing = 0.5.sp,
                    ),
                )
                append(time.substring(cut))
                pop()
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp, start = Look.margin, end = Look.margin)
            .pointerInput(Unit) {
                // Read at the tap: the handler outlives the minute it began in.
                detectTapGestures(onTap = {
                    val (lang, said) = saying
                    if (lang != null) Speaker.say(ctx, said, lang)
                })
            }
            .semantics { contentDescription = "$time, $date" }
            .testTag("clock"),
    ) {
        Text(
            shown, color = Palette.fg,
            fontSize = (if (spoken != null) 34f else 76f).sp * cap,
            lineHeight = (if (spoken != null) 40f else 80f).sp * cap,
            fontWeight = if (spoken != null) FontWeight.Light else FontWeight.Thin,
            letterSpacing = if (spoken != null) 0.sp else (-1.5).sp,
            // Thin numerals carry a little side bearing: pulled onto the margin.
            modifier = Modifier.offset(x = if (spoken != null) 0.dp else (-3).dp),
        )
        Text(
            date, color = Palette.dim, fontSize = 15.sp, lineHeight = 20.sp,
            letterSpacing = 0.2.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

// As soon as the picture opens, the review owns the whole touch area.
// Keep drawing the controls at their old edges until the one fade finishes.
private fun Modifier.homeControls(fullReview: Boolean, bottom: Boolean, progress: () -> Float) =
    this.layout { child, constraints ->
        val p = child.measure(constraints)
        layout(p.width, if (fullReview) 0 else p.height) {
            p.placeRelative(0, if (fullReview && bottom) -p.height else 0)
        }
    }.graphicsLayer { alpha = 1f - progress() }
        .then(if (fullReview) Modifier.clearAndSetSemantics {} else Modifier)

@Composable internal fun HomeScreen(
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onSetHome: () -> Unit,
    onShade: () -> Unit,
    onDoubleTap: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
    onOpenDash: () -> Unit = {},
    /** MainActivity's count of the home button: an open folder or widget menu closes on it. */
    homePresses: Int = 0,
    review: @Composable (ReviewTaps) -> Unit = { HomeWordLayer(it, Modifier.fillMaxSize(), closeKey = homePresses) },
) {
    val app = App.instance
    val layout by app.layout.data.collectAsState()
    val settingsTick by app.settings.version.collectAsState()
    val showClock = remember(settingsTick) { app.settings.bool("home.clock") }
    // Asked again on each return (the owner may have just made it home),
    // off the main thread: it's a call to the system.
    val resumed = rememberResumeTick()
    val isHome by androidx.compose.runtime.produceState(true, settingsTick, resumed) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.apps.isDefaultHome() }
    }
    var folderOpen by remember(homePresses) { mutableStateOf<Folder?>(null) }

    // Widgets together take at most a quarter of the screen, so the clock,
    // the strips and the pins below them still fit on a phone.
    val widgetCap = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp / 4
    // The Ask panel fits between the optional clock and the row above Ask.
    var homeTop by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var underClock by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var overAsk by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val showSketchpad = remember(settingsTick) { app.settings.bool("home.draw") }
    // The page survives leaving home. Opening it is a choice for this visit.
    var canDraw by remember(showSketchpad, homePresses, resumed) { mutableStateOf(false) }
    BackHandler(enabled = canDraw) { canDraw = false }
    val drawsNow by rememberUpdatedState(canDraw)
    val locksOnDoubleTap = remember(settingsTick) { app.settings.bool("gestures.double_tap_lock") }
    val liveInk = remember { LiveInk() }
    // Home itself, and its empty part in it (px): where a finger draws.
    val home = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val empty = remember { arrayOf(Rect.Zero) }
    val lastDrawn = remember(canDraw) { longArrayOf(0L) }
    val fade = remember { Animatable(0f) }
    val reviewsEnabled = remember(settingsTick) {
        app.settings.number("words.count") > 0 && app.settings.reviewLanguages().isNotEmpty()
    }
    val reviewTaps = remember(homePresses, reviewsEnabled) { ReviewTaps { fade.value } }
    val currentTaps by rememberUpdatedState(reviewTaps)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { reviewTaps.showing = false }
    BackHandler(enabled = !canDraw && reviewTaps.showing) { reviewTaps.showing = false }
    val canReview = reviewsEnabled && !canDraw
    fun toggleReview() { reviewTaps.showing = !reviewTaps.showing }
    val pictureVisible = reviewTaps.pictureVisible
    LaunchedEffect(pictureVisible) {
        fade.animateTo(if (pictureVisible) 1f else 0f, tween(190))
    }
    val showControls by remember(reviewTaps) { derivedStateOf { !reviewTaps.pictureVisible || fade.value < 1f } }
    // The async last-app lookup should not restart halfway through fading back in.
    val lastApp = rememberLastApp(resumed)
    val askDraft = remember { AskDraft() }
    Box(
        Modifier.fillMaxSize().background(Palette.bg)
            .then(reviewTaps.watch)
            .onGloballyPositioned { homeTop = it.boundsInRoot().top; home[0] = it },
    ) {
    if (canDraw) InkLayer(liveInk, Modifier.fillMaxSize())
    Column(
        Modifier.fillMaxSize().testTag("home")
            .homeSwipes(onUp = onOpenDrawer, onDown = onShade, draws = { drawsNow && empty[0].contains(it) },
                startsOnWord = { currentTaps.wordTouch }),
    ) {
        if (showControls) Column(Modifier.fillMaxWidth()
            .homeControls(pictureVisible, false, reviewTaps.pictureOpacity)
            .onGloballyPositioned { underClock = it.boundsInRoot().bottom }) {
            if (showClock) ClockText(resumed)
            if (!isHome) {
                TextButton(
                    onClick = onSetHome,
                    modifier = Modifier.padding(start = Look.margin - 12.dp, top = 4.dp).testTag("set-home"),
                ) {
                    Text("Set as home", color = Palette.accent, fontSize = 15.sp)
                }
            }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().zIndex(if (pictureVisible) 1f else 0f).testTag("home-empty")
                .onGloballyPositioned { at ->
                    home[0]?.takeIf { it.isAttached }?.let {
                        empty[0] = it.localBoundingBoxOf(at)
                        if (!pictureVisible) reviewTaps.restingArea = empty[0]
                    }
                }
                .drawsInk(canDraw, liveInk, origin = { empty[0].topLeft }, onDrawn = { lastDrawn[0] = SystemClock.uptimeMillis() })
                .semantics {
                    if (canReview) {
                        onClick(if (reviewTaps.showing) "Hide review card" else "Show review card") {
                            toggleReview()
                            true
                        }
                    }
                    onLongClick("Settings") { onOpenSettings(); true }
                }
                .pointerInput(canDraw, locksOnDoubleTap, reviewTaps) {
                    detectTapGestures(
                        onDoubleTap = if (locksOnDoubleTap) ({ onDoubleTap() }) else null,
                        onLongPress = { onOpenSettings() },
                        // A tap just after a line is a dot (an i, a full stop);
                        // any other tap leaves no mark.
                        onTap = { at ->
                            if (canReview) {
                                toggleReview()
                            } else if (canDraw && SystemClock.uptimeMillis() - lastDrawn[0] < DOT_MS) {
                                liveInk.add(at + empty[0].topLeft, density)
                                liveInk.take(app.drawing.now.pen)?.let { ink -> app.drawing.update { it.add(ink) } }
                                lastDrawn[0] = SystemClock.uptimeMillis()
                            }
                        },
                    )
                },
        ) {
            if (canDraw) {
                InkTools(Modifier.align(Alignment.BottomEnd).padding(end = Look.margin - 13.dp))
            } else {
                review(reviewTaps)
                if (canReview && !pictureVisible) {
                    // The whole empty area takes the gesture. Keep the cue
                    // out of the layout so the date and last app never move.
                    Spacer(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                            .size(width = 32.dp, height = 4.dp)
                            .background(if (reviewTaps.showing) Palette.accent else Palette.dim, CircleShape)
                            .testTag("review-handle"),
                    )
                }
            }
        }
        if (showControls) Column(Modifier.fillMaxWidth().homeControls(pictureVisible, true, reviewTaps.pictureOpacity)) {
            WidgetStrip(maxHeight = widgetCap, closeKey = homePresses)
            DashStrip(onOpen = onOpenDash)
            val date = if (showClock) null else rememberHomeTime(resumed).toLocalDate()
            LlmAskStrip(
                Modifier.fillMaxWidth().onGloballyPositioned { overAsk = it.boundsInRoot().top },
                homePresses, askDraft, date, lastApp, onLaunch,
            ) {
                if (showSketchpad) {
                    IconAction(
                        icon = if (canDraw) LauncherIcons.Check else LauncherIcons.Sketchpad,
                        name = if (canDraw) "Back to words" else "Sketchpad",
                        modifier = Modifier.padding(start = 8.dp).size(Look.field)
                            .background(Palette.cell, RoundedCornerShape(Look.radius)).testTag("sketchpad"),
                        tint = if (canDraw) Palette.accent else Palette.label,
                    ) { canDraw = !canDraw }
                }
            }
            Spacer(Modifier.height(4.dp))
            PinnedGrid(
                pins = layout.pins,
                folders = layout.folders,
                onLaunch = onLaunch,
                onMenu = onMenu,
                onOpenFolder = { folderOpen = it },
            )
        }
    }
    // The answer grows up from the row above Ask, over the other strips.
    // Home is already inside the safe area (MainActivity), keyboard included.
    val density = LocalDensity.current
    val top = (underClock - homeTop).coerceAtLeast(0f) + with(density) { 8.dp.toPx() }
    val room = overAsk - homeTop - top
    if (showControls && room > 0f) {
        Box(
            Modifier.fillMaxWidth().offset { IntOffset(0, top.roundToInt()) }
                .graphicsLayer { alpha = 1f - fade.value }
                .then(if (pictureVisible) Modifier.zIndex(-1f).clearAndSetSemantics {} else Modifier)
                .height(with(density) { room.toDp() }),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AskPanel(maxHeight = with(density) { room.toDp() }, onOpenDrawer = onOpenDrawer)
        }
    }
    }

    folderOpen?.let { folder ->
        val live = layout.folders[folder.id] ?: folder
        FolderDialog(
            folder = live,
            onDismiss = { folderOpen = null },
            onLaunch = { e -> folderOpen = null; onLaunch(e) },
            onMenu = onMenu,
        )
    }
}

@Composable fun FolderDialog(
    folder: Folder,
    onDismiss: () -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
) {
    val app = App.instance
    MenuSurface(
        onDismiss = onDismiss,
        title = folder.name.ifBlank { "Folder" },
        modifier = Modifier.testTag("folder"),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            for (row in folder.items.chunked(4)) {
                Row {
                    for (pin in row) {
                        val index = folder.items.indexOf(pin)
                        when (pin) {
                            is Pin.App -> {
                                val e = app.apps.byId(pin.id)
                                if (e != null) {
                                    AppCell(e, width = 76.dp, onClick = { onLaunch(e) }, onLongClick = {
                                        onMenu(MenuTarget.FolderItem(folder.id, index, pin)); onDismiss()
                                    })
                                }
                            }
                            is Pin.Shortcut -> {
                                ShortcutCell(pin, onClick = {
                                    val user = app.apps.userForSerial(pin.user)
                                    app.apps.startShortcut(pin.pkg, pin.shortcutId, user)
                                    onDismiss()
                                }, onLongClick = {
                                    onMenu(MenuTarget.FolderItem(folder.id, index, pin)); onDismiss()
                                })
                            }
                            is Pin.FolderRef -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable fun ShortcutCell(pin: Pin.Shortcut, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Box(
        Modifier.width(Look.cell).clip(RoundedCornerShape(16.dp))
            .pointerInput(pin) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick?.invoke() },
                )
            }
            .semantics { contentDescription = pin.label }
            .testTag("shortcut:${pin.pkg}/${pin.shortcutId}"),
    ) {
        IconLabel(pin.label, Look.cell) { ShortcutIconImage(pin, it) }
    }
}

/**
 * The pinned apps at the bottom. A hold lifts one (a buzz) and it follows
 * the finger while the others make room; let go, it stays in the cell it
 * was let go on (owner, 2026-11-18: an app couldn't be dragged to a
 * better spot; dropped on another it made a folder, between cells
 * nothing happened). Held over another app's icon for a moment, that
 * icon lights up: let go there, the two make a folder, or it joins the
 * folder. A hold let go where it started opens its menu.
 *
 * One gesture handler for the whole grid, finding cells by where the
 * finger is: cells move while one is held, and a handler per cell would
 * have been taken away mid-drag.
 */
@Composable fun PinnedGrid(
    pins: List<Pin>,
    folders: Map<String, Folder>,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (MenuTarget) -> Unit,
    onOpenFolder: (Folder) -> Unit,
) {
    val app = App.instance
    if (pins.isEmpty()) return
    // Collected so the row appears as soon as the app list lands.
    val entries by app.apps.apps.collectAsState()
    val byId = remember(entries) { entries.associateBy { it.id } }
    // Until the list is in, the names and icons saved last run; with
    // neither yet, the row waits unseen rather than show names alone.
    val saved by app.apps.savedLabels.collectAsState()
    val savedReady by app.apps.savedReady.collectAsState()
    val ready = entries.isNotEmpty() || savedReady
    // The gesture block outlives compositions (pointerInput restarts only
    // on its keys), so it reads the row through these: a cell tapped or
    // held after a move, or after the app list landed, acts on the pin it
    // shows now (review 2026-11-14: a moved pin opened the old app).
    val livePins by rememberUpdatedState(pins)
    val liveById by rememberUpdatedState(byId)
    val liveFolders by rememberUpdatedState(folders)
    val launch by rememberUpdatedState(onLaunch)
    val menu by rememberUpdatedState(onMenu)
    val openFolder by rememberUpdatedState(onOpenFolder)
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("pins")) {
        val columns = dockColumns(maxWidth.value.toInt(), pins.size)
        // The first and last icons sit on the margins, as the strips above do.
        val side = Look.gridPad(maxWidth, columns)
        val cellDp = (maxWidth - side * 2) / columns
        val density = LocalDensity.current
        val grid = remember { DockGrid() }
        grid.columns = columns
        grid.cellW = with(density) { cellDp.toPx() }
        grid.iconTop = with(density) { (8.dp + Look.icon / 2).toPx() }
        grid.iconReach = with(density) { (Look.icon / 2).toPx() }
        // The lift: which pin (its place in the row), where the finger is
        // in the grid, the cell it would land in, the pin lit for a folder.
        var lifted by remember { mutableStateOf<Int?>(null) }
        var finger by remember { mutableStateOf(Offset.Zero) }
        var slot by remember { mutableStateOf(0) }
        var ring by remember { mutableStateOf<Int?>(null) }
        // Where the finger rests while lifted: a cell as drawn, and whether
        // over its icon. Resting, the row makes room (or the icon lights).
        var hover by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
        val order = lifted?.let { from -> DockSlots.preview(pins.indices.toList(), from, slot) } ?: pins.indices.toList()
        val liveOrder by rememberUpdatedState(order)
        LaunchedEffect(hover) {
            val (cell, onIcon) = hover ?: return@LaunchedEffect
            val target = liveOrder.getOrNull(cell) ?: return@LaunchedEffect
            if (onIcon) {
                delay(FOLDER_REST_MS)
                ring = target
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            } else {
                // A short rest, so passing over a cell on the way to an
                // icon doesn't shuffle the row under the finger.
                delay(180)
                if (slot != cell) {
                    slot = cell
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
            }
        }

        fun tap(index: Int) {
            when (val target = PinTarget.at(livePins, index, liveById, liveFolders)) {
                is PinTarget.AppPin -> launch(target.entry)
                is PinTarget.ShortcutPin -> app.apps.startShortcut(
                    target.pin.pkg, target.pin.shortcutId, app.apps.userForSerial(target.pin.user),
                )
                is PinTarget.FolderPin -> openFolder(target.folder)
                is PinTarget.GoneApp, null -> Unit
            }
        }

        fun openMenu(index: Int) {
            when (val target = PinTarget.at(livePins, index, liveById, liveFolders)) {
                is PinTarget.AppPin -> menu(MenuTarget.HomeApp(index, target.entry))
                is PinTarget.ShortcutPin -> menu(MenuTarget.HomeShortcut(index, target.pin))
                is PinTarget.FolderPin -> menu(MenuTarget.HomeFolder(index, target.folder))
                is PinTarget.GoneApp -> menu(MenuTarget.HomeGone(index, target.pin))
                null -> Unit
            }
        }

        /** Let go at [at]: into a folder when one is lit, else moved to the cell under the finger. */
        fun drop(from: Int, at: Offset, wandered: Boolean) {
            val lit = ring
            val count = livePins.size
            val to = grid.slotAt(at, count)
            when {
                lit != null && lit != from -> pinDrop(app.layout, from, lit)
                to == from -> if (!wandered) openMenu(from)
                from in 0 until count && to in 0 until count -> app.layout.update { d ->
                    if (from in d.pins.indices && to in d.pins.indices) LayoutOps.move(d, from, to)
                }
            }
        }

        Box(
            Modifier.padding(horizontal = side)
                .alpha(if (ready) 1f else 0f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = grid.cellAt(down.position, livePins.size) ?: return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        // A tap, a hold, or neither (a swipe: home's own).
                        val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                                if (c.isConsumed) return@withTimeoutOrNull false
                                val far = (c.position - down.position).getDistance() > slop
                                if (!c.pressed) {
                                    if (!far) {
                                        c.consume()
                                        tap(start)
                                    }
                                    return@withTimeoutOrNull false
                                }
                                if (far) return@withTimeoutOrNull false
                            }
                            @Suppress("UNREACHABLE_CODE")
                            false
                        } == null
                        if (!held) return@awaitEachGesture
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        lifted = start
                        slot = start
                        ring = null
                        hover = null
                        finger = currentEvent.changes.firstOrNull { it.id == down.id }?.position ?: down.position
                        val folderable = livePins.getOrNull(start) !is Pin.FolderRef
                        var dropped = false
                        // Taken over another cell at some point: let go back home, nothing (not the menu).
                        var wandered = false
                        // When the finger came to rest where it is (event time): a rest over an icon
                        // long enough makes the folder at the drop even if the timer that lights it
                        // hasn't run (a still finger sends no events; tests inject them all at once).
                        var restingSince = 0L
                        try {
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                if (!c.pressed) {
                                    val rest = hover
                                    if (ring == null && rest != null && rest.second && c.uptimeMillis - restingSince >= FOLDER_REST_MS) {
                                        ring = liveOrder.getOrNull(rest.first)
                                    }
                                    dropped = true
                                    break
                                }
                                finger = c.position
                                val cell = grid.slotAt(finger, livePins.size)
                                val onIcon = folderable && grid.overIcon(finger, cell)
                                // On the lifted pin's own cell: nothing to wait for.
                                val next = if (cell == slot) null else cell to onIcon
                                if (next != null) wandered = true
                                if (next != hover) {
                                    hover = next
                                    restingSince = c.uptimeMillis
                                    if (ring != null && (next == null || !next.second || liveOrder.getOrNull(next.first) != ring)) ring = null
                                }
                            }
                        } finally {
                            if (dropped) drop(start, finger, wandered)
                            lifted = null
                            ring = null
                            hover = null
                        }
                    }
                },
        ) {
            Column(Modifier.onSizeChanged { grid.rowH = if (order.isEmpty()) 0f else it.height.toFloat() / ((order.size + columns - 1) / columns) }) {
                for (row in order.chunked(columns)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (index in row) {
                            val pin = pins[index]
                            Box(
                                Modifier.width(cellDp)
                                    .alpha(if (lifted == index) 0.3f else 1f)
                                    .then(
                                        if (ring == index) {
                                            Modifier.background(Palette.accent.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                PinCell(pin, folders, byId, cellDp, saved)
                            }
                        }
                    }
                }
            }
            // The lifted copy, its icon under the finger.
            lifted?.let { i ->
                val pin = pins.getOrNull(i)
                if (pin != null) {
                    Box(
                        Modifier.offset {
                            IntOffset(
                                (finger.x - grid.cellW / 2).roundToInt(),
                                (finger.y - grid.iconTop).roundToInt(),
                            )
                        }.graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            alpha = 0.92f
                        },
                    ) {
                        PinCell(pin, folders, byId, cellDp, saved)
                    }
                }
            }
        }
    }
}

/** How long after a line a tap still draws a dot. */
private const val DOT_MS = 3_000L

/** How long a lifted pin rests over another app's icon to make a folder. */
private const val FOLDER_REST_MS = 450L

/** The dock grid's measures, in px, for finding cells under a finger. */
private class DockGrid {
    var columns = 1
    var cellW = 1f
    var rowH = 0f
    /** From a cell's top to its icon's middle, and the icon's half width. */
    var iconTop = 0f
    var iconReach = 0f

    fun slotAt(p: Offset, count: Int): Int = DockSlots.at(p.x, p.y, columns, cellW, rowH, count)

    fun cellAt(p: Offset, count: Int): Int? = DockSlots.exact(p.x, p.y, columns, cellW, rowH, count)

    /** Over the icon (not its name or the cell's edges) of cell [cell]. */
    fun overIcon(p: Offset, cell: Int): Boolean {
        if (rowH <= 0f) return false
        val cx = (cell % columns + 0.5f) * cellW
        val cy = (cell / columns) * rowH + iconTop
        return kotlin.math.abs(p.x - cx) < iconReach * 0.8f && kotlin.math.abs(p.y - cy) < iconReach * 0.8f
    }
}

/** One pin drawn (app, shortcut, or a folder's first four). Taps live in PinnedGrid. */
@Composable fun PinCell(
    pin: Pin,
    folders: Map<String, Folder>,
    byId: Map<AppId, AppEntry>,
    width: Dp = Look.cell,
    /** Names saved last run (AppRepository.savedLabels), for before the app list lands. */
    saved: Map<String, String> = emptyMap(),
) {
    val shownNames by AppNames.shown.collectAsState()
    when (pin) {
        is Pin.App -> {
            val e = byId[pin.id]
            if (e != null) {
                val shown = shownNames[e.key] ?: e.label
                // Shown only: the grid's own gestures handle tap and lift.
                Box(
                    Modifier.semantics { contentDescription = e.label }.testTag("app:${e.key}"),
                ) {
                    IconLabel(shown, width) { AppIconImage(e, it) }
                }
            } else if (pin.id.key() in saved) {
                // Just restarted: as it was last run, until the list lands.
                val key = pin.id.key()
                Box(Modifier.semantics { contentDescription = saved[key].orEmpty() }) {
                    IconLabel(shownNames[key] ?: saved[key].orEmpty(), width) { SavedIconImage(key, it) }
                }
            } else {
                Box(Modifier.width(width).padding(8.dp), contentAlignment = Alignment.Center) {
                    Text(pin.id.pkg.substringAfterLast('.').take(8), color = Palette.faint, fontSize = 10.sp)
                }
            }
        }
        is Pin.Shortcut -> {
            Box(
                Modifier.semantics { contentDescription = pin.label }
                    .testTag("shortcut:${pin.pkg}/${pin.shortcutId}"),
            ) {
                IconLabel(pin.label, width) { ShortcutIconImage(pin, it) }
            }
        }
        is Pin.FolderRef -> {
            val folder = folders[pin.folderId]
            Box(
                Modifier.semantics { contentDescription = "Folder ${folder?.name.orEmpty()}" }
                    .testTag("folderpin:${pin.folderId}"),
            ) {
                IconLabel(folder?.name?.ifBlank { "Folder" } ?: "Folder", width) { m ->
                    Box(
                        m.clip(RoundedCornerShape(16.dp)).background(Palette.cell).padding(7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val items = folder?.items.orEmpty().take(4)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (r in items.chunked(2)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (p in r) {
                                        when (p) {
                                            is Pin.App -> byId[p.id]?.let { AppIconImage(it, Modifier.size(16.dp)) }
                                                ?: if (p.id.key() in saved) SavedIconImage(p.id.key(), Modifier.size(16.dp)) else Unit
                                            is Pin.Shortcut -> ShortcutIconImage(p, Modifier.size(16.dp))
                                            is Pin.FolderRef -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
