package uk.ccez.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.RecognitionContext
import com.google.mlkit.vision.digitalink.WritingArea
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import org.json.JSONArray
import org.json.JSONObject

/**
 * The lines of writing in a drawing, top to bottom, each in the order it
 * was drawn: the reader takes one line at a time.
 */
fun writtenLines(inks: List<Ink>): List<List<Ink>> {
    if (inks.isEmpty()) return emptyList()
    fun middle(i: Ink) = (i.top + i.bottom) / 2
    val tall = inks.map { it.bottom - it.top }.sorted()[inks.size / 2]
    // Dots, crossbars and commas say nothing about where a line is.
    val (marks, letters) = inks.partition { it.bottom - it.top < tall / 2 }
    val lines = ArrayList<MutableList<Ink>>()
    for (ink in letters.sortedBy(::middle)) {
        val line = lines.lastOrNull()
        val centre = line?.map(::middle)?.average()
        // One stroke over two lines (a frame, an arrow) joins the first.
        if (line != null && centre != null && middle(ink) - centre <= max(tall, line.minOf { it.bottom - it.top }) * 0.75) line.add(ink)
        else lines.add(mutableListOf(ink))
    }
    for (mark in marks) {
        val at = middle(mark)
        lines.minBy { line ->
            val top = line.minOf { it.top }
            val bottom = line.maxOf { it.bottom }
            // Inside a line first, then the nearest edge.
            if (at in top..bottom) abs(at - (top + bottom) / 2) / 1000 else min(abs(at - top), abs(at - bottom))
        }.add(mark)
    }
    val order = inks.withIndex().associate { (i, ink) -> ink to i }
    return lines.map { line -> line.sortedBy { order.getValue(it) } }
}

/** Reads handwriting on the phone with ML Kit. Its model (about 20 MB) downloads on first use. */
object InkReader {
    /** In the phone's language, else English. */
    private fun model(): DigitalInkRecognitionModel {
        val own = Locale.getDefault()
        val id = listOf(own.toLanguageTag(), own.language, "en-US").firstNotNullOf { tag ->
            runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) }.getOrNull()
        }
        return DigitalInkRecognitionModel.builder(id).build()
    }

    /** What's written, a line per line; empty when nothing reads. Throws when there's no reader. */
    suspend fun read(inks: List<Ink>): String {
        val model = model()
        val manager = RemoteModelManager.getInstance()
        if (!manager.isModelDownloaded(model).await()) manager.download(model, DownloadConditions.Builder().build()).await()
        val reader = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
        try {
            var before = ""
            return writtenLines(inks).mapNotNull { line ->
                val ink = com.google.mlkit.vision.digitalink.Ink.builder()
                for (one in line) {
                    val stroke = com.google.mlkit.vision.digitalink.Ink.Stroke.builder()
                    for (i in one.points.indices step 2) {
                        stroke.addPoint(com.google.mlkit.vision.digitalink.Ink.Point.create(one.points[i], one.points[i + 1]))
                    }
                    ink.addStroke(stroke.build())
                }
                val wide = line.maxOf { it.right } - line.minOf { it.left }
                val high = line.maxOf { it.bottom } - line.minOf { it.top }
                val context = RecognitionContext.builder().setPreContext(before)
                    .setWritingArea(WritingArea(max(wide, 1f), max(high, 1f))).build()
                val text = reader.recognize(ink.build(), context).await().candidates.firstOrNull()?.text?.trim().orEmpty()
                before = text.takeLast(20)
                text.ifEmpty { null }
            }.joinToString("\n")
        } finally {
            reader.close()
        }
    }
}

/** A drawing on its way to ccez-keeps: its strokes, and the words read off them. */
object Sketch {
    private const val KEEPS = "dev.cstraka.keeps"
    private const val ACTION = "$KEEPS.action.SKETCH"
    private const val STROKES = "$KEEPS.EXTRA_STROKES"

    // Keeps' limits (its contracts/data.md), and a size an intent can carry.
    private const val MAX_STROKES = 1000
    private const val MAX_POINTS = 2000
    private const val MAX_ALL = 12_000
    private const val WIDE = 600f
    private const val HIGH = 400f

    private fun intent() = Intent(ACTION).setPackage(KEEPS)

    /** Whether a Keeps that takes sketches is on the phone. */
    fun hasKeeps(ctx: Context) = intent().resolveActivity(ctx.packageManager) != null

    /**
     * The drawing fitted in the middle of Keeps' 3:2 page, as its strokes:
     * points from 0 to 1, widths on a page 600 wide.
     */
    fun strokes(inks: List<Ink>): JSONArray {
        val out = JSONArray()
        if (inks.isEmpty()) return out
        val left = inks.minOf { it.left }
        val top = inks.minOf { it.top }
        val wide = inks.maxOf { it.right } - left
        val high = inks.maxOf { it.bottom } - top
        // A word alone isn't blown up to fill the page.
        val scale = min(2f, min((WIDE - 40) / max(wide, 1f), (HIGH - 40) / max(high, 1f)))
        val x0 = (WIDE - wide * scale) / 2
        val y0 = (HIGH - high * scale) / 2
        fun round(v: Float) = Math.round(v * 10_000) / 10_000.0
        for (ink in thinned(inks.takeLast(MAX_STROKES))) {
            val points = JSONArray()
            fun put(x: Float, y: Float) = points.put(
                JSONObject().put("x", round((x0 + (x - left) * scale) / WIDE)).put("y", round((y0 + (y - top) * scale) / HIGH)),
            )
            for (i in ink.indices step 2) put(ink[i], ink[i + 1])
            // Keeps draws nothing for one point: a dot is a very short line.
            if (ink.size == 2) put(ink[0] + 0.5f / scale, ink[1])
            out.put(JSONObject().put("points", points).put("width", round(INK_DP * scale)))
        }
        inks.takeLast(MAX_STROKES).forEachIndexed { i, ink ->
            out.getJSONObject(i).put("color", String.format(Locale.ROOT, "#%06x", Pens[ink.pen].value.shr(32).toLong() and 0xFFFFFF))
        }
        return out
    }

    /** Points that a straight line between their neighbours already covers are left out. */
    private fun thinned(inks: List<Ink>): List<FloatArray> {
        var slack = 0.25f
        while (true) {
            val out = inks.map { thin(it.points, slack) }
            if (out.all { it.size / 2 <= MAX_POINTS } && out.sumOf { it.size / 2 } <= MAX_ALL) return out
            slack *= 2
        }
    }

    /** Douglas–Peucker, on x, y pairs. */
    internal fun thin(p: FloatArray, slack: Float): FloatArray {
        val n = p.size / 2
        if (n <= 2) return p
        val keep = BooleanArray(n).also { it[0] = true; it[n - 1] = true }
        val spans = ArrayDeque(listOf(0 to n - 1))
        while (spans.isNotEmpty()) {
            val (a, b) = spans.removeLast()
            var far = slack
            var at = -1
            for (i in a + 1 until b) {
                val d = off(p, i, a, b)
                if (d > far) { far = d; at = i }
            }
            if (at > 0) { keep[at] = true; spans.add(a to at); spans.add(at to b) }
        }
        return (0 until n).filter { keep[it] }.flatMap { listOf(p[2 * it], p[2 * it + 1]) }.toFloatArray()
    }

    /** How far point [i] lies from the stretch between [a] and [b]. */
    private fun off(p: FloatArray, i: Int, a: Int, b: Int): Float {
        val dx = p[2 * b] - p[2 * a]
        val dy = p[2 * b + 1] - p[2 * a + 1]
        val x = p[2 * i] - p[2 * a]
        val y = p[2 * i + 1] - p[2 * a + 1]
        val long = dx * dx + dy * dy
        val t = if (long == 0f) 0f else ((x * dx + y * dy) / long).coerceIn(0f, 1f)
        return hypot(x - t * dx, y - t * dy)
    }

    /** The words read, or null with the reason logged: a drawing still goes over without them. */
    suspend fun words(inks: List<Ink>): String? = try {
        InkReader.read(inks)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        App.instance.launcherLog.log("warn", "ink-read-failed", "error" to e.toString())
        null
    }

    suspend fun toKeeps(ctx: Context, inks: List<Ink>) {
        // The model downloader can wait indefinitely for connectivity.
        // A sketch is still a valid note when the reader is offline.
        val words = kotlinx.coroutines.withTimeoutOrNull(60_000) { words(inks).orEmpty() }
            ?: run {
                App.instance.launcherLog.log("warn", "ink-model-timeout")
                ""
            }
        val bytes = strokes(inks).toString().toByteArray()
        App.instance.launcherLog.log("info", "ink-to-keeps", "lines" to inks.size, "bytes" to bytes.size, "read" to words.isNotEmpty())
        runCatching {
            ctx.startActivity(
                intent().putExtra(Intent.EXTRA_TEXT, words).putExtra(STROKES, bytes).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            App.instance.launcherLog.log("error", "ink-to-keeps-failed", "error" to it.toString())
            Toast.makeText(ctx, "Keeps didn’t open", Toast.LENGTH_SHORT).show()
        }
    }

    /** Android shows what was copied. */
    suspend fun copyWords(ctx: Context, inks: List<Ink>) {
        val words = words(inks)
        if (words.isNullOrEmpty()) {
            Toast.makeText(ctx, if (words == null) "Couldn’t read the writing" else "No words there", Toast.LENGTH_SHORT).show()
            return
        }
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Handwriting", words))
    }
}
