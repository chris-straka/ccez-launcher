package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.ccez.keys.core.Card
import uk.ccez.keys.core.Grade
import uk.ccez.keys.core.WordStatus
import uk.ccez.keys.core.ScreenWord

@RunWith(AndroidJUnit4::class)
class ReviewWordTest {
    @get:Rule val rule = createComposeRule()

    private val ja = ScreenWord("ja", "食べ物", "食べ物", "food", emptyList())
    private val zh = ScreenWord("zh", "好的", "好的", "okay", emptyList())
    private val grades = mutableListOf<Grade>()
    private val statuses = mutableListOf<WordStatus>()
    private val spoken = mutableListOf<Pair<String, String>>()
    private val ticks = mutableListOf<HapticFeedbackType>()
    private var skips = 0

    private fun capture(tag: String, name: String) {
        val bitmap = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun assertInk(text: String, ink: Int) {
        val bitmap = rule.onNodeWithText(text, useUnmergedTree = true)
            .assertIsDisplayed().captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue("Expected ${ink.toUInt().toString(16)} in $text", ink in pixels)
    }

    private fun show(w: ScreenWord, reading: String, loading: Boolean = false, card: Card? = null) {
        val ruby = if (loading) emptyList() else reviewRuby(Words.engine(App.instance), w.lang, w.word, reading)
        val entry = ReviewEntry(w.meaning, card = card, ruby = ruby, loading = loading)
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks.add(hapticFeedbackType)
            }
        }
        rule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                Box(Modifier.size(348.dp, 310.dp).background(Palette.bg).testTag("review-prompt")
                    .homeSwipes(onUp = { drawer++ }, onDown = { error("Unexpected shade") })) {
                    ReviewWord(w, entry, onRetry = {}, onSkip = { skips++ }, onGrade = { grades.add(it) },
                        onStatus = { statuses.add(it) }, say = { text, lang -> spoken.add(text to lang) })
                }
            }
        }
    }

    private var drawer = 0

    @Test fun slightMovementGradesButRealSwipesNeverGrade() {
        show(ja, "たべもの")
        val again = rule.onNodeWithTag("review-again")
        again.performTouchInput { swipe(center, center + Offset(0f, height / 4f), durationMillis = 135) }
        assertEquals(listOf(Grade.AGAIN), grades)
        assertEquals(0, skips)
        again.performTouchInput { swipe(center, center + Offset(width * 0.42f, 0f), durationMillis = 135) }
        assertEquals(1, skips)
        again.performTouchInput { swipe(center, center - Offset(0f, height * 2f), durationMillis = 135) }
        assertEquals(1, drawer)
        assertEquals(listOf(Grade.AGAIN), grades)
        assertEquals(listOf(HapticFeedbackType.Confirm), ticks)
    }

    @Test fun wordTapShowsSymbolsAndBrainInPlaceWithoutDictionaryLists() {
        val prompt = ScreenWord("ja", "練習", "練習", "practice", listOf("tr"))
        val card = Card(prompt.word, "", "れんしゅう", "", "", listOf("noun, suru verb, transitive"),
            listOf("practice", "extra dictionary sense"), "", WordStatus.LEARNING)
        show(prompt, card.reading, card = card)
        rule.onNodeWithContentDescription("Mark known").assertDoesNotExist()
        rule.onNodeWithTag("word:ja:練習").performClick()
        assertEquals(listOf("れんしゅう" to "ja"), spoken)
        rule.onNodeWithTag("word:ja:練習").assertIsDisplayed()
        rule.onNodeWithText("practice").assertIsDisplayed()
        for (label in listOf("noun", "verb", "transitive", "More options")) {
            rule.onNodeWithContentDescription(label).assertIsDisplayed()
        }
        for (text in listOf("noun, suru verb, transitive", "Learning", "Known", "More", "extra dictionary sense")) {
            rule.onNodeWithText(text).assertDoesNotExist()
        }
        capture("review-prompt", "review-symbols.png")
        rule.onNodeWithContentDescription("Mark known").performClick()
        assertEquals(listOf(WordStatus.KNOWN), statuses)
        assertTrue(grades.isEmpty())
    }

    @Test fun japaneseShowsFuriganaAndSpeaksTheDisplayedReadingOnlyOnTap() {
        show(ja, "たべもの")
        rule.onNodeWithText("Japanese").assertDoesNotExist()
        assertInk("た", furiganaInk(0))
        assertInk("食", furiganaInk(0))
        assertInk("べ", Palette.fg.toArgb())
        assertInk("もの", furiganaInk(1))
        assertInk("物", furiganaInk(1))
        capture("review-prompt", "review-word.png")
        assertTrue(spoken.isEmpty() && ticks.isEmpty())
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        rule.onNodeWithContentDescription("Mark known").assertIsDisplayed()
        capture("review-prompt", "review-tools.png")
        assertEquals(listOf("たべもの" to "ja"), spoken)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), ticks)
        rule.onNodeWithContentDescription("Hear word").performClick()
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        assertEquals(List(3) { "たべもの" to "ja" }, spoken)
        assertEquals(3, ticks.size)
        rule.onNodeWithContentDescription("Close word tools").performClick()
        rule.onNodeWithTag("word:ja:食べ物").assertIsDisplayed()
        assertTrue(grades.isEmpty())
        rule.onNodeWithTag("word:ja:食べ物").performTouchInput { swipeLeft() }
        assertEquals(1, skips)
        assertEquals(3, spoken.size)
        assertTrue(grades.isEmpty())
    }

    @Test fun adjacentKanjiKeepTheirOwnFuriganaColorsWhenToolsAppear() {
        show(ScreenWord("ja", "学校", "学校", "school", emptyList()), "がっこう")
        assertTrue(furiganaInk(0) != furiganaInk(1))
        fun checkPairs() {
            assertInk("がっ", furiganaInk(0))
            assertInk("学", furiganaInk(0))
            assertInk("こう", furiganaInk(1))
            assertInk("校", furiganaInk(1))
        }
        checkPairs()
        capture("review-prompt", "review-kanji.png")
        rule.onNodeWithTag("word:ja:学校").performClick()
        rule.onNodeWithContentDescription("Mark known").assertIsDisplayed()
        checkPairs()
        assertEquals(listOf("がっこう" to "ja"), spoken)
        assertTrue(grades.isEmpty())
    }

    @Test fun chineseKeepsPinyinAndTheSameThreeGradesWhenToolsAppear() {
        show(zh, "hǎo de")
        rule.onNodeWithText("Chinese", useUnmergedTree = true).assertDoesNotExist()
        for ((reading, glyph) in listOf("hǎo" to "好", "de" to "的")) {
            val above = rule.onNodeWithText(reading, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val below = rule.onNodeWithText(glyph, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(above.bottom <= below.top)
            assertEquals(below.center.x, above.center.x, 1f)
        }
        capture("review-prompt", "review-pinyin.png")
        assertTrue(spoken.isEmpty() && ticks.isEmpty() && grades.isEmpty())
        val labels = listOf("Again", "Good", "Easy")
        for (label in labels) rule.onNodeWithText(label).assertIsDisplayed().performClick()
        rule.onNodeWithTag("word:zh:好的").performClick()
        rule.onNodeWithContentDescription("Mark known").assertIsDisplayed()
        rule.onNodeWithText("hǎo", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("de", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(listOf("好的" to "zh"), spoken)
        for (label in labels) rule.onNodeWithText(label).assertIsDisplayed().performClick()
        val expected = listOf(Grade.AGAIN, Grade.GOOD, Grade.EASY)
        assertEquals(expected + expected, grades)
        assertEquals(6, ticks.count { it == HapticFeedbackType.Confirm })
    }

    @Test fun aDictionaryDownloadDoesNotBlockPronunciationOrGrading() {
        show(ja, "", loading = true)
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        assertEquals(listOf("食べ物" to "ja"), spoken)
        rule.onNodeWithText("Good").assertIsDisplayed().performClick()
        assertEquals(listOf(Grade.GOOD), grades)
    }
}
