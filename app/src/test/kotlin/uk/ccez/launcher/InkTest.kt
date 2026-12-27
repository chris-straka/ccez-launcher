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
}
