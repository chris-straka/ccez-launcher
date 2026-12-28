package uk.ccez.launcher

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HanziHelpTest {
    @get:Rule val rule = createComposeRule()

    @Test fun helpUsesTheWallpaperAccentForTheWordAndItsMatchingSound() {
        val previous = LockLetters.current.value
        try {
            val example = LetterExamples.hindi.single { it.word == "गणित" }
            LockLetters.show(example)
            rule.setContent { LetterHelp() }
            rule.onNodeWithTag("letter-help").performClick()
            for (text in listOf("ण", "गणित", "gaṇit")) {
                val image = rule.onNode(hasText(text) and hasAnyAncestor(hasTestTag("letter-example")))
                    .assertIsDisplayed().captureToImage().asAndroidBitmap()
                val pixels = IntArray(image.width * image.height)
                image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
                assertTrue(requireNotNull(example.style.accent) in pixels)
            }
            val dialog = rule.onNodeWithTag("letter-example").captureToImage().asAndroidBitmap()
            App.instance.filesDir.resolve("alphabet-help.png").outputStream().use {
                dialog.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            LockLetters.show(previous)
        }
    }

    @Test fun fireworksShowsTheReadingUsedInThisWord() {
        val previous = LockLetters.current.value
        try {
            LockLetters.show(LetterExamples.japanese.single { it.word == "花火" })
            rule.setContent { LetterHelp() }
            rule.onNodeWithTag("letter-help").performClick()
            for (text in listOf("花火", "fireworks", "はな", "flower", "び", "fire")) {
                rule.onNodeWithText(text).assertIsDisplayed()
            }
        } finally {
            LockLetters.show(previous)
        }
    }

    @Test fun gardenShowsBothCharactersAndTheWholeWordWithoutGrading() {
        val before = Today.reviewed.value
        val previous = LockLetters.current.value
        try {
            LockLetters.show(LetterExamples.chinese.single { it.word == "花园" })
            rule.setContent { LetterHelp() }
            rule.onNodeWithTag("letter-help").performClick()
            for (text in listOf("花园", "garden", "huā", "flower", "yuán", "garden, park")) {
                rule.onNodeWithText(text).assertIsDisplayed()
            }
            rule.onNodeWithContentDescription("Hear word").assertIsDisplayed()
            assertEquals(before, Today.reviewed.value)
            val dialog = rule.onNodeWithTag("letter-example").captureToImage().asAndroidBitmap()
            App.instance.filesDir.resolve("hanzi-help.png").outputStream().use {
                dialog.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } finally {
            LockLetters.show(previous)
        }
    }
}
