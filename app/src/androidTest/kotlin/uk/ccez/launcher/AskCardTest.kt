package uk.ccez.launcher

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AskCardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var drawers = 0
    private var dismissed = 0
    private var continued = 0
    private val ticks = mutableListOf<HapticFeedbackType>()
    private val question = AskTurn(true, "Que veut dire « ressort » ?")
    private val answer = mutableStateOf(AskTurn(false, "", done = false))

    private fun show() {
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks.add(hapticFeedbackType)
            }
        }
        rule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                Box(Modifier.width(356.dp)) {
                    AskCard(listOf(question, answer.value), 260.dp, { drawers++ }, { dismissed++ },
                        {}, { continued++ }, { dismissed++ })
                }
            }
        }
    }

    private fun capture(name: String) {
        val screen = rule.onNodeWithTag("ask-panel").captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve("$name.png").outputStream().use {
            assertTrue(screen.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun pendingAndStreamingHapticsFireOnlyAtTheBoundaries() {
        // AskFeedback intentionally suppresses ticks in a background window.
        rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
        show()
        rule.onNodeWithTag("ask-waiting").assertIsDisplayed()
        capture("ask-wave")
        rule.runOnIdle { answer.value = AskTurn(false, "Le verbe", done = false) }
        rule.onNodeWithTag("ask-waiting").assertDoesNotExist()
        rule.onNodeWithTag("ask-answer").assertIsDisplayed()
        rule.runOnIdle { answer.value = AskTurn(false, "Le verbe ressortir.", done = false) }
        capture("ask-stream")
        rule.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.SegmentTick), ticks)
            answer.value = answer.value.copy(done = true)
        }
        rule.runOnIdle { assertEquals(listOf(HapticFeedbackType.SegmentTick, HapticFeedbackType.Confirm), ticks) }
    }

    @Test fun shortAnswerOpensDrawerAndKeepsDownSwipeAndButtons() {
        answer.value = AskTurn(false, "Ici, « ressort » vient du verbe ressortir.")
        show()
        val panel = rule.onNodeWithTag("ask-panel")
        panel.performTouchInput { swipeUp() }
        assertEquals(1, drawers)
        assertEquals(0, dismissed)
        panel.performTouchInput { swipeDown() }
        assertEquals(1, dismissed)
        rule.onNodeWithTag("ask-carry-on").performClick()
        assertEquals(1, continued)
        assertTrue(ticks.isEmpty())
    }

    @Test fun overflowingAnswerKeepsItsSwipesEvenAtTheBottom() {
        answer.value = AskTurn(false, "Il ressort de cet exemple que le mot a plusieurs sens. ".repeat(22))
        show()
        val panel = rule.onNodeWithTag("ask-panel")
        panel.performTouchInput { swipeUp() }
        panel.performTouchInput { swipeDown() }
        panel.performTouchInput { swipeUp() }
        assertEquals(0, drawers)
        assertEquals(0, dismissed)
    }
}
