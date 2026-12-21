package uk.ccez.launcher

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Private page's lock (owner, 2026-12-11): once unlocked it stayed open
 * for as long as the drawer did, through a hidden app opened and closed.
 * Now it locks again whenever the launcher has been left. The page itself,
 * on a plain activity: the fingerprint prompt is Android's own, so the test
 * stands in for a fingerprint taken (what its success does: the lock opens).
 */
@RunWith(AndroidJUnit4::class)
class HiddenLockTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var settingBefore = false

    @Before fun setUp() {
        settingBefore = App.instance.settings.bool("hidden.biometric")
        App.instance.settings.set("hidden.biometric", "true")
    }

    @After fun tearDown() {
        App.instance.settings.set("hidden.biometric", settingBefore.toString())
    }

    private fun shown(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test fun theHiddenSpaceLocksAgainOnceTheLauncherWasLeft() {
        val lock = PrivateLock()
        rule.setContent { PrivatePage(onLaunch = {}, onMenu = {}, lock = lock, canAuthenticate = true) }
        rule.onNodeWithTag("hidden-unlock").assertIsDisplayed()
        assertFalse("locked: no apps", shown("hidden-grid"))

        rule.runOnUiThread { lock.unlocked = true }
        rule.onNodeWithTag("hidden-grid").assertIsDisplayed()

        // Something over the launcher that doesn't take its place (a
        // permission ask, the fingerprint prompt): still open.
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.onNodeWithTag("hidden-grid").assertIsDisplayed()
        assertTrue(lock.unlocked)

        // Another app in front (a hidden app opened, Recents, the screen
        // off), then back: locked.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle()
        rule.onNodeWithTag("hidden-unlock").assertIsDisplayed()
        assertFalse("locked again: no apps", shown("hidden-grid"))
        assertFalse(lock.unlocked)
    }

    @Test fun withoutTheSettingTheHiddenSpaceHasNoLock() {
        App.instance.settings.set("hidden.biometric", "false")
        rule.setContent { PrivatePage(onLaunch = {}, onMenu = {}, canAuthenticate = true) }
        rule.onNodeWithTag("hidden-grid").assertIsDisplayed()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.onNodeWithTag("hidden-grid").assertIsDisplayed()
    }
}
