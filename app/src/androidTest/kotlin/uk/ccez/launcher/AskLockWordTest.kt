package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import uk.ccez.keys.core.WordStatus

class AskLockWordTest {
    @get:Rule val rule = createComposeRule()

    private fun shell(command: String): String {
        val file = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(file).bufferedReader().use { it.readText().trim() }
    }

    private fun waitFor(tag: String) {
        rule.waitUntil(10_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun capture(name: String) {
        val bitmap = rule.onNodeWithTag("ask-test").captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun bothVocabularyButtonsWorkInTheDateBubbleWithoutSendingAnything() {
        val engine = Words.engine(App.instance)
        val lake = LetterExamples.hindi.single { it.word == "झील" }
        val fireworks = LetterExamples.japanese.first()
        val original = engine.wordStatus("hi", lake.word)
        val originalJapanese = engine.wordStatus("ja", fireworks.word)
        val draft = AskDraft()
        val apps = App.instance.apps.apps
        rule.waitUntil(10_000) { apps.value.any { it.id.pkg == "com.android.settings" } }
        val app = apps.value.first { it.id.pkg == "com.android.settings" }
        val ime = shell("settings get secure show_ime_with_hard_keyboard")
        try {
            shell("settings put secure show_ime_with_hard_keyboard 1")
            engine.setWordStatus("hi", lake.word, WordStatus.NEW)
            engine.setWordStatus("ja", fireworks.word, WordStatus.LEARNING)
            rule.runOnIdle { lastLockWord.shown(lake) }
            rule.setContent {
                Box(Modifier.width(360.dp).background(Palette.bg).testTag("ask-test")) {
                    LlmAskStrip(Modifier, 0, draft, LocalDate.of(2026, 12, 30), app, {}) {}
                }
            }
            val field = rule.onNodeWithTag("llm-ask")
            val suggestion = rule.onNodeWithTag("ask-lock-word")
            suggestion.assertDoesNotExist()
            rule.runOnIdle { lastLockWord.unlocked(1) }
            suggestion.assertDoesNotExist()
            val date = rule.onNodeWithTag("home-date")
            val right = rule.onNodeWithTag("continue-strip")
            val leftBounds = date.fetchSemanticsNode().boundsInRoot
            val appBounds = right.fetchSemanticsNode().boundsInRoot
            capture("ask-date.png")
            field.performClick()
            waitFor("ask-lock-word")
            rule.mainClock.advanceTimeBy(3_000)
            suggestion.assertIsDisplayed()
            date.assertDoesNotExist()
            assertEquals(leftBounds.size, suggestion.fetchSemanticsNode().boundsInRoot.size)
            assertEquals(appBounds.size, right.fetchSemanticsNode().boundsInRoot.size)
            assertEquals(appBounds.left, right.fetchSemanticsNode().boundsInRoot.left)
            rule.onNodeWithText("झील").assertIsDisplayed()
            rule.onNodeWithContentDescription("Hear lock screen word").assertIsDisplayed()
            val learning = rule.onNodeWithContentDescription("Learning")
            val known = rule.onNodeWithContentDescription("Known")
            fun expect(status: WordStatus) {
                rule.waitUntil(10_000) { lastLockWord.recent?.status == status }
                assertEquals(status, engine.wordStatus("hi", lake.word))
            }
            expect(WordStatus.NEW)
            learning.assertIsNotSelected()
            known.assertIsNotSelected()
            capture("ask-lake.png")
            learning.performClick()
            expect(WordStatus.LEARNING)
            learning.assertIsSelected()
            known.assertIsNotSelected()
            capture("ask-learning.png")
            known.performClick()
            expect(WordStatus.KNOWN)
            known.assertIsSelected()
            learning.assertIsNotSelected()
            capture("ask-known.png")
            learning.performClick()
            expect(WordStatus.LEARNING)
            learning.assertIsSelected()
            known.assertIsNotSelected()
            rule.runOnIdle {
                assertTrue(draft.text.value.isEmpty())
            }
            field.performTextInput("A draft")
            suggestion.assertIsDisplayed()
            shell("input keyevent BACK")
            waitFor("home-date")
            suggestion.assertDoesNotExist()
            rule.runOnIdle {
                lastLockWord.shown(fireworks.copy(savedWord = fireworks.word))
                lastLockWord.unlocked(2)
                assertEquals("A draft", draft.text.value)
            }
            suggestion.assertDoesNotExist()
            field.performClick()
            waitFor("ask-lock-word")
            rule.waitUntil(10_000) { lastLockWord.recent?.status == WordStatus.LEARNING }
            learning.assertIsSelected()
            field.performTextReplacement("")
            capture("ask-saved.png")
            engine.setWordStatus("ja", fireworks.word, WordStatus.KNOWN)
            WordSync.vocabularyChanged()
            rule.waitUntil(10_000) { lastLockWord.recent?.status == WordStatus.KNOWN }
            known.assertIsSelected()
            learning.assertIsNotSelected()
            rule.runOnIdle { lastLockWord.clear() }
            suggestion.assertDoesNotExist()
            date.assertIsDisplayed()
            assertTrue(Ask.turns.value.isEmpty())
        } finally {
            if (ime == "null") shell("settings delete secure show_ime_with_hard_keyboard")
            else shell("settings put secure show_ime_with_hard_keyboard $ime")
            rule.runOnIdle { lastLockWord.clear() }
            engine.setWordStatus("hi", lake.word, original)
            engine.setWordStatus("ja", fireworks.word, originalJapanese)
        }
    }
}
