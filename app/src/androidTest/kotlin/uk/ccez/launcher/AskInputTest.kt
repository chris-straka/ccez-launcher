package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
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

    private fun show(accept: Boolean = true) {
        rule.setContent {
            Box(Modifier.width(348.dp).background(Palette.bg).padding(8.dp)) {
                AskInput(homePresses = homes.intValue, newMic = { _, state, text ->
                    heard = text
                    update = state
                    object : AskMic {
                        override fun allowed() = true
                        override fun start() {
                            live = true
                            val quiet = listOf(.01f, .02f, .05f, .02f, 0f, .01f, .08f, .03f, .03f, .015f)
                            state(quiet.fold(VoiceState(heard = "How do I say"), VoiceState::sample))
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
                }) { accept && sent.add(it) }
            }
        }
    }

    private fun click(name: String) = rule.onNodeWithContentDescription(name).performClick()
    private fun assertEmptyInput() {
        // The merged node also exposes the Ask placeholder as text.
        val input = rule.onNodeWithTag("llm-ask").assertIsNotFocused().fetchSemanticsNode()
        assertEquals("", input.config[SemanticsProperties.EditableText].text)
    }

    private fun capture(name: String) {
        val bitmap = rule.onNodeWithTag("ask-strip").captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun finishWaitsForTheFinalQuestionAndSendsOnce() {
        show()
        rule.onNodeWithTag("llm-ask").assertIsNotFocused()
        click("Dictate and send a question")
        rule.onNodeWithText("How do I say").assertIsDisplayed()
        rule.onNodeWithTag("voice-meter").assertIsDisplayed()
        rule.onNodeWithTag("llm-ask").assertDoesNotExist()
        capture("ask-listening.png")
        click("Finish and send question")
        rule.onNodeWithTag("voice-meter").assertDoesNotExist()
        rule.onNodeWithText("Transcribing…").assertIsDisplayed()
        assertTrue(sent.isEmpty())
        rule.runOnIdle { heard(question); heard(question); update(null) }
        assertEmptyInput()
        assertEquals(listOf(question), sent)
    }

    @Test fun previewFollowsTheLastLineAndOnlyTheFinalResultSends() {
        show()
        click("Dictate and send a question")
        val revised = VoiceState(heard = "How do I say").preview("  How would I say  ")
        rule.runOnIdle { update(revised) }
        rule.onNodeWithText("How do I say").assertDoesNotExist()
        rule.onNodeWithText("How would I say").assertIsDisplayed()
        val words = "How would I say in French that I went to the park after school " +
            "and met my friends there before we walked down to the river to watch the fireworks"
        val long = revised.preview(words)
        rule.runOnIdle { update(long) }
        rule.runOnIdle { update(long.preview(" ")) }
        val text = rule.onNodeWithText(words).assertIsDisplayed().fetchSemanticsNode()
        assertTrue(text.size.height > text.boundsInRoot.height)
        assertEquals(text.positionInRoot.y + text.size.height, text.boundsInRoot.bottom, 1f)
        capture("ask-live.png")
        rule.runOnIdle { update(long.copy(listening = false).preview("late words")) }
        rule.onNodeWithText(words).assertIsDisplayed()
        rule.onNodeWithText("Transcribing…").assertIsDisplayed()
        assertTrue(sent.isEmpty())
        rule.runOnIdle { heard("$words?"); update(null) }
        assertEquals(listOf("$words?"), sent)
    }

    @Test fun cancelHomeAndFailureIgnoreLateResults() {
        show()
        click("Dictate and send a question")
        click("Cancel dictation")
        rule.runOnIdle { assertTrue(!live); heard(question) }
        click("Dictate and send a question")
        rule.runOnIdle { assertTrue(live); homes.intValue++ }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused()
        rule.runOnIdle { assertTrue(!live); heard(question) }
        click("Dictate and send a question")
        rule.runOnIdle { update(VoiceState(false, problem = "none")); heard(question) }
        assertEmptyInput()
        assertTrue(sent.isEmpty())
    }

    @Test fun onlyFinalSpeechSendsOnPauseAndKeyboardInputStillWaits() {
        show()
        click("Dictate and send a question")
        rule.runOnIdle { heard("  "); update(null) }
        assertTrue(sent.isEmpty())
        click("Dictate and send a question")
        rule.runOnIdle { heard("  $question  "); update(null) }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused().performTextReplacement("After school?")
        assertEquals(listOf(question), sent)
        click("Send question")
        rule.onNodeWithTag("llm-ask").performTextInput("And before?")
        rule.onNodeWithTag("llm-ask").performImeAction()
        assertEquals(listOf(question, "After school?", "And before?"), sent)
    }

    @Test fun rejectedQuestionStaysEditableWithoutRetry() {
        show(accept = false)
        click("Dictate and send a question")
        rule.runOnIdle { heard(question); update(null) }
        rule.onNodeWithTag("llm-ask").assertIsNotFocused().assertTextEquals(question)
        capture("ask-draft.png")
        click("Discard draft")
        rule.onNodeWithContentDescription("Dictate and send a question").assertIsDisplayed()
        assertTrue(sent.isEmpty())
    }
}
