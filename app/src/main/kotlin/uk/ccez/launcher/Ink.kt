package uk.ccez.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** One line drawn on home: a pen (its place in [Pens]) and x, y pairs in dp from home's top left. */
class Ink(val pen: Int, val points: FloatArray) {
    val left = (points.indices step 2).minOf { points[it] }
    val right = (points.indices step 2).maxOf { points[it] }
    val top = (1 until points.size step 2).minOf { points[it] }
    val bottom = (1 until points.size step 2).maxOf { points[it] }

    /** Whether any of it lies in the box (dp). */
    fun touches(l: Float, t: Float, r: Float, b: Float): Boolean {
        if (right < l || left > r || bottom < t || top > b) return false
        return (points.indices step 2).any { points[it] in l..r && points[it + 1] in t..b }
    }
}

/** How wide a line is drawn. */
const val INK_DP = 4f

val Pens = listOf(Palette.fg, Color(0xFFFF6B6B), Color(0xFFFFD166), Color(0xFF6FCF97), Palette.accent)

/** What's drawn on home. [cleared] is the page Clear took, which Undo brings back. */
data class Drawing(val inks: List<Ink> = emptyList(), val pen: Int = 0, val cleared: List<Ink>? = null) {
    fun add(ink: Ink) = copy(inks = inks + ink)

    fun undo() = when {
        inks.isNotEmpty() -> copy(inks = inks.dropLast(1))
        cleared != null -> copy(inks = cleared, cleared = null)
        else -> this
    }

    fun clear() = if (inks.isEmpty()) this else copy(inks = emptyList(), cleared = inks)

    fun nextPen() = copy(pen = (pen + 1) % Pens.size)

    fun toJson(): JSONObject {
        val list = JSONArray()
        for (ink in inks) {
            val p = JSONArray()
            for (v in ink.points) p.put((v * 10).roundToInt() / 10.0)
            list.put(JSONObject().put("pen", ink.pen).put("points", p))
        }
        return JSONObject().put("pen", pen).put("inks", list)
    }

    companion object {
        fun parse(o: JSONObject): Drawing {
            val list = o.getJSONArray("inks")
            val inks = (0 until list.length()).map { i ->
                val ink = list.getJSONObject(i)
                val p = ink.getJSONArray("points")
                require(p.length() >= 2 && p.length() % 2 == 0) { "a line needs x, y pairs" }
                Ink(ink.getInt("pen").coerceIn(Pens.indices), FloatArray(p.length()) { p.getDouble(it).toFloat() })
            }
            return Drawing(inks, o.optInt("pen").coerceIn(Pens.indices))
        }
    }
}

/**
 * The drawing on home, in files/launcher/drawing.json. Read and written on
 * its own thread, in order; what's on screen never waits for the disk.
 */
class DrawingStore(dir: File, private val log: LauncherLog) {
    private val file = File(dir, "drawing.json")
    private val disk = Executors.newSingleThreadExecutor()
    private var saved: Drawing? = null

    var now by mutableStateOf(Drawing())
        private set

    init {
        disk.execute {
            if (!file.exists()) return@execute
            try {
                val read = Drawing.parse(JSONObject(file.readText()))
                // A line drawn before the file was in goes on top of it.
                synchronized(this) { now = now.copy(inks = read.inks + now.inks, pen = read.pen) }
            } catch (e: Exception) {
                log.log("error", "drawing-bad-file", "error" to e.toString())
                // Kept aside: the next line would write over it.
                file.renameTo(File(file.parentFile, "drawing.bad.json"))
            }
        }
    }

    fun update(f: (Drawing) -> Drawing) {
        synchronized(this) { now = f(now) }
        disk.execute {
            val d = now
            if (d === saved) return@execute
            try {
                writeSafely(file, d.toJson().toString())
                saved = d
            } catch (e: Exception) {
                log.log("error", "drawing-save", "error" to e.toString())
            }
        }
    }

    /** Waits for the reads and writes asked for so far. */
    fun flush() {
        disk.submit {}.get()
    }
}

/** The line under the finger, before it's let go. Its path only grows, so a long line stays quick. */
class LiveInk {
    private val points = ArrayList<Float>()
    private var path = Path()
    private var last = Offset.Zero
    private var changes by mutableIntStateOf(0)

    fun add(at: Offset, density: Float) {
        // Under a dp apart says nothing new.
        if (points.isNotEmpty() && (at - last).getDistance() < density) return
        if (points.isEmpty()) path.moveTo(at.x, at.y) else path.curveOn(last, at)
        points.add(at.x / density)
        points.add(at.y / density)
        last = at
        changes++
    }

    /** The line as it stands, and a clean start. */
    fun take(pen: Int): Ink? {
        val ink = if (points.isEmpty()) null else Ink(pen, points.toFloatArray())
        points.clear()
        path = Path()
        changes++
        return ink
    }

    fun draw(scope: DrawScope, color: Color) {
        changes // Read here: a new point redraws, nothing recomposes.
        if (points.isNotEmpty()) scope.line(path, last, color)
    }
}

/** Curves to halfway on, so corners between touch points come out round. */
private fun Path.curveOn(from: Offset, to: Offset) =
    quadraticTo(from.x, from.y, (from.x + to.x) / 2, (from.y + to.y) / 2)

private fun DrawScope.line(path: Path, end: Offset, color: Color) {
    val width = INK_DP.dp.toPx()
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // The path stops halfway to its last point; a dot is only this.
    drawCircle(color, width / 2, end)
}

private fun Ink.path(density: Float): Pair<Path, Offset> {
    fun at(i: Int) = Offset(points[i], points[i + 1]) * density
    val path = Path()
    var last = at(0)
    path.moveTo(last.x, last.y)
    for (i in 2 until points.size step 2) {
        val next = at(i)
        path.curveOn(last, next)
        last = next
    }
    path.lineTo(last.x, last.y)
    return path to last
}

/** Behind everything on home, fixed to the screen: a strip that comes or goes moves no line. */
@Composable fun InkLayer(live: LiveInk, modifier: Modifier = Modifier) {
    val store = App.instance.drawing
    val density = LocalDensity.current.density
    val paths = remember(density) { java.util.WeakHashMap<Ink, Pair<Path, Offset>>() }
    Box(modifier.clipToBounds()) {
        Canvas(Modifier.matchParentSize()) {
            for (ink in store.now.inks) {
                val (path, end) = paths.getOrPut(ink) { ink.path(density) }
                line(path, end, Pens[ink.pen])
            }
        }
        Canvas(Modifier.matchParentSize()) { live.draw(this, Pens[store.now.pen]) }
    }
}

/**
 * A finger that moves draws; a still one is left to the taps and holds
 * under it (a word's grade, the hold that opens Settings). [origin] is
 * where this element starts on home, in px.
 */
fun Modifier.drawsInk(on: Boolean, live: LiveInk, origin: () -> Offset, onDrawn: () -> Unit): Modifier =
    if (!on) this else pointerInput(Unit) {
        val store = App.instance.drawing
        fun keep() {
            live.take(store.now.pen)?.let { ink ->
                store.update { it.add(ink) }
                onDrawn()
            }
        }
        fun put(at: Offset) {
            // Off the edge ends the line; back in starts another.
            if (at.x in 0f..size.width.toFloat() && at.y in 0f..size.height.toFloat()) live.add(at + origin(), density) else keep()
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var drawing = false
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!drawing) {
                        if (change.changedToUpIgnoreConsumed() || change.isConsumed) break
                        if (change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                        if ((change.position - down.position).getDistance() < viewConfiguration.touchSlop / 2) continue
                        drawing = true
                        put(down.position)
                    }
                    for (h in change.historical) put(h.position)
                    put(change.position)
                    change.consume()
                    if (!change.pressed) break
                }
            } finally {
                keep()
            }
        }
    }

/** Colour, copy its words, send it to Keeps, undo and clear: there once something is drawn. */
@Composable fun InkTools(modifier: Modifier = Modifier) {
    val store = App.instance.drawing
    val drawing = store.now
    val blank = drawing.inks.isEmpty()
    // A cleared page can be brought back for a few seconds, then home is plain.
    var lapsed by remember(drawing.cleared) { mutableStateOf(false) }
    LaunchedEffect(drawing.cleared, blank) {
        if (blank && drawing.cleared != null) {
            delay(8_000)
            lapsed = true
        }
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // One read at a time; the first may wait on the reader's download.
    var reading by remember { mutableStateOf(false) }
    fun read(use: suspend (List<Ink>) -> Unit) {
        if (reading) return
        reading = true
        scope.launch { try { use(store.now.inks) } finally { reading = false } }
    }
    val keeps = remember(blank) { !blank && Sketch.hasKeeps(ctx) }
    if (blank && (drawing.cleared == null || lapsed)) return
    Row(modifier.testTag("ink-tools"), verticalAlignment = Alignment.CenterVertically) {
        if (!blank) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable { store.update { it.nextPen() } }
                    .semantics { contentDescription = "Colour"; role = Role.Button }.testTag("ink-colour"),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(16.dp).background(Pens[drawing.pen], CircleShape))
            }
        }
        if (!blank) {
            val tint = if (reading) Palette.accent else Palette.dim
            IconAction(LauncherIcons.Copy, "Copy words", Modifier.testTag("ink-copy"), tint = tint) { read { Sketch.copyWords(ctx, it) } }
            if (keeps) {
                IconAction(LauncherIcons.Note, "Send to Keeps", Modifier.testTag("ink-keeps"), tint = tint) { read { Sketch.toKeeps(ctx, it) } }
            }
        }
        IconAction(LauncherIcons.Undo, "Undo", Modifier.testTag("ink-undo"), tint = Palette.dim) { store.update { it.undo() } }
        if (!blank) {
            IconAction(LauncherIcons.Delete, "Clear", Modifier.testTag("ink-clear"), tint = Palette.dim) { store.update { it.clear() } }
        }
    }
}
