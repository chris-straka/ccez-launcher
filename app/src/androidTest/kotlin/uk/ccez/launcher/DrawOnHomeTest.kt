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
        rule.waitForIdle()
        rule.onNodeWithTag("home-empty").performTouchInput { swipeUp() }
        rule.waitUntil(5_000) { !none("drawer") }
        rule.onNodeWithTag("drawer").assertIsDisplayed()
        assertEquals(0, lines.size)
    }
}
