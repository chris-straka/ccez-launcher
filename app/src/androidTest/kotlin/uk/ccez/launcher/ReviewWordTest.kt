package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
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
    private var clicks = 0
    private var hasMotor = true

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
        val taps = ReviewTaps()
        rule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                Box(Modifier.size(348.dp, 310.dp).background(Palette.bg).testTag("review-prompt")
                    .then(taps.watch).homeSwipes(onUp = { drawer++ }, onDown = { error("Unexpected shade") },
                        startsOnWord = { taps.wordTouch }),
                    contentAlignment = Alignment.Center) {
                    ReviewWord(w, entry, taps, onRetry = {}, onSkip = { skips++ }, onGrade = { grades.add(it) },
                        onStatus = { statuses.add(it) }, say = { text, lang -> spoken.add(text to lang) },
                        clickMotor = { clicks++; hasMotor })
                }
            }
        }
    }

    private var drawer = 0

    @Test fun verbGlossDropsTheNounArticleAndLabelsOnBothSidesOfTheReveal() {
        val word = ScreenWord("fr", "ressort", "le ressort", "it emerges", listOf("n"))
        val card = Card("ressort", "", "", "m", "le", listOf("noun", "verb"),
            listOf("spring", "third-person singular present indicative of ressortir"), "", WordStatus.LEARNING)
        show(word, "", card = card)
        rule.onNodeWithText("ressort", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("word:fr:ressort").performClick()
        rule.onNodeWithText("it emerges", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("le ressort", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("noun").assertDoesNotExist()
        rule.onNodeWithContentDescription("masculine").assertDoesNotExist()
        rule.onNodeWithContentDescription("present").assertIsDisplayed()
        assertEquals(listOf("ressort" to "fr"), spoken)
        capture("review-prompt", "review-homograph.png")
    }

    @Test fun japaneseChatShowsTheReadingAndBackReturnsToTheSameAnswer() {
        val word = ScreenWord("ja", "治療", "治療", "treatment", emptyList())
        show(word, "ちりょう")
        rule.onNodeWithTag("word:ja:治療").performClick()
        rule.onNodeWithContentDescription("More options").performClick()
        val beforeChat = ticks.size
        rule.onNodeWithText("Chat").assertIsDisplayed().performClick()
        rule.onNodeWithTag("word-chat").assertIsDisplayed()
        assertEquals(listOf(HapticFeedbackType.VirtualKey), ticks.drop(beforeChat))
        rule.onNodeWithText("Is this translation right?").assertIsDisplayed()
        capture("word-chat", "review-chat.png")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.onNodeWithTag("word-chat").assertDoesNotExist()
        rule.onNodeWithText("treatment").assertIsDisplayed()
        assertTrue(grades.isEmpty() && statuses.isEmpty() && skips == 0)
    }

    @Test fun wordStaysPutAndGrammarExplainsItselfWithoutBlockingOtherTaps() {
        val verb = Card("répercuter", "", "", "", "", listOf("verb"), listOf("to pass on"), "", WordStatus.LEARNING)
        show(ScreenWord("fr", "répercuter", "répercuter", "to pass on", listOf("v")), "", card = verb)
        val word = rule.onNodeWithTag("word:fr:répercuter")
        val grade = rule.onNodeWithTag("review-again")
        val before = word.fetchSemanticsNode().boundsInRoot
        grade.assertDoesNotExist()
        val options = rule.onNodeWithContentDescription("More options")
        val answer = rule.onNodeWithText("to pass on", useUnmergedTree = true)
        answer.assertDoesNotExist()
        rule.onNodeWithText(Locale.FRENCH.displayLanguage, useUnmergedTree = true).assertDoesNotExist()
        capture("review-prompt", "review-plain.png")
        word.performTouchInput { click() }
        answer.assertIsDisplayed()
        options.assertIsDisplayed()
        val button = grade.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        rule.onNodeWithContentDescription("Close word tools").assertDoesNotExist()
        rule.onNodeWithContentDescription("Hear word").assertDoesNotExist()
        rule.onNodeWithText("Mark known").assertDoesNotExist()
        rule.onNodeWithContentDescription("verb").assertDoesNotExist()
        rule.onNodeWithContentDescription("infinitive").performTouchInput { click() }
        rule.onNodeWithText("Infinitive · the base verb").assertIsDisplayed()
        assertEquals(before, word.fetchSemanticsNode().boundsInRoot)
        assertEquals(button, grade.fetchSemanticsNode().boundsInRoot)
        capture("review-prompt", "review-verb.png")
        word.performTouchInput { click() }
        assertEquals(List(2) { "répercuter" to "fr" }, spoken)
        options.assertIsDisplayed()
        rule.onNodeWithTag("review-prompt").performTouchInput { click(Offset(4f, 4f)) }
        options.assertDoesNotExist()
        answer.assertDoesNotExist()
        grade.assertDoesNotExist()
        assertEquals(before, word.fetchSemanticsNode().boundsInRoot)
        // The space the grades will take does nothing until the reveal.
        rule.onNodeWithTag("review-prompt").performTouchInput { click(button.center) }
        assertTrue(grades.isEmpty())
        word.performTouchInput { click() }
        grade.performTouchInput { click() }
        assertEquals(listOf(Grade.AGAIN), grades)
        options.assertDoesNotExist()
    }

    @Test fun gradualSwipeFromTheWordOpensTheDrawerBeforeReleaseWithoutSpeakingOrGrading() {
        show(ja, "たべもの")
        val word = rule.onNodeWithTag("word:ja:食べ物")
        val dp = with(rule.density) { 1.dp.toPx() }
        fun drag() {
            word.performTouchInput {
                down(center)
                for (step in 1..7) moveTo(center - Offset(0f, 3 * step * dp), delayMillis = 20)
            }
        }
        drag()
        try {
            rule.runOnIdle { assertEquals(1, drawer) }
        } finally {
            word.performTouchInput { up() }
        }
        assertTrue(spoken.isEmpty())
        word.performTouchInput { click() }
        assertEquals(1, spoken.size)
        drag()
        word.performTouchInput { up() }
        rule.runOnIdle {
            assertEquals(2, drawer)
            assertEquals(1, spoken.size)
            assertEquals(0, skips)
            assertTrue(grades.isEmpty() && statuses.isEmpty())
        }
    }

    @Test fun eachGradeOpensTheDrawerDuringTheSwipeWithoutClicking() {
        show(ja, "たべもの")
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        val travel = with(rule.density) { Offset(12.dp.toPx(), -21.dp.toPx()) }
        for ((index, name) in listOf("again", "good", "easy").withIndex()) {
            val button = rule.onNodeWithTag("review-$name")
            button.performTouchInput {
                down(center)
                moveTo(center + travel, delayMillis = 48)
            }
            try {
                rule.runOnIdle { assertEquals("opens before release", index + 1, drawer) }
            } finally {
                button.performTouchInput { up() }
            }
            assertEquals(index + 1, drawer)
        }
        assertTrue(grades.isEmpty() && statuses.isEmpty())
        assertEquals(listOf(HapticFeedbackType.VirtualKey), ticks)
        assertEquals(0, clicks)
        assertEquals(0, skips)
    }

    @Test fun slightMovementGradesButRealSwipesNeverGrade() {
        show(ja, "たべもの")
        hasMotor = false
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        val again = rule.onNodeWithTag("review-again")
        again.performTouchInput { swipe(center, center + Offset(0f, height / 4f), durationMillis = 135) }
        assertEquals(listOf(Grade.AGAIN), grades)
        assertEquals(0, skips)
        again.performTouchInput { swipe(center, center + Offset(width * 0.42f, 0f), durationMillis = 135) }
        assertEquals(1, skips)
        again.performTouchInput { swipe(center, center - Offset(0f, height * 2f), durationMillis = 135) }
        assertEquals(1, drawer)
        assertEquals(listOf(Grade.AGAIN), grades)
        assertEquals(1, clicks)
        assertEquals(listOf(HapticFeedbackType.VirtualKey, HapticFeedbackType.Confirm), ticks)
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
        rule.onNodeWithContentDescription("verb").assertDoesNotExist()
        for (label in listOf("noun", "transitive", "More options")) {
            rule.onNodeWithContentDescription(label).assertIsDisplayed()
        }
        for (text in listOf("noun, suru verb, transitive", "Learning", "Known", "More", "extra dictionary sense")) {
            rule.onNodeWithText(text).assertDoesNotExist()
        }
        capture("review-prompt", "review-symbols.png")
        val noun = rule.onNodeWithContentDescription("noun")
        val transitive = rule.onNodeWithContentDescription("transitive")
        val left = noun.fetchSemanticsNode().boundsInRoot
        val right = transitive.fetchSemanticsNode().boundsInRoot
        with(rule.density) {
            assertEquals(48.dp.toPx(), left.height, 1f)
            assertEquals(82.dp.toPx(), right.right - left.left, 2f)
        }
        noun.performTouchInput { click() }
        rule.onNodeWithText("Noun").assertIsDisplayed()
        transitive.assertDoesNotExist()
        noun.performTouchInput { click() }
        transitive.performTouchInput { click() }
        noun.assertDoesNotExist()
        rule.onNodeWithText("Transitive · takes a direct object").assertIsDisplayed()
        transitive.performTouchInput { click() }
        noun.assertIsDisplayed()
        rule.onNodeWithContentDescription("More options").performTouchInput { click() }
        rule.onNodeWithText("Edit translation").assertIsDisplayed()
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        rule.onNodeWithText("Mark known").assertIsDisplayed().performClick()
        assertEquals(listOf(WordStatus.KNOWN), statuses)
        assertTrue(grades.isEmpty())
    }

    @Test fun japaneseShowsFuriganaAndSpeaksTheDisplayedReadingOnlyOnTap() {
        show(ja, "たべもの")
        rule.onNodeWithText("food", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Japanese").assertDoesNotExist()
        assertInk("た", furiganaInk(0))
        assertInk("食", furiganaInk(0))
        assertInk("べ", Palette.fg.toArgb())
        assertInk("もの", furiganaInk(1))
        assertInk("物", furiganaInk(1))
        capture("review-prompt", "review-word.png")
        assertTrue(spoken.isEmpty() && ticks.isEmpty())
        val glyph = rule.onNodeWithText("食", useUnmergedTree = true)
        val before = glyph.fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        rule.onNodeWithText("food").assertIsDisplayed()
        rule.onNodeWithContentDescription("More options").assertIsDisplayed()
        assertEquals(before, glyph.fetchSemanticsNode().boundsInRoot)
        capture("review-prompt", "review-tools.png")
        assertEquals(listOf("たべもの" to "ja"), spoken)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), ticks)
        repeat(2) { rule.onNodeWithTag("word:ja:食べ物").performTouchInput { click() } }
        assertEquals(List(3) { "たべもの" to "ja" }, spoken)
        assertEquals(3, ticks.size)
        rule.onNodeWithTag("review-prompt").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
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
        rule.onNodeWithContentDescription("More options").assertIsDisplayed()
        checkPairs()
        assertEquals(listOf("がっこう" to "ja"), spoken)
        assertTrue(grades.isEmpty())
    }

    @Test fun chineseKeepsPinyinAndShowsTheThreeGradesWithTheAnswer() {
        show(zh, "hǎo de")
        rule.onNodeWithText("okay", useUnmergedTree = true).assertDoesNotExist()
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
        for (label in labels) rule.onNodeWithText(label).assertDoesNotExist()
        rule.onNodeWithTag("word:zh:好的").performClick()
        rule.onNodeWithText("okay").assertIsDisplayed()
        rule.onNodeWithContentDescription("More options").assertIsDisplayed()
        rule.onNodeWithText("hǎo", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("de", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("好", useUnmergedTree = true).performTouchInput { click() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("女").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("女").assertIsDisplayed()
        rule.onNodeWithText("子").assertIsDisplayed()
        capture("letter-dialog", "review-han.png")
        rule.onNodeWithContentDescription("Back to word").performClick()
        assertEquals(listOf("好的" to "zh"), spoken)
        for (label in labels) rule.onNodeWithText(label).assertIsDisplayed()
        for ((i, label) in labels.withIndex()) {
            // Grading closes the answer. Home would show the next word here.
            if (i > 0) rule.onNodeWithTag("word:zh:好的").performClick()
            rule.onNodeWithText(label).performClick()
            rule.onNodeWithText(label).assertDoesNotExist()
        }
        assertEquals(listOf(Grade.AGAIN, Grade.GOOD, Grade.EASY), grades)
        assertEquals(3, clicks)
        assertEquals(List(3) { HapticFeedbackType.VirtualKey }, ticks)
    }

    @Test fun aDictionaryDownloadDoesNotBlockPronunciationOrGrading() {
        show(ja, "", loading = true)
        rule.onNodeWithTag("word:ja:食べ物").performClick()
        assertEquals(listOf("食べ物" to "ja"), spoken)
        rule.onNodeWithText("Good").assertIsDisplayed().performClick()
        assertEquals(listOf(Grade.GOOD), grades)
    }
}
