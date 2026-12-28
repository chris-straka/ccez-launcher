package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DateAndLastAppTest {
    @get:Rule val rule = createComposeRule()
    private val day = LocalDate.of(2026, 12, 31)

    private fun settingsApp(): AppEntry {
        val apps = App.instance.apps.apps
        rule.waitUntil(10_000) { apps.value.any { it.id.pkg == "com.android.settings" } }
        return apps.value.first { it.id.pkg == "com.android.settings" && !it.otherProfile }
    }

    @Test fun onlyTheRightHalfLaunchesAndSwipingStillOpensTheDrawer() {
        val app = settingsApp()
        val launches = mutableListOf<AppEntry>()
        var swipes = 0
        rule.setContent {
            Box(Modifier.width(360.dp).background(Palette.bg).testTag("row-preview")
                .homeSwipes(onUp = { swipes++ }, onDown = {})) {
                DateAndLastApp(day, app) { launches.add(it) }
            }
        }
        rule.onNodeWithText("Thu, Dec 31").assertIsDisplayed()
        rule.onNodeWithText("Continue").assertDoesNotExist()
        val left = rule.onNodeWithTag("home-date").assertHasNoClickAction()
        val right = rule.onNodeWithTag("continue-strip").assertIsDisplayed()
        val dateBounds = left.fetchSemanticsNode().boundsInRoot
        val appBounds = right.fetchSemanticsNode().boundsInRoot
        assertEquals(with(rule.density) { 8.dp.toPx() }, appBounds.left - dateBounds.right, 1f)
        assertEquals(dateBounds.width, appBounds.width, 1f)
        assertEquals(dateBounds.height, appBounds.height, 1f)
        val image = rule.onNodeWithTag("row-preview").captureToImage().asAndroidBitmap()
        // The home background must show through between the two rounded surfaces.
        assertEquals(Palette.bg.toArgb(), image.getPixel(image.width / 2, image.height / 2))
        App.instance.filesDir.resolve("date-app.png").outputStream().use {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        left.performTouchInput { click() }
        right.performTouchInput { swipeUp() }
        assertEquals(1, swipes)
        assertTrue(launches.isEmpty())
        right.performTouchInput { click() }
        assertEquals(listOf(app), launches)
    }

    @Test fun dateCanStandAloneAndChangesWithoutAnAppLaunch() {
        var date by mutableStateOf<LocalDate?>(day)
        rule.setContent { DateAndLastApp(date, null) { error("No app") } }
        rule.onNodeWithText("Thu, Dec 31").assertIsDisplayed()
        rule.onNodeWithTag("continue-strip").assertDoesNotExist()
        rule.runOnIdle { date = day.plusDays(1) }
        rule.onNodeWithText("Fri, Jan 1").assertIsDisplayed()
        rule.onNodeWithText("Thu, Dec 31").assertDoesNotExist()
        rule.runOnIdle { date = null }
        rule.onNodeWithTag("date-and-app").assertDoesNotExist()
    }

    @Test fun fullClockLeavesTheWholeRowForTheLastApp() {
        val app = settingsApp()
        rule.setContent { DateAndLastApp(null, app) {} }
        rule.onNodeWithTag("home-date").assertDoesNotExist()
        val row = rule.onNodeWithTag("date-and-app").fetchSemanticsNode().boundsInRoot
        val button = rule.onNodeWithTag("continue-strip").fetchSemanticsNode().boundsInRoot
        assertEquals(row.width, button.width, 1f)
    }
}
