package uk.ccez.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Owner, 2026-12-27: "it would be cool if I could always draw on the front of it". */
@RunWith(AndroidJUnit4::class)
class DrawOnHomeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = App.instance
    private val lines get() = app.drawing.now.inks

    @Before fun blank() {
        app.settings.set("words.count", "0")
        app.drawing.update { Drawing() }
        rule.waitForIdle()
        rule.onNodeWithTag("sketchpad").performClick()
    }

    @After fun back() {
        app.settings.set("home.draw", "true")
        app.settings.set("words.count", "4")
        app.drawing.update { Drawing() }
    }

    private fun drawUp() = rule.onNodeWithTag("home-empty").performTouchInput {
        swipe(center + Offset(0f, 200f), center - Offset(0f, 200f), durationMillis = 200)
    }

    private fun none(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()

    @Test fun switchingHidesThePageWithoutClearingIt() {
        drawUp()
        rule.onNodeWithTag("ink-layer").assertIsDisplayed()
        assertTrue(none("home-words"))
        rule.onNodeWithTag("sketchpad").performClick()
        rule.onNodeWithTag("home-words").assertIsDisplayed()
        assertTrue(none("ink-layer") && none("ink-tools"))
        rule.onNodeWithTag("sketchpad").performClick()
        rule.onNodeWithTag("ink-copy").assertIsDisplayed()
        assertEquals(1, lines.size)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("home-words").assertIsDisplayed()
        assertEquals(1, lines.size)
    }

    @Test fun afterLeavingHomeReviewReturnsAndTheDrawingStays() {
        drawUp()
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.onNodeWithTag("home-words").assertIsDisplayed()
        assertTrue(none("ink-layer"))
        assertEquals(1, lines.size)
        rule.onNodeWithTag("home-empty").performTouchInput { swipeUp() }
        rule.waitUntil(5_000) { !none("drawer") }
        assertEquals(1, lines.size)
    }

    @Test fun aFingerDrawsStraightUpAndTheDrawerStaysShut() {
        drawUp()
        rule.waitForIdle()
        assertEquals(1, lines.size)
        assertTrue(none("drawer"))
        // In home's own place: from below the middle of the empty part to above it.
        val density = rule.density.density
        val area = rule.onNodeWithTag("home-empty").fetchSemanticsNode().boundsInRoot
        val home = rule.onNodeWithTag("home").fetchSemanticsNode().boundsInRoot
        val p = lines[0].points
        assertEquals((area.center.y + 200f - home.top) / density, p[1], 2f)
        assertEquals((area.center.y - 200f - home.top) / density, p.last(), 2f)
    }

    @Test fun undoAndClear() {
        assertTrue(none("ink-tools"))
        drawUp(); drawUp()
        rule.onNodeWithTag("ink-undo").performClick()
        rule.waitForIdle()
        assertEquals(1, lines.size)
        rule.onNodeWithTag("ink-clear").performClick()
        rule.waitForIdle()
        assertEquals(0, lines.size)
        rule.onNodeWithTag("ink-undo").performClick()
        rule.waitForIdle()
        assertEquals(1, lines.size)
    }

    /** Two lines of capitals, as a finger would write them (dp). */
    private val written: List<Ink> = run {
        fun line(vararg p: Int) = FloatArray(p.size) { p[it].toFloat() }
        // Between corners too: a finger leaves a point every dp or so.
        fun ink(p: FloatArray): Ink {
            val out = ArrayList<Float>()
            for (i in 0 until p.size - 2 step 2) for (k in 0..9) {
                out.add(p[i] + (p[i + 2] - p[i]) * k / 10); out.add(p[i + 1] + (p[i + 3] - p[i + 1]) * k / 10)
            }
            out.add(p[p.size - 2]); out.add(p.last())
            return Ink(0, out.toFloatArray())
        }
        listOf(
            // MILK
            line(20, 140, 20, 100, 35, 125, 50, 100, 50, 140), line(65, 100, 65, 140), line(80, 100, 80, 140, 100, 140),
            line(115, 100, 115, 140), line(138, 100, 116, 121, 140, 140),
            // TEA
            line(20, 180, 50, 180), line(35, 180, 35, 220), line(85, 180, 62, 180, 62, 220, 85, 220), line(62, 200, 80, 200),
            line(100, 220, 115, 180, 130, 220), line(106, 206, 124, 206),
        ).map(::ink)
    }

    @Test fun copyTakesTheWordsWritten() {
        app.drawing.update { Drawing(written) }
        // The reader's model is a download: no network, nothing to test.
        val read = kotlinx.coroutines.runBlocking { runCatching { InkReader.read(written) } }
        org.junit.Assume.assumeTrue("no reader: ${read.exceptionOrNull()}", read.isSuccess)
        assertEquals("milk\ntea", read.getOrThrow().lowercase())
        rule.onNodeWithTag("ink-copy").performClick()
        val clip = app.getSystemService(android.content.ClipboardManager::class.java)
        var got: String? = null
        rule.waitUntil(20_000) {
            rule.runOnUiThread { got = clip.primaryClip?.getItemAt(0)?.text?.toString() }
            got?.lowercase() == "milk\ntea"
        }
        assertEquals("the drawing stays", written.size, lines.size)
    }

    @Test fun aTapMarksOnlyJustAfterALine() {
        rule.onNodeWithTag("home-empty").performTouchInput { down(center); up() }
        rule.waitForIdle()
        assertEquals(0, lines.size)
        drawUp()
        rule.onNodeWithTag("home-empty").performTouchInput { down(center); up() }
        rule.waitForIdle()
        assertEquals(2, lines.size)
    }

    @Test fun aHoldStillOpensSettings() {
        rule.onNodeWithTag("home-empty").performTouchInput { longClick() }
        rule.waitUntil(5_000) { !none("settings") }
        assertEquals(0, lines.size)
    }

    @Test fun turnedOffASwipeOpensTheDrawer() {
        app.settings.set("home.draw", "false")
        assertTrue(none("sketchpad"))
        rule.waitForIdle()
        rule.onNodeWithTag("home-empty").performTouchInput { swipeUp() }
        rule.waitUntil(5_000) { !none("drawer") }
        rule.onNodeWithTag("drawer").assertIsDisplayed()
        assertEquals(0, lines.size)
    }
}
