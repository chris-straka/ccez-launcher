package uk.ccez.launcher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReadingTest {
    @get:Rule val rule = createComposeRule()

    @Test fun chinesePinyinSitsOverItsOwnCharacters() {
        val parts = reviewRuby(Words.engine(App.instance), "zh", "好的", "hǎo de")
        assertEquals(listOf("好" to "hǎo", "的" to "de"), parts.map { it.text to it.rt })
        rule.setContent { ReadingHead(parts, lang = "zh") }
        rule.onNodeWithText("hǎo").assertIsDisplayed()
        rule.onNodeWithText("de").assertIsDisplayed()
    }

    @Test fun japaneseFuriganaLeavesKanaBare() {
        val parts = reviewRuby(Words.engine(App.instance), "ja", "食べ物", "たべもの")
        assertEquals(listOf("食" to "た", "べ" to "", "物" to "もの"), parts.map { it.text to it.rt })
        rule.setContent { ReadingHead(parts, lang = "ja") }
        rule.onNodeWithText("た").assertIsDisplayed()
        rule.onNodeWithText("べ").assertIsDisplayed()
        rule.onNodeWithText("もの").assertIsDisplayed()
    }

    @Test fun onlyTheExactPronunciationCanSplitACompound() {
        val engine = Words.engine(App.instance)
        fun pairs(kana: String) = reviewRuby(engine, "ja", "今日", kana).map { it.text to it.rt }
        assertEquals(listOf("今" to "こん", "日" to "にち"), pairs("こんにち"))
        assertEquals(listOf("今日" to "きょう"), pairs("きょう"))
    }
}
