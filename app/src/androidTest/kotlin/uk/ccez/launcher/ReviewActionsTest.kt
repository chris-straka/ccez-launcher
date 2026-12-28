package uk.ccez.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.ccez.keys.core.Card
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

@RunWith(AndroidJUnit4::class)
class ReviewActionsTest {
    @get:Rule val rule = createComposeRule()
    private val dir = Files.createTempDirectory(App.instance.cacheDir.toPath(), "card-actions").toFile()
    private val w = ScreenWord("fr", "lune", "la lune", "moon", emptyList())
    private val posts = AtomicInteger()
    private val downloads = AtomicInteger()
    @Volatile private var saved: String? = null

    private fun picture(): ByteArray {
        val image = Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val scene = Canvas(image)
        scene.drawColor(0xff142141.toInt())
        paint.color = 0xffffecbf.toInt()
        scene.drawCircle(370f, 169f, 108f, paint)
        paint.color = 0xff142141.toInt()
        scene.drawCircle(415f, 139f, 97f, paint)
        paint.color = 0xffc7e0ff.toInt()
        repeat(38) { i ->
            val x = ((i * 131) % 720).toFloat()
            if (x !in 250f..500f) scene.drawCircle(x, ((i * 73) % 360).toFloat(), 3f, paint)
        }
        return ByteArrayOutputStream().use {
            image.compress(Bitmap.CompressFormat.JPEG, 92, it)
            it.toByteArray()
        }
    }

    private fun show(limited: Boolean = false, server: String = "https://words.invalid") {
        val tools = ReviewTools(dir, dir, server, fetch = { url, body ->
            when {
                url.endsWith("/ai/deepseek/chat/completions") -> throw java.io.IOException("Offline")
                url.endsWith("/stuck/ask") -> {
                    posts.incrementAndGet()
                    saved = body!!.getString("meaning")
                    """{"tomorrow":$limited}""".toByteArray()
                }
                url.endsWith("/picture/8") -> { downloads.incrementAndGet(); picture() }
                url.endsWith("/stuck?target=en") -> {
                    if (posts.get() == 0) """{"words":[]}""".toByteArray()
                    else """{"words":[{"word":"lune","lang":"fr","picture":8,"meaning":"crescent moon",
                        "note":{"line":"La lune brille.","form":"lune","translation":"The moon shines.","hook":"Think of lunar."}}]}""".toByteArray()
                }
                else -> error("Unexpected request")
            }
        }, ai = { "the moon" })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.size(348.dp, 550.dp).background(Palette.bg).testTag("example-home").then(taps.watch)) {
                val card = Card(w.word, "", "", "feminine", "la", listOf("noun"),
                    listOf(w.meaning), "", WordStatus.LEARNING)
                ReviewWord(w, ReviewEntry(w.meaning, card), taps, onRetry = {}, onSkip = { error("Skipped") },
                    onGrade = { error("Graded") }, onStatus = { error("Changed status") }, say = { _, _ -> }, tools = tools)
            }
        }
        rule.onNodeWithTag("word:fr:lune").performClick()
    }

    private fun action(text: String) {
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText(text).assertIsDisplayed().performClick()
    }

    private fun shown(text: String) {
        rule.waitUntil(8_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun capture(tag: String, name: String) {
        val bitmap = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun revealSavedTranslationCancelRestoreAndMakeANewPictureWithoutGrading() {
        show()
        assertEquals(0, posts.get())
        action("Edit translation")
        shown("Use “the moon”")
        capture("translation-editor", "review-edit.png")
        rule.onNodeWithText("Use “the moon”").performClick()
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }
        shown("the moon")
        rule.onNodeWithTag("example-home").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        rule.onNodeWithText("the moon", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("the moon")
        action("Edit translation")
        rule.onNodeWithTag("translation-field").performTextReplacement("discard this")
        rule.onNodeWithText("Cancel").performClick()
        shown("the moon")
        assertEquals(0, posts.get())
        action("Make a picture")
        rule.waitUntil(8_000) { rule.onAllNodesWithContentDescription("Word picture").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Word picture").assertIsDisplayed()
        shown("the moon")
        rule.onNodeWithText("crescent moon").assertDoesNotExist()
        shown("La lune brille.")
        shown("The moon shines.")
        capture("example-home", "review-picture.png")
        assertEquals("the moon", saved)
        assertEquals(1, posts.get())
        action("New picture")
        rule.waitUntil(8_000) { posts.get() == 2 }
        action("Edit translation")
        rule.onNodeWithText("Use automatic translation").performClick()
        shown("crescent moon")
        rule.onNodeWithTag("example-home").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        rule.onNodeWithText("crescent moon", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("The moon shines.", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(2, posts.get())
        assertEquals(1, downloads.get())
    }

    @Test fun quotaDoesNotResubmitAndKeepsTheMenuUsable() {
        show(limited = true)
        action("Make a picture")
        shown("Daily picture limit reached. Queued for tomorrow.")
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Making a picture…").assertIsDisplayed()
        assertEquals(1, posts.get())
    }

    private fun homeWithExample(validPicture: Boolean = true): androidx.compose.runtime.State<Boolean> {
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, _ ->
            when {
                url.endsWith("/picture/8") -> {
                    val bytes = if (validPicture) picture() else byteArrayOf(1, 2, 3)
                    downloads.incrementAndGet()
                    bytes
                }
                url.endsWith("/stuck?target=en") -> """{"words":[{"lang":"fr","word":"lune","picture":8,"meaning":"the moon",
                    "note":{"line":"La lune brille.","form":"lune","translation":"The moon shines.","hook":"Think of lunar."}}]}""".toByteArray()
                else -> error("Unexpected request")
            }
        })
        val graded = mutableStateOf(false)
        rule.setContent {
            HomeScreen(
                onOpenDrawer = {}, onOpenSettings = {}, onSetHome = {}, onShade = {},
                onDoubleTap = {}, onLaunch = {}, onMenu = {},
            ) { taps ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (!graded.value) ReviewWord(
                        w, ReviewEntry(w.meaning, null), taps, onRetry = {}, onSkip = { error("Skipped") },
                        onGrade = { graded.value = true }, onStatus = { error("Changed status") },
                        say = { _, _ -> }, tools = tools, clickMotor = { true },
                    )
                }
            }
        }
        return graded
    }

    @Test fun invalidPictureLeavesTheHomeControlsAvailable() {
        homeWithExample(validPicture = false)
        rule.onNodeWithTag("word:fr:lune").performClick()
        rule.waitUntil(8_000) { downloads.get() > 0 }
        shown("La lune brille.")
        shown("moon")
        rule.onNodeWithText("the moon").assertDoesNotExist()
        rule.onNodeWithContentDescription("Word picture").assertDoesNotExist()
        rule.onNodeWithTag("ask-strip").assertIsDisplayed()
    }

    @Test fun onlyAVisiblePictureTakesOverHomeAndClosingItPreservesTheDraft() {
        val graded = homeWithExample()
        val ask = rule.onNodeWithTag("llm-ask")
        ask.performTextReplacement("A draft")
        val home = rule.onNodeWithTag("home")
        val area = rule.onNodeWithTag("home-empty")
        val height = area.fetchSemanticsNode().size.height
        fun reveal() {
            rule.onNodeWithTag("word:fr:lune").performClick()
            rule.waitUntil(8_000) { rule.onAllNodesWithContentDescription("Word picture").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("Word picture").assertIsDisplayed()
            shown("the moon")
            rule.onNodeWithText("moon").assertDoesNotExist()
            for (tag in listOf("clock", "home-date", "continue-strip", "ask-strip", "sketchpad", "pins")) {
                rule.onNodeWithTag(tag).assertDoesNotExist()
            }
            assertTrue(area.fetchSemanticsNode().size.height > height)
            for (tag in listOf("review-again", "review-good", "review-easy")) rule.onNodeWithTag(tag).assertIsDisplayed()
        }
        reveal()
        capture("home", "review-full.png")
        home.performTouchInput { click(Offset(4f, 4f)) }
        ask.assertIsDisplayed().assertTextEquals("A draft")
        rule.onNodeWithContentDescription("Word picture").assertDoesNotExist()
        assertFalse(graded.value)
        reveal()
        rule.onNodeWithTag("review-good").performClick()
        ask.assertIsDisplayed().assertTextEquals("A draft")
        assertTrue(graded.value)
    }

    @Test fun offlineEditingNeedsNoWordsServer() {
        show(server = "")
        action("Make a picture")
        shown("Set Words server in Settings")
        action("Edit translation")
        rule.onNodeWithTag("translation-field").performTextReplacement("moonlight")
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }
        shown("moonlight")
        assertEquals(0, posts.get())
    }

    @After fun clean() { dir.deleteRecursively() }
}
