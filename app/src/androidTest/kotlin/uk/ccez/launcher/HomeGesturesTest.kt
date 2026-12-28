package uk.ccez.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The owner's two reports of 2026-11-12: the drawer opened with search
 * focused and the keyboard up; a swipe up on the pinned row did nothing.
 */
@RunWith(AndroidJUnit4::class)
class HomeGesturesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private var layoutBefore: LayoutData? = null
    private var imeWithKeyboardBefore = ""

    @Before fun setUp() {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        ui.executeShellCommand("cmd role add-role-holder android.app.role.HOME uk.ccez.launcher").close()
        App.instance.settings.set("words.app_name_langs", "false")
        App.instance.settings.set("words.clock_lang", "false")
        // The AVD has a hardware keyboard, which keeps the soft keyboard
        // away whatever the app asks: let it show, as on the phone.
        imeWithKeyboardBefore = shell("settings get secure show_ime_with_hard_keyboard").trim()
        shell("settings put secure show_ime_with_hard_keyboard 1")
        layoutBefore = LayoutData.parse(App.instance.layout.data.value.toJson())
    }

    @After fun tearDown() {
        layoutBefore?.let { App.instance.layout.replace(it) }
        val v = imeWithKeyboardBefore.takeIf { it == "0" || it == "1" } ?: "0"
        shell("settings put secure show_ime_with_hard_keyboard $v")
    }

    private fun shell(cmd: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
    }

    private fun imeShown(): Boolean {
        var shown = false
        rule.runOnIdle {
            val root = rule.activity.window.decorView
            shown = ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        return shown
    }

    private fun drawerOpen() = rule.onAllNodesWithTag("drawer").fetchSemanticsNodes().isNotEmpty()

    /** Two app pins at least, seeded on first run; first two returned. */
    private fun twoAppPins(): List<Pin.App> {
        val pins = App.instance.layout.data.value.pins.filterIsInstance<Pin.App>()
        assumeTrue("needs two seeded pins", pins.size >= 2)
        rule.waitUntil(timeoutMillis = 10_000) {
            rule.onAllNodesWithTag("app:${pins[0].id.key()}").fetchSemanticsNodes().isNotEmpty()
        }
        return pins
    }

    @Test fun drawerOpensWithSearchUnfocusedAndNoKeyboard() {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.onNodeWithTag("drawer").assertIsDisplayed()
        rule.onNodeWithTag("search").assertIsNotFocused()
        // Give a late focus or keyboard request time to land.
        Thread.sleep(1_500)
        rule.onNodeWithTag("search").assertIsNotFocused()
        assertFalse("no keyboard when the drawer opens", imeShown())
        // A tap on the field: focus and the keyboard.
        rule.onNodeWithTag("search").performClick()
        rule.onNodeWithTag("search").assertIsFocused()
        rule.waitUntil(timeoutMillis = 10_000) { imeShown() }
        // Typing still searches from the field.
        rule.onNodeWithTag("search").performTextInput("settings")
        rule.onNodeWithTag("result-app").assertIsDisplayed()
    }

    @Test fun swipeUpOnAPinOpensTheDrawer() {
        val pins = twoAppPins()
        val before = App.instance.layout.data.value.pins.toList()
        rule.onNodeWithTag("app:${pins[0].id.key()}").performTouchInput {
            swipe(center, center - Offset(0f, 400f), durationMillis = 150)
        }
        rule.waitUntil(timeoutMillis = 5_000) { drawerOpen() }
        rule.onNodeWithTag("drawer").assertIsDisplayed()
        assertEquals("the swipe moved no pin", before, App.instance.layout.data.value.pins)
    }

    /** Back as the gesture sends it: through the window, to whatever handler is on top. */
    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()
    }

    private fun assertStillHome() {
        // Give a finish and restart time to show.
        Thread.sleep(700)
        assertFalse("back didn't close home", rule.activity.isFinishing)
        assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, rule.activity.lifecycle.currentState)
        rule.onNodeWithTag("home").assertIsDisplayed()
    }

    // Owner, 2026-12-11: a back swipe on home played the close animation and
    // landed on home again (the activity finished and Android restarted it).
    @Test fun backOnHomeDoesNothing() {
        rule.onNodeWithTag("home").assertIsDisplayed()
        pressBack()
        assertStillHome()
    }

    @Test fun backClosesTheDrawerThenStopsAtHome() {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.waitUntil(timeoutMillis = 5_000) { drawerOpen() }
        pressBack()
        rule.waitUntil(timeoutMillis = 5_000) { !drawerOpen() }
        assertStillHome()
        pressBack()
        assertStillHome()
    }

    /**
     * Back straight to the launcher's own handlers, in the order Android
     * asks them (a keyboard that is up takes a key press for itself first).
     */
    private fun backStep() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    // Owner, 2026-12-11: back with a search typed closed the whole drawer.
    @Test fun backClearsATypedSearchThenClosesTheDrawer() {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.waitUntil(timeoutMillis = 5_000) { drawerOpen() }
        rule.onNodeWithTag("search").performTextInput("settings")
        rule.onNodeWithTag("result-app").assertIsDisplayed()
        backStep()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTag("result-app").fetchSemanticsNodes().isEmpty() }
        assertTrue("the first back only clears the search", drawerOpen())
        rule.onNodeWithTag("drawer-grid").assertIsDisplayed()
        backStep()
        rule.waitUntil(timeoutMillis = 5_000) { !drawerOpen() }
        assertStillHome()
    }

    // And from the hidden space it went straight home, past the drawer's list.
    @Test fun backFromTheHiddenSpaceGoesToTheListThenHome() {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.waitUntil(timeoutMillis = 5_000) { drawerOpen() }
        rule.onNodeWithTag("drawer-grid").performTouchInput { swipeRight() }
        rule.waitForIdle()
        rule.onNodeWithTag("hidden").assertIsDisplayed()
        backStep()
        rule.waitUntil(timeoutMillis = 5_000) { rule.onAllNodesWithTag("hidden").fetchSemanticsNodes().isEmpty() || drawerOpen() }
        rule.waitForIdle()
        rule.onNodeWithTag("drawer-grid").assertIsDisplayed()
        rule.onNodeWithTag("search").assertIsDisplayed()
        backStep()
        rule.waitUntil(timeoutMillis = 5_000) { !drawerOpen() }
        assertStillHome()
    }

    // The home button shows home plain: a folder left open stayed up over it.
    @Test fun theHomeButtonClosesAnOpenFolder() {
        twoAppPins()
        App.instance.layout.update { d ->
            d.folders["ftest"] = Folder("ftest", "Outils", mutableListOf(d.pins[0], d.pins[1]))
            d.pins.removeAt(1)
            d.pins[0] = Pin.FolderRef("ftest")
        }
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithTag("folderpin:ftest").fetchSemanticsNodes().isNotEmpty()
        }
        fun folderOpen() = rule.onAllNodesWithTag("folder").fetchSemanticsNodes().isNotEmpty()
        val origin = rule.onNodeWithTag("pins").fetchSemanticsNode().boundsInRoot.topLeft
        val at = rule.onNodeWithTag("folderpin:ftest").fetchSemanticsNode().boundsInRoot.center - origin
        rule.onNodeWithTag("pins").performTouchInput {
            down(at)
            advanceEventTime(60)
            up()
        }
        rule.waitUntil(timeoutMillis = 5_000) { folderOpen() }
        // The home button reaches a home that is already up as a new intent
        // (the key itself would start a second home beside the test's).
        rule.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(
                rule.activity,
                android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME),
            )
        }
        rule.waitUntil(timeoutMillis = 5_000) { !folderOpen() }
        rule.onNodeWithTag("home").assertIsDisplayed()
    }

    @Test fun shortSwipesOnTheMicAndPencilOpenBeforeRelease() {
        val travel = with(rule.density) { Offset(8.dp.toPx(), -22.dp.toPx()) }
        for (button in listOf(rule.onNodeWithContentDescription("Dictate and send a question"), rule.onNodeWithTag("sketchpad"))) {
            button.assertIsDisplayed().performTouchInput {
                down(center)
                moveTo(center + travel, delayMillis = 44)
            }
            try {
                rule.onNodeWithTag("drawer").assertIsDisplayed()
            } finally {
                rule.onRoot().performTouchInput { up() }
            }
            assertFalse(imeShown())
            pressBack()
            rule.onNodeWithContentDescription("Sketchpad").assertIsDisplayed()
        }
    }

    @Test fun swipeUpOnTheAskFieldOpensTheDrawer() {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.waitUntil(timeoutMillis = 5_000) { drawerOpen() }
        assertFalse("the swipe didn't bring the keyboard", imeShown())
    }

    @Test fun aHeldPinDraggedUpStillLiftsAndDrops() {
        // A hold, then a drag that goes up first: the pin's lift, not the drawer.
        val pins = twoAppPins()
        val origin = rule.onNodeWithTag("pins").fetchSemanticsNode().boundsInRoot.topLeft
        val first = rule.onNodeWithTag("app:${pins[0].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        val second = rule.onNodeWithTag("app:${pins[1].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        rule.onNodeWithTag("pins").performTouchInput {
            down(first)
            advanceEventTime(800)
            moveTo(first - Offset(0f, 300f))
            advanceEventTime(150)
            moveTo(second)
            // Resting over its icon until it lights (owner, 2026-11-18: a
            // quick drop moves, a rest makes the folder).
            advanceEventTime(900)
            up()
        }
        rule.waitForIdle()
        assertFalse("no drawer after a hold", drawerOpen())
        assertTrue("rested on a pin: a folder", App.instance.layout.data.value.pins.any { it is Pin.FolderRef })
    }

    @Test fun aHeldPinDroppedQuicklyOnAnotherMovesThere() {
        val pins = twoAppPins()
        val origin = rule.onNodeWithTag("pins").fetchSemanticsNode().boundsInRoot.topLeft
        val first = rule.onNodeWithTag("app:${pins[0].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        val second = rule.onNodeWithTag("app:${pins[1].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        rule.onNodeWithTag("pins").performTouchInput {
            down(first)
            advanceEventTime(800)
            moveTo((first + second) / 2f)
            advanceEventTime(100)
            moveTo(second)
            advanceEventTime(100)
            up()
        }
        rule.waitForIdle()
        val now = App.instance.layout.data.value.pins
        assertFalse("no folder from a quick drop", now.any { it is Pin.FolderRef })
        assertEquals("the first pin moved to the second's place", Pin.App(pins[0].id), now[1])
        assertEquals(Pin.App(pins[1].id), now[0])
    }

    @Test fun aHeldFolderDraggedToAnotherCellMoves() {
        twoAppPins()
        // A folder first in the row, from the first two pins.
        App.instance.layout.update { d ->
            d.folders["ftest"] = Folder("ftest", "", mutableListOf(d.pins[0], d.pins[1]))
            d.pins.removeAt(1)
            d.pins[0] = Pin.FolderRef("ftest")
        }
        val now = App.instance.layout.data.value.pins
        assumeTrue("needs a pin beside the folder", now.size >= 2)
        val target = now.lastIndex
        val targetTag = when (val p = now[target]) {
            is Pin.App -> "app:${p.id.key()}"
            is Pin.Shortcut -> "shortcut:${p.pkg}/${p.shortcutId}"
            is Pin.FolderRef -> "folderpin:${p.folderId}"
        }
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodesWithTag("folderpin:ftest").fetchSemanticsNodes().isNotEmpty()
        }
        val origin = rule.onNodeWithTag("pins").fetchSemanticsNode().boundsInRoot.topLeft
        val from = rule.onNodeWithTag("folderpin:ftest").fetchSemanticsNode().boundsInRoot.center - origin
        val to = rule.onNodeWithTag(targetTag).fetchSemanticsNode().boundsInRoot.center - origin
        rule.onNodeWithTag("pins").performTouchInput {
            down(from)
            advanceEventTime(800)
            moveTo(from + (to - from) / 2f)
            advanceEventTime(150)
            moveTo(to)
            advanceEventTime(200)
            up()
        }
        rule.waitForIdle()
        assertFalse("no drawer after a hold", drawerOpen())
        assertEquals(
            "the folder moved to the target cell",
            target,
            App.instance.layout.data.value.pins.indexOf(Pin.FolderRef("ftest")),
        )
    }
}
