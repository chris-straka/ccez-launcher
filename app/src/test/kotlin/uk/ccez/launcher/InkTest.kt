package uk.ccez.launcher

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkTest {
    private val a = Ink(0, floatArrayOf(10f, 10f, 20.5f, 30f))
    private val b = Ink(1, floatArrayOf(100f, 200f))

    @Test fun undoTakesTheLastLineThenBringsBackAClearedPage() {
        val page = Drawing().add(a).add(b)
        assertEquals(listOf(a), page.undo().inks)
        val cleared = page.clear()
        assertTrue(cleared.inks.isEmpty())
        assertEquals(listOf(a, b), cleared.undo().inks)
        // A line drawn on the clean page goes first, then the old page is back.
        assertEquals(listOf(a, b), cleared.add(a).undo().undo().inks)
        assertEquals(cleared, cleared.clear())
    }

    @Test fun aDrawingIsThereAfterARestart() {
        val dir = Files.createTempDirectory("ink").toFile()
        DrawingStore(dir, LauncherLog(dir)).run { update { it.add(a).add(b).nextPen() }; flush() }
        val again = DrawingStore(dir, LauncherLog(dir)).apply { flush() }.now
        assertEquals(1, again.pen)
        assertEquals(listOf(0, 1), again.inks.map { it.pen })
        assertArrayEquals(a.points, again.inks[0].points, 0.05f)
    }

    @Test fun aBadFileIsKeptAside() {
        val dir = Files.createTempDirectory("ink").toFile()
        File(dir, "drawing.json").writeText("{")
        val store = DrawingStore(dir, LauncherLog(dir)).apply { flush() }
        assertTrue(store.now.inks.isEmpty())
        assertEquals("{", File(dir, "drawing.bad.json").readText())
    }

    @Test fun wordsAskWhetherABoxIsDrawnOn() {
        assertTrue(a.touches(0f, 0f, 15f, 15f))
        assertFalse(a.touches(40f, 0f, 90f, 90f))
        assertFalse("inside its bounds, but no line there", a.touches(18f, 8f, 22f, 12f))
    }

    /** A stroke [w] by [h] with its top left at x, y. */
    private fun stroke(x: Float, y: Float, w: Float, h: Float) = Ink(0, floatArrayOf(x, y, x + w, y + h))

    @Test fun writingSplitsIntoLinesWithItsDots() {
        // "il" and "g", then a second line; the i's dot and the t's bar come last.
        val i = stroke(10f, 110f, 2f, 20f)
        val l = stroke(20f, 95f, 2f, 35f)
        val g = stroke(30f, 110f, 12f, 34f)
        val t = stroke(10f, 160f, 2f, 32f)
        val o = stroke(20f, 172f, 14f, 20f)
        val dot = Ink(0, floatArrayOf(11f, 102f))
        val bar = stroke(4f, 170f, 14f, 1f)
        assertEquals(listOf(listOf(i, l, g, dot), listOf(t, o, bar)), writtenLines(listOf(i, l, g, t, o, dot, bar)))
        assertEquals(listOf(listOf(dot)), writtenLines(listOf(dot)))
        assertTrue(writtenLines(emptyList()).isEmpty())
    }

    @Test fun aSketchSitsInTheMiddleOfKeepsPage() {
        // 300 x 600 dp of home: its height decides, and it keeps its shape.
        val out = Sketch.strokes(listOf(Ink(1, floatArrayOf(20f, 100f, 320f, 700f)), Ink(0, floatArrayOf(170f, 400f))))
        val first = out.getJSONObject(0)
        assertEquals("#ff6b6b", first.getString("color"))
        assertEquals(4 * 0.6, first.getDouble("width"), 0.001)
        val a = first.getJSONArray("points").getJSONObject(0)
        val b = first.getJSONArray("points").getJSONObject(1)
        assertEquals(0.05, a.getDouble("y"), 0.001)
        assertEquals(0.95, b.getDouble("y"), 0.001)
        assertEquals(300.0 / 600, (b.getDouble("x") - a.getDouble("x")) * 600 / ((b.getDouble("y") - a.getDouble("y")) * 400), 0.001)
        assertEquals(1.0, a.getDouble("x") + b.getDouble("x"), 0.001)
        // A dot is a line Keeps will draw.
        assertEquals(2, out.getJSONObject(1).getJSONArray("points").length())
    }

    @Test fun aLongDrawingIsThinnedToWhatKeepsTakes() {
        val wave = Ink(0, FloatArray(20_000) { i -> if (i % 2 == 0) i / 40f else (300 + 200 * Math.sin(i / 50.0)).toFloat() })
        val points = Sketch.strokes(listOf(wave)).getJSONObject(0).getJSONArray("points").length()
        assertTrue("$points", points in 100..2000)
        assertEquals(4, Sketch.thin(floatArrayOf(0f, 0f, 1f, 0.1f, 2f, 0f), 0.25f).size)
        assertEquals(6, Sketch.thin(floatArrayOf(0f, 0f, 1f, 5f, 2f, 0f), 0.25f).size)
        assertEquals(1000, Sketch.strokes(List(1200) { a }).length())
    }
}
