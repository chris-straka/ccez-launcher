package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Silent. Drive the recognizer callbacks without touching a mic or contacting LLM. */
class AskInputTest {
    @get:Rule val rule = createComposeRule()
    private val sent = mutableListOf<String>()
    private val homes = mutableIntStateOf(0)
    private var live = false
    private val question = "How do I say after school?"
    private lateinit var heard: (String) -> Unit
    private lateinit var update: (VoiceState?) -> Unit

    private fun show() {
        rule.setContent {
            Box(Modifier.width(348.dp).background(Palette.bg).padding(8.dp)) {
                AskInput(homePresses = homes.intValue, newMic = { _, state, text ->
                    heard = text
                    update = state
                    object : AskMic {
                        override fun allowed() = true
                        override fun start() {
                            live = true
                            state(VoiceState(heard = "How do I say", level = 0.65f))
                        }
                        override fun stopListening() {
                            live = false
                            state(VoiceState(listening = false))
                        }
                        override fun close() {
                            live = false
                            state(null)
                        }
                    }
                }) { sent.add(it) }
            }
        }
    }

    private fun click(name: String) = rule.onNodeWithContentDescription(name).performClick()
    private fun capture(name: String) {
        val bitmap = rule.onNodeWithTag("ask-strip").captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun stopProducesAnUnfocusedDraftAndOnlySendAsks() {
        show()
        rule.onNodeWithTag("llm-ask").assertIsNotFocused()
        click("Dictate a question")
        rule.onNodeWithText("How do I say").assertIsDisplayed()
        rule.onNodeWithTag("llm-ask").assertDoesNotExist()
        capture("ask-listening.png")
        click("Stop dictation")
        rule.onNodeWithText("Transcribing…").assertIsDisplayed()
        rule.runOnIdle { heard(question); update(null) }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused().assertTextEquals(question)
        capture("ask-draft.png")
        assertTrue(sent.isEmpty())
        click("Send question")
        assertEquals(listOf(question), sent)
        rule.onNodeWithContentDescription("Dictate a question").assertIsDisplayed()
    }

    @Test fun cancelHomeAndDiscardNeverSend() {
        show()
        click("Dictate a question")
        click("Cancel dictation")
        rule.runOnIdle { assertTrue(!live) }
        click("Dictate a question")
        rule.runOnIdle { assertTrue(live); homes.intValue++ }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused()
        rule.runOnIdle { assertTrue(!live) }
        click("Dictate a question")
        rule.runOnIdle { heard(question); update(null) }
        click("Discard draft")
        rule.onNodeWithContentDescription("Dictate a question").assertIsDisplayed()
        assertTrue(sent.isEmpty())
    }

    @Test fun aPauseFinishesTheDraftAndTypingStillWorks() {
        show()
        click("Dictate a question")
        rule.runOnIdle { heard(question); update(null) }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused().performTextReplacement("After school?")
        click("Send question")
        rule.onNodeWithTag("llm-ask").performTextInput("And before?")
        rule.onNodeWithTag("llm-ask").performImeAction()
        assertEquals(listOf("After school?", "And before?"), sent)
    }
}
