package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AskLockWordTest {
    @get:Rule val rule = createComposeRule()

    private fun capture(name: String) {
        val bitmap = rule.onNodeWithTag("ask-test").captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun tapAskAfterUnlockToSeeHideAndUndoTheWordWithoutSendingAnything() {
        val original = LockVocabulary.hiddenExamples
        val lake = LetterExamples.hindi.single { it.word == "झील" }
        val draft = AskDraft()
        try {
            rule.runOnIdle {
                LockVocabulary.hiddenExamples = emptySet()
                lastLockWord.shown(lake)
            }
            rule.setContent {
                Box(Modifier.width(360.dp).background(Palette.bg).testTag("ask-test").padding(12.dp)) {
                    LlmAskStrip(Modifier, 0, draft) {}
                }
            }
            val field = rule.onNodeWithTag("llm-ask")
            val suggestion = rule.onNodeWithTag("ask-lock-word")
            suggestion.assertDoesNotExist()
            rule.runOnIdle { lastLockWord.unlocked(1) }
            suggestion.assertDoesNotExist()
            field.performClick()
            suggestion.assertIsDisplayed()
            rule.onNodeWithText("झील").assertIsDisplayed()
            rule.onNodeWithContentDescription("Hear lock screen word").assertIsDisplayed()
            capture("ask-lake.png")
            rule.onNodeWithText("I know this").performClick()
            rule.onNodeWithText("Hidden on lock screen").assertExists()
            assertEquals(setOf(lake.exampleId), LockVocabulary.hiddenExamples)
            capture("ask-undo.png")
            rule.onNodeWithText("Undo").performClick()
            rule.runOnIdle {
                assertTrue(LockVocabulary.hiddenExamples.isEmpty())
                assertTrue(draft.text.value.isEmpty())
            }
            field.performTextInput("A draft")
            suggestion.assertDoesNotExist()
            rule.runOnIdle {
                lastLockWord.shown(LetterExamples.japanese.first().copy(savedWord = "火山"))
                lastLockWord.unlocked(2)
                assertEquals("A draft", draft.text.value)
            }
            suggestion.assertDoesNotExist()
            field.performTextReplacement("")
            rule.onNodeWithText("Mark known").assertIsDisplayed()
            capture("ask-saved.png")
            rule.runOnIdle { lastLockWord.clear() }
            suggestion.assertDoesNotExist()
            assertTrue(Ask.turns.value.isEmpty())
        } finally {
            rule.runOnIdle {
                lastLockWord.clear()
                LockVocabulary.hiddenExamples = original
            }
        }
    }
}
