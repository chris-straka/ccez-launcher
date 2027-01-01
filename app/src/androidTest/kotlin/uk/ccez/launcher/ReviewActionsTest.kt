package uk.ccez.launcher

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import uk.ccez.keys.core.Engine
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.HomeSense
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.json.JSONObject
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
    private val moonProposal = """[{"synonyms":["the moon"],"examples":[{"line":"La lune se lève.",
        "form":"lune","translation":"The moon rises.","focus":"the moon","cue":"se lève"}]}]"""
    private val posts = AtomicInteger()
    private val downloads = AtomicInteger()
    private val spoken = mutableListOf<Pair<String, String>>()
    @Volatile private var sharedReady = false

    private fun picture(sky: Int = 0xff142141.toInt()): ByteArray {
        val image = Bitmap.createBitmap(720, 360, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val scene = Canvas(image)
        scene.drawColor(sky)
        paint.color = 0xffffecbf.toInt()
        scene.drawCircle(370f, 169f, 108f, paint)
        paint.color = sky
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

    private fun show(server: String = "https://words.invalid") {
        val tools = ReviewTools(dir, dir, server, fetch = { url, body ->
            when {
                url.endsWith("/ai/deepseek/chat/completions") || url.endsWith("/review/suggest") -> throw java.io.IOException("Offline")
                body != null -> { posts.incrementAndGet(); error("Unexpected picture request") }
                url.endsWith("/picture/8") -> { downloads.incrementAndGet(); picture() }
                url.endsWith("/stuck?target=en") -> {
                    if (!sharedReady) """{"words":[{"word":"lune","lang":"fr",
                        "note":{"line":"La lune se lève.","form":"lune","translation":"The moon rises."}}]}""".toByteArray()
                    else """{"words":[{"word":"lune","lang":"fr","picture":8,"meaning":"crescent moon",
                        "note":{"line":"La lune brille.","form":"lune","translation":"The moon shines.","hook":"Think of lunar."}}]}""".toByteArray()
                }
                else -> error("Unexpected request")
            }
        }, ai = { if (server.isEmpty()) null else moonProposal })
        if (tools.connected) tools.refresh(w)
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

    private fun captureMenu(name: String) {
        rule.waitForIdle()
        val menu = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(menu.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun lookupShows(gloss: String) {
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("lookup-meaning") and hasText(gloss), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shown(text: String) {
        rule.waitUntil(8_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).assertIsDisplayed()
    }

    private fun tapTranslation() {
        rule.onNodeWithTag("review-meaning").assertIsDisplayed().performTouchInput { click() }
    }

    private fun examplesHidden() {
        for (tag in listOf("picture-example", "example-sentence", "example-pages", "example-count")) {
            rule.onNodeWithTag(tag, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    private fun capture(tag: String, name: String) {
        val bitmap = rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        App.instance.filesDir.resolve(name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun savedTranslationAndSharedPictureRefreshWithoutRequestingAReplacement() {
        show()
        assertEquals(0, posts.get())
        action("Edit translation")
        shown("Keep one card")
        rule.onNodeWithText("Current").performClick()
        shown("Use “the moon”")
        capture("sense-editor", "review-edit.png")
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
        shown("Keep one card")
        rule.onNodeWithText("Current").performClick()
        rule.onNodeWithTag("translation-field").performTextReplacement("discard this")
        rule.onNodeWithContentDescription("Cancel").performClick()
        shown("the moon")
        assertEquals(0, posts.get())
        shown("La lune se lève.")
        rule.onNodeWithContentDescription("More options").performClick()
        shown("Edit translation")
        rule.onNodeWithText("New illustrated example").assertDoesNotExist()
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.onNodeWithTag("example-home").performTouchInput { click(Offset(4f, 4f)) }
        sharedReady = true
        rule.onNodeWithTag("word:fr:lune").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithContentDescription("Word picture").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Word picture").assertIsDisplayed()
        shown("the moon")
        rule.onNodeWithText("crescent moon").assertDoesNotExist()
        shown("La lune brille.")
        shown("The moon shines.")
        capture("example-home", "review-picture.png")
        assertEquals(0, posts.get())
        action("Edit translation")
        shown("Keep one card")
        rule.onNodeWithText("Current").performClick()
        rule.onNodeWithText("Use automatic translation").performClick()
        shown("crescent moon")
        rule.onNodeWithTag("example-home").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        rule.onNodeWithText("crescent moon", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("The moon shines.", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(0, posts.get())
        assertEquals(1, downloads.get())
    }

    @Test fun flaggedExampleReusesLinkedArtEvenWhenTheDownloadFails() {
        val example = HomeExample("La lune se lève.", "The moon rises.", "lune", "moon")
        val sense = HomeSense(0uL, "moon", listOf(example.copy(picture = 8uL),
            example.copy(art = 11uL, line = "La lune brille.")), suggestPicture = true)
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            if (body != null) posts.incrementAndGet()
            assertTrue(url.endsWith("/picture/8") || url.endsWith("/example/11"))
            downloads.incrementAndGet()
            throw ReviewHttpError(404)
        })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("linked").then(taps.watch)) {
                ReviewWord(w, ReviewEntry(w.meaning), taps, {}, {}, {}, {}, { _, _ -> }, tools, sense = sense)
            }
        }
        assertEquals(0, downloads.get())
        repeat(2) { i ->
            rule.onNodeWithTag("word:fr:lune").performClick()
            rule.waitUntil(8_000) { downloads.get() == 2 * (i + 1) }
            rule.onNodeWithText("Make a picture").assertDoesNotExist()
            rule.onNodeWithText("Retry picture").assertDoesNotExist()
            rule.onNodeWithTag("linked").performTouchInput { click(Offset(4f, 4f)) }
            rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        }
        assertEquals(0, posts.get())
    }

    @Test fun onlyTheRevealedPromptCanRequestArtOnANonzeroPage() {
        val first = HomeExample("La lune se lève.", "The moon rises.", "lune", "moon")
        val second = HomeExample("La lune brille.", "The moon shines.", "lune", "moon")
        val sense = HomeSense(0uL, "moon", listOf(first, second), suggestPicture = true)
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            when {
                url.endsWith("/stuck/example") -> {
                    posts.incrementAndGet()
                    assertEquals(second.line, checkNotNull(body).getString("line"))
                    assertTrue(body.getBoolean("automatic"))
                    """{"id":17}""".toByteArray()
                }
                url.endsWith("/stuck/example/17") -> { downloads.incrementAndGet(); picture() }
                else -> error("Unexpected request")
            }
        })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("prompt-art").then(taps.watch)) {
                ReviewWord(w, ReviewEntry(w.meaning), taps, {}, {}, {}, {}, { _, _ -> }, tools,
                    sense = sense, promptPage = 1)
            }
        }
        shown(second.line)
        assertEquals(0, posts.get())
        val word = rule.onNodeWithTag("word:fr:lune")
        word.performClick()
        rule.waitUntil(8_000) { downloads.get() == 1 && taps.pictureVisible }
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        capture("prompt-art", "review-single-picture.png")
        rule.onNodeWithTag("example-previous").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("example-count").assertTextEquals("1 / 2")
        rule.onNodeWithTag("prompt-art").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("More options").assertDoesNotExist()
        word.performClick()
        rule.waitForIdle()
        assertEquals(1, posts.get())
        assertEquals(1, downloads.get())
    }

    /** Exercise Ask's real Messenger protocol without installing LLM or sending anything off-device. */
    private class TestLlm(base: Context) : ContextWrapper(base) {
        val requests = mutableListOf<JSONArray>()
        val chats = mutableSetOf<String>()
        var bound = false
        var available = true
        private val service = Messenger(object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                requests.add(JSONArray(msg.data.getString("messages")))
                chats.add(msg.data.getString("chat")!!)
                val reply = Message.obtain(null, if (requests.size == 1) 4 else 3)
                reply.data.putLong("id", msg.data.getLong("id"))
                reply.data.putString("text", when (requests.size) {
                    1 -> "Offline"
                    2 -> "Yes, la lune means the moon."
                    else -> "Lune is feminine."
                })
                msg.replyTo.send(reply)
            }
        })
        override fun getApplicationContext(): Context = this
        override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
            if (!available) return false
            bound = true
            conn.onServiceConnected(service.component, this.service.binder)
            return true
        }
        override fun unbindService(conn: ServiceConnection) { bound = false }
    }

    private lateinit var llm: TestLlm

    private fun homeWithExample(
        validPicture: Boolean = true, waitForPicture: CountDownLatch? = null,
    ): androidx.compose.runtime.State<Boolean> {
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, _ ->
            when {
                url.endsWith("/review/selection") ->
                    """{"word":"lune","meaning":"the moon","status":"learning"}""".toByteArray()
                url.endsWith("/picture/8") -> {
                    waitForPicture?.await(12, TimeUnit.SECONDS)
                    val bytes = if (validPicture) picture() else byteArrayOf(1, 2, 3)
                    downloads.incrementAndGet()
                    bytes
                }
                url.endsWith("/stuck?target=en") -> """{"words":[{"lang":"fr","word":"lune","picture":8,"meaning":"the moon",
                    "note":{"line":"La lune brille.","form":"lune","translation":"The moon shines.","hook":"Think of lunar."}}]}""".toByteArray()
                else -> error("Unexpected request")
            }
        })
        if (waitForPicture == null && validPicture) {
            tools.refresh(w)
            checkNotNull(tools.picture(8))
        }
        val graded = mutableStateOf(false)
        rule.setContent {
            HomeScreen(
                onOpenDrawer = {}, onOpenSettings = {}, onSetHome = {}, onShade = {},
                onDoubleTap = {}, onLaunch = {}, onMenu = {},
            ) { taps ->
                val base = LocalContext.current
                llm = remember(base) { TestLlm(base) }
                CompositionLocalProvider(LocalContext provides llm) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (taps.showing && !graded.value) ReviewWord(
                            w, ReviewEntry(w.meaning, null), taps, onRetry = {}, onSkip = { error("Skipped") },
                            onGrade = { graded.value = true }, onStatus = { error("Changed status") },
                            say = { text, lang -> spoken.add(text to lang) }, tools = tools, clickMotor = { true },
                        )
                    }
                }
            }
        }
        showHomeCard()
        return graded
    }

    private fun showHomeCard() {
        rule.onNodeWithTag("word:fr:lune").assertDoesNotExist()
        rule.onNodeWithTag("review-handle").performTouchInput { click() }
    }

    @Test fun wordAndGradesStayPutThroughTheSentencePictureAndDismissal() {
        val ready = CountDownLatch(1)
        val graded = homeWithExample(waitForPicture = ready)
        val home = rule.onNodeWithTag("home")
        val word = rule.onNodeWithTag("word:fr:lune")
        fun bounds(vararg tags: String) = tags.map {
            rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        fun bounds() = bounds("word:fr:lune", "review-again", "review-good", "review-easy")
        val closed = bounds("word:fr:lune")
        rule.onNodeWithTag("review-good").assertDoesNotExist()
        capture("home", "review-before.png")
        val start: List<androidx.compose.ui.geometry.Rect>
        try {
            word.performTouchInput { click() }
            shown("moon")
            shown("La lune brille.")
            rule.onNodeWithContentDescription("Word picture").assertDoesNotExist()
            start = bounds()
            assertEquals(closed, bounds("word:fr:lune"))
            rule.onNodeWithTag("review-meaning", useUnmergedTree = true).assertTextEquals("moon")
            capture("home", "review-waiting.png")
        } finally {
            ready.countDown()
        }
        rule.waitUntil(8_000) { rule.onAllNodesWithContentDescription("Word picture").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Word picture").assertIsDisplayed()
        rule.onNodeWithTag("review-meaning", useUnmergedTree = true).assertTextEquals("moon")
        assertEquals(start, bounds())
        capture("home", "review-loaded.png")
        val image = rule.onNodeWithContentDescription("Word picture")
        val imageBounds = image.fetchSemanticsNode().boundsInRoot
        shown("La lune brille.")
        assertEquals(start, bounds())
        assertEquals(imageBounds, image.fetchSemanticsNode().boundsInRoot)
        home.performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithContentDescription("Word picture").assertDoesNotExist()
        rule.onNodeWithTag("review-good").assertDoesNotExist()
        showHomeCard()
        assertEquals(closed, bounds("word:fr:lune"))
        word.performClick()
        assertEquals(start, bounds())
        rule.onNodeWithTag("review-meaning", useUnmergedTree = true).assertTextEquals("the moon")
        shown("The moon shines.")
        capture("home", "review-cached.png")
        assertEquals(1, downloads.get())
        assertFalse(graded.value)
    }

    @Test fun homeFadesAsOneWhileThePromptStaysStill() {
        homeWithExample()
        val word = rule.onNodeWithTag("word:fr:lune")
        val before = word.fetchSemanticsNode().boundsInRoot
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        try {
            word.performClick()
            rule.mainClock.advanceTimeBy(112)
            capture("home", "review-fade.png")
            assertEquals(before, word.fetchSemanticsNode().boundsInRoot)
        } finally {
            rule.mainClock.autoAdvance = true
        }
        shown("the moon")
        rule.onNodeWithTag("ask-strip").assertDoesNotExist()
        rule.onNodeWithTag("home").performTouchInput { click(Offset(4f, 4f)) }
        rule.onNodeWithTag("ask-strip").assertIsDisplayed()
        showHomeCard()
        assertEquals(before, word.fetchSemanticsNode().boundsInRoot)
    }

    @Test fun tappingAWrappedTranslationKeepsTheReviewInPlace() {
        val word = ScreenWord("fr", "cotisation", "la cotisation", "contribution", emptyList())
        val label = "social insurance contribution"
        val meaning = "$label, social security contribution, pension contribution"
        val line = "Ma cotisation est prélevée sur mon salaire chaque mois."
        val example = HomeExample(line, "My social insurance contribution is deducted from my pay every month.", "cotisation", label)
        val sense = HomeSense(0uL, meaning, listOf(example))
        val tools = ReviewTools(dir, dir, "")
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch), contentAlignment = Alignment.Center) {
                Box(Modifier.size(320.dp, 480.dp).testTag("wrapped-review")) {
                    ReviewWord(word, ReviewEntry(word.meaning), taps, {}, { error("Skipped") },
                        { error("Graded") }, { error("Status changed") }, { text, lang -> spoken.add(text to lang) },
                        tools, sense = sense)
                }
            }
        }
        val prompt = rule.onNodeWithTag("word:fr:cotisation")
        fun anchors() = listOf("word:fr:cotisation", "review-meaning", "review-again", "review-good", "review-easy")
            .map { rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        prompt.performClick()
        val initial = anchors()
        rule.onNodeWithTag("review-meaning").assertTextEquals(label)
        shown(line)
        tapTranslation()
        examplesHidden()
        rule.onNodeWithTag("review-meaning").assertTextEquals(label)
        capture("wrapped-review", "review-wrapped.png")
        tapTranslation()
        shown(line)
        assertEquals(initial, anchors())
        capture("wrapped-review", "review-wrapped-open.png")
        rule.onNodeWithTag("example-pages").performTouchInput { swipeUp() }
        assertEquals(initial, anchors())
        tapTranslation()
        examplesHidden()
        assertEquals(initial, anchors())
        assertEquals(listOf("cotisation" to "fr"), spoken)
        prompt.performTouchInput { click(Offset(center.x, height * 0.2f)) }
        assertEquals(2, spoken.size)
        examplesHidden()
    }

    private fun tapLetter(tag: String, index: Int, waitFor: String = "sentence-word") {
        val text = rule.onNodeWithTag(tag, useUnmergedTree = true)
        val layouts = mutableListOf<TextLayoutResult>()
        text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val letter = layouts.single().getBoundingBox(index)
        text.performTouchInput {
            // Reopening the same word is a separate tap, outside text selection's double-tap window.
            advanceEventTime(600L)
            click(Offset(letter.right - 1f, letter.center.y))
        }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag(waitFor).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun accentSwatchesApplyImmediatelyAndSurviveRestore() {
        val app = App.instance
        val key = SettingDefs.ACCENT
        val previous = app.settings.getJson(key)
        val settings = LauncherSettings(dir, app.launcherLog)
        assertEquals("blue", settings.get(key))
        assertTrue(runCatching { settings.set(key, "invalid") }.isFailure)
        val pen = Pens.last()
        try {
            app.settings.set(key, "blue")
            rule.setContent { SettingsScreen({}, {}) }
            val blue = rule.onNodeWithTag("accent:blue")
            val peach = rule.onNodeWithContentDescription("Peach accent")
            blue.assertIsSelected()
            peach.assertIsNotSelected().performClick().assertIsSelected()
            blue.assertIsNotSelected()
            assertEquals(Palette.accents.getValue("peach"), Palette.accent)
            assertEquals(pen, Pens.last())
            capture("settings", "accent-peach.png")
            settings.replaceAll(SettingDefs.validated(JSONObject(app.settings.toJson())))
            assertEquals("peach", LauncherSettings(dir, app.launcherLog).get(key))
            blue.performClick().assertIsSelected()
            assertEquals(Palette.accents.getValue("blue"), Palette.accent)
        } finally {
            app.settings.set(key, previous)
        }
    }

    @Test fun reviewLanguagesStartWithFrenchAndSaveOnlyTheSelection() {
        val settings = LauncherSettings(dir, App.instance.launcherLog)
        settings.replaceAll(SettingDefs.validated(JSONObject("""{"words.langs":0}""")))
        assertEquals(listOf("fr"), settings.reviewLanguages())
        val key = SettingDefs.REVIEW_LANGUAGES
        for (invalid in listOf("0", """["zz"]""")) {
            assertTrue(runCatching { settings.set(key, invalid) }.isFailure)
        }
        val app = App.instance
        val previous = app.settings.getJson(key)
        try {
            app.settings.set(key, """["fr"]""")
            rule.setContent { SettingsScreen({}, {}) }
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("setting:$key"))
            val french = rule.onNodeWithTag("review-language:fr")
            french.assertIsOn()
            rule.onNodeWithText("French").assertDoesNotExist()
            rule.onNodeWithContentDescription("French").assertIsOn()
            rule.onNodeWithTag("review-language:ko").assertIsOff()
            rule.onNodeWithTag("setting:$key").performScrollTo()
            capture("settings", "review-languages.png")
            french.performClick()
            french.assertIsOff()
            assertTrue(app.settings.reviewLanguages().isEmpty())
            for (code in listOf("hi", "ko")) rule.onNodeWithTag("review-language:$code").performClick().assertIsOn()
            rule.onNodeWithText("2 selected").assertDoesNotExist()
            val restored = SettingDefs.validated(JSONObject(app.settings.toJson()))
            settings.replaceAll(restored)
            assertEquals(listOf("ko", "hi"), LauncherSettings(dir, App.instance.launcherLog).reviewLanguages())
        } finally {
            app.settings.set(key, previous)
            app.settingsChanged()
        }
    }

    @Test fun revealedLettersShowJamoAndHindiMarksWithoutGrading() {
        val term = mutableStateOf(ScreenWord("ko", "한국", "한국", "Korea", emptyList()))
        val tools = ReviewTools(dir, dir, "")
        val taps = ReviewTaps()
        rule.setContent {
            val face = term.value
            Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                ReviewWord(face, ReviewEntry(face.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                    { error("Changed status") }, { word, lang -> spoken.add(word to lang) }, tools)
            }
        }
        fun inspect() {
            val face = term.value
            rule.onNodeWithTag("word:${face.lang}:${face.word}").performTouchInput { click() }
            rule.onNodeWithTag("letter-parts").assertDoesNotExist()
            tapLetter("review-spelling", 0, "letter-parts")
        }
        inspect()
        for (part in listOf("한", "ㅎ", "ㅏ", "ㄴ")) shown(part)
        capture("letter-dialog", "review-korean.png")
        rule.onNodeWithContentDescription("Hear word").assertDoesNotExist()
        rule.onNodeWithContentDescription("Back to word").performClick()
        tapLetter("review-spelling", 1, "letter-parts")
        shown("국")
        shown("ㅜ")
        rule.onNodeWithContentDescription("Back to word").performClick()
        rule.onNodeWithTag("review-meaning", useUnmergedTree = true).assertIsDisplayed().assertTextEquals(term.value.meaning)
        rule.runOnIdle { term.value = ScreenWord("hi", "किताब", "किताब", "book", emptyList()) }
        inspect()
        for (part in listOf("कि", "क", "◌ि")) shown(part)
        capture("letter-dialog", "review-hindi.png")
        rule.onNodeWithContentDescription("Back to word").performClick()
        rule.onNodeWithTag("review-meaning", useUnmergedTree = true).assertIsDisplayed().assertTextEquals(term.value.meaning)
        assertEquals(listOf("한국" to "ko", "किताब" to "hi"), spoken)
    }

    @Test fun exampleTapStartsAtTheSelectedSyllableAndAllowsSwitching() {
        val engine = Engine(dir.resolve("letters").path)
        val tools = ReviewTools(dir, dir, "", senseEngine = { engine })
        val term = ScreenWord("ko", "한국", "한국", "Korea", emptyList())
        val example = HomeExample("저는 한국에 가요.", "I am going to Korea.", "한국", "Korea")
        val sense = HomeSense(0uL, "Korea", listOf(example))
        val taps = ReviewTaps()
        try {
            rule.setContent {
                Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                    ReviewWord(term, ReviewEntry(term.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                        { error("Changed status") }, { _, _ -> }, tools, sense = sense, promptPage = 0)
                }
            }
            rule.onNodeWithTag("word:ko:한국").performClick()
            tapLetter("review-context", 4)
            shown("국")
            shown("ㅜ")
            tapLetter("review-context", 3)
            shown("한")
            shown("ㅎ")
            rule.onNodeWithContentDescription("Close lookup").performClick()
            rule.onNodeWithTag("review-meaning").assertIsDisplayed()
        } finally {
            engine.close()
        }
    }

    @Test fun tappedSentenceWordsShowTheirGrammar() {
        val engine = Engine(dir.resolve("grammar").path)
        val dictionary = dir.resolve("grammar.tsv.gz")
        java.util.zip.GZIPOutputStream(dictionary.outputStream()).bufferedWriter().use {
            it.write("en\t[\"\",[[\"preposition\",\"\",[\"in\"]],[\"pronoun\",\"\",[\"of it\"]]],[]]\n")
            it.write("entrant\t[\"\",[[\"adjective\",\"\",[\"incoming\"]]],[[\"entrer\",\"present participle of entrer\"]]]\n")
            it.write("retirer\t[\"\",[[\"verb\",\"\",[\"to take off\"]]],[]]\n")
            it.write("retire\t[\"\",[],[[\"retirer\",\"inflection of retirer: first/third-person singular present indicative/subjunctive\"]]]\n")
            it.write("manteau\t[\"\",[[\"noun\",\"m\",[\"coat\"]]],[]]\n")
        }
        engine.installDictionary("fr", dictionary.path)
        val line = "Il retire son manteau en entrant."
        val term = ScreenWord("fr", "en", "en", "while", emptyList())
        val sense = HomeSense(0uL, "while", listOf(HomeExample(line, "He takes off his coat as he comes in.", "en", "while")))
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { _, body ->
            val (head, gloss) = when (requireNotNull(body).getString("term")) {
                "en" -> "en" to "while"
                "entrant" -> "entrer" to "coming in"
                "retire" -> "retirer" to "take off"
                else -> "manteau" to "coat"
            }
            JSONObject().put("word", head).put("meaning", gloss).put("status", "known").toString().toByteArray()
        }, senseEngine = { engine })
        val taps = ReviewTaps()
        try {
            rule.setContent {
                Box(Modifier.fillMaxSize().background(Palette.bg).testTag("grammar").then(taps.watch)) {
                    ReviewWord(term, ReviewEntry(term.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                        { error("Changed status") }, { text, _ -> spoken.add(text to "fr") }, tools, sense = sense, promptPage = 0)
                }
            }
            rule.onNodeWithTag("word:fr:en").performClick()
            val sentence = rule.onNodeWithTag("review-context", useUnmergedTree = true)
            val place = sentence.fetchSemanticsNode().boundsInRoot
            fun icon(label: String) {
                rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
                rule.onNodeWithContentDescription(label).assertIsDisplayed()
            }
            fun highlighted(): String {
                val layouts = mutableListOf<TextLayoutResult>()
                sentence.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                return layouts.single().layoutInput.text.spanStyles.single().let { line.substring(it.start, it.end) }
            }
            // The card's own word, before any tap in the sentence.
            icon("gerund")
            assertEquals("en", highlighted())
            tapLetter("review-context", line.indexOf(" en ") + 1)
            lookupShows("while coming in")
            icon("gerund")
            assertEquals("en entrant", highlighted())
            assertEquals(place, sentence.fetchSemanticsNode().boundsInRoot)
            capture("grammar", "review-gerund.png")
            rule.onNodeWithContentDescription("gerund").performClick()
            shown("Gerund · while or by doing")
            for (label in listOf("Chat", "Close lookup")) rule.onNodeWithContentDescription(label).assertIsDisplayed()
            capture("grammar", "review-gerund-label.png")
            rule.onNodeWithContentDescription("Hear word").performClick()
            rule.runOnIdle { assertEquals("en entrant", spoken.last().first) }
            tapLetter("review-context", line.indexOf("manteau") + 2)
            lookupShows("coat")
            icon("masculine")
            assertEquals("manteau", highlighted())
            rule.onNodeWithContentDescription("gerund").assertDoesNotExist()
            tapLetter("review-context", line.indexOf("entrant") + 2)
            lookupShows("while coming in")
            assertEquals("en entrant", highlighted())
            tapLetter("review-context", line.indexOf("retire") + 2)
            lookupShows("take off")
            icon("present")
            rule.onNodeWithContentDescription("Close lookup").performClick()
            icon("gerund")
        } finally {
            engine.close()
        }
    }

    @Test fun aSentenceCardShowsTheFormInItsLineNotTheInfinitive() {
        val engine = Engine(dir.resolve("form").path)
        val dictionary = dir.resolve("form.tsv.gz")
        java.util.zip.GZIPOutputStream(dictionary.outputStream()).bufferedWriter().use {
            it.write("retirer\t[\"\",[[\"verb\",\"\",[\"to take off\"]]],[]]\n")
            it.write("retire\t[\"\",[],[[\"retirer\",\"inflection of retirer: first/third-person singular present indicative/subjunctive\"]]]\n")
        }
        engine.installDictionary("fr", dictionary.path)
        val term = ScreenWord("fr", "retirer", "retirer", "to take off", emptyList())
        val sense = HomeSense(0uL, "to take off", listOf(HomeExample(
            "Il retire son manteau en entrant.", "He takes off his coat as he comes in.", "retire", "to take off")))
        val tools = ReviewTools(dir, dir, "", senseEngine = { engine })
        val taps = ReviewTaps()
        try {
            val card = engine.wordCard("fr", "retirer", "")
            rule.setContent {
                Box(Modifier.fillMaxSize().background(Palette.bg).testTag("form").then(taps.watch)) {
                    ReviewWord(term, ReviewEntry(term.meaning, card), taps, {}, { error("Skipped") }, { error("Graded") },
                        { error("Changed status") }, { _, _ -> }, tools, sense = sense, promptPage = 0)
                }
            }
            rule.onNodeWithTag("word:fr:retirer").performClick()
            rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("present").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithContentDescription("singular").assertIsDisplayed()
            rule.onNodeWithContentDescription("infinitive").assertDoesNotExist()
            capture("form", "review-form.png")
        } finally {
            engine.close()
        }
    }

    @Test fun learnFromSentencePreservesTheReviewAndRefreshesTheLookup() {
        val engine = Engine(dir.resolve("learn").path)
        val dictionary = dir.resolve("words.tsv.gz")
        java.util.zip.GZIPOutputStream(dictionary.outputStream()).bufferedWriter().use {
            it.write("arrive\t[\"\",[],[[\"arriver\",\"third-person singular of arriver\"]]]\n")
            it.write("arriver\t[\"\",[[\"verb\",\"\",[\"to arrive\"]]],[]]\n")
            it.write("gare\t[\"\",[[\"noun\",\"f\",[\"station\"]]],[[\"garer\",\"first-person singular of garer\"]]]\n")
            it.write("garer\t[\"\",[[\"verb\",\"\",[\"to park\"]]],[]]\n")
            it.write("train\t[\"\",[[\"noun\",\"m\",[\"train\"]]],[]]\n")
        }
        engine.installDictionary("fr", dictionary.path)
        engine.setWordStatus("fr", "train", WordStatus.LEARNING)
        engine.setWordStatus("fr", "arriver", WordStatus.KNOWN)
        val shared = java.util.concurrent.ConcurrentHashMap(mapOf("train" to "learning", "arriver" to "known"))
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            check(url.endsWith("/review/selection"))
            val data = requireNotNull(body)
            val (head, gloss) = when (data.getString("term")) {
                "train" -> "train" to "train"
                "arrive" -> "arriver" to "arrives"
                "gare" -> "gare" to "station"
                else -> error("Unexpected word")
            }
            if (data.has("status")) shared[head] = data.getString("status")
            JSONObject().put("word", head).put("meaning", gloss).put("status", shared[head] ?: "new")
                .toString().toByteArray()
        }, senseEngine = { engine })
        val term = ScreenWord("fr", "train", "le train", "train", emptyList())
        val line = "Le train arrive à la gare."
        val example = HomeExample(line, "The train arrives at the station.", "train", "train")
        val sense = HomeSense(0uL, "train", listOf(example))
        val taps = ReviewTaps()
        val before = Today.reviewed.value
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("inline-review").then(taps.watch)) {
                ReviewWord(term, ReviewEntry("train"), taps, {}, { error("Skipped") }, { error("Graded") },
                    { error("Changed the review word") }, { _, _ -> }, tools, sense = sense, promptPage = 0)
            }
        }
        val prompt = rule.onNodeWithTag("word:fr:train")
        fun layout(tag: String): TextLayoutResult {
            val result = mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag(tag, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            return result.single()
        }
        fun spans() = layout("review-context").layoutInput.text.spanStyles
        val beforeReveal = spans()
        assertEquals(1, beforeReveal.size)
        prompt.performClick()
        rule.waitUntil(5_000) {
            val config = rule.onNodeWithTag("review-context", useUnmergedTree = true).fetchSemanticsNode().config
            config.contains(SemanticsActions.CustomActions) &&
                config[SemanticsActions.CustomActions].any { it.label == "Look up arrive, Known" }
        }
        assertEquals(beforeReveal, spans())
        fun sourceBounds() = rule.onNodeWithTag("review-context", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        fun letters() = layout("review-context").let { text -> line.indices.map { text.getBoundingBox(it) } }
        val source = sourceBounds()
        val glyphs = letters()
        fun lookup(text: String) = tapLetter("review-context", line.indexOf(text) + text.lastIndex)
        fun close() = rule.onNodeWithContentDescription("Close lookup").performClick()
        fun saved(label: String) {
            val match = hasContentDescription(label)
            rule.waitUntil(5_000) {
                rule.onAllNodes(match).fetchSemanticsNodes().any { it.config.contains(SemanticsProperties.Selected) && it.config[SemanticsProperties.Selected] }
            }
            rule.onNodeWithText(label, useUnmergedTree = true).assertDoesNotExist()
            val active = rule.onNode(match).assertIsSelected().assertIsNotEnabled()
            val check = rule.onNodeWithTag("status-check", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(active.fetchSemanticsNode().boundsInRoot.contains(check.center))
            assertEquals(source, sourceBounds())
            assertEquals(glyphs, letters())
            val button = active.captureToImage().asAndroidBitmap()
            val ink = if (label == "Learning") Color(0xFF98D99D) else Color(0xFFF59DAC)
            assertTrue((0 until button.height).any { y ->
                (0 until button.width).any { x -> button.getPixel(x, y) == ink.toArgb() }
            })
            assertEquals(Palette.bg.toArgb(), button.getPixel(button.width / 12, button.height / 2))
            assertEquals(1, spans().size)
        }
        lookup("train")
        saved("Learning")
        close()
        lookup("arrive")
        saved("Known")
        // Simulate an incoming update while this inflected form stays selected.
        shared["arriver"] = "new"
        WordSync.vocabularyChanged()
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTag("status-check", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        }
        rule.onNodeWithContentDescription("Known").assertIsNotSelected()
        rule.onNodeWithContentDescription("Learning").assertIsNotSelected()
        close()
        lookup("gare")
        lookupShows("station")
        rule.onNodeWithTag("status-check", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Known").assertIsNotSelected()
        rule.onNodeWithContentDescription("Learning").assertIsNotSelected()
        rule.onNodeWithTag("lookup-meaning", useUnmergedTree = true).assertTextEquals("station")
        val focus = spans().single { it.start == line.indexOf("gare") }
        assertEquals(Palette.accent, focus.item.color)
        assertEquals(focus.item.color, layout("lookup-meaning").layoutInput.style.color)
        rule.onNodeWithText("to park", substring = true).assertDoesNotExist()
        rule.onNodeWithTag("review-good").assertDoesNotExist()
        rule.onNodeWithText("noun", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Wiktionary", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Chat").assertDoesNotExist()
        rule.onNodeWithContentDescription("Chat").assertIsDisplayed()
        assertEquals(WordStatus.NEW, engine.wordStatus("fr", "gare"))
        capture("sentence-word", "review-add-learning.png")
        rule.onNodeWithContentDescription("Learning").performClick()
        saved("Learning")
        capture("sentence-word", "review-in-learning.png")
        close()
        prompt.assertIsDisplayed()
        shown(example.translation)
        lookup("gare")
        saved("Learning")
        rule.onNodeWithText("Add to Learning").assertDoesNotExist()
        close()
        assertEquals("learning", shared["gare"])
        assertEquals(WordStatus.NEW, engine.wordStatus("fr", "garer"))
        lookup("arrive")
        rule.onNodeWithContentDescription("Known").performClick()
        saved("Known")
        assertEquals("known", shared["arriver"])
        capture("sentence-word", "review-known.png")
        capture("inline-review", "review-inline-known.png")
        close()
        lookup("arrive")
        saved("Known")
        rule.onNodeWithContentDescription("Learning").performClick()
        saved("Learning")
        close()
        assertEquals("learning", shared["arriver"])
        lookup("gare")
        rule.onNodeWithContentDescription("Known").performClick()
        saved("Known")
        close()
        assertEquals("known", shared["gare"])
        // No local write through the dictionary. Sync is the only path back into the engine.
        assertEquals(listOf("train"), engine.learningWords().map { it.word })
        assertEquals(WordStatus.NEW, engine.wordStatus("fr", "gare"))
        assertEquals(WordStatus.NEW, engine.wordStatus("fr", "garer"))
        assertEquals(WordStatus.LEARNING, engine.wordStatus("fr", "train"))
        assertEquals(before, Today.reviewed.value)
        assertTrue(engine.reviewDue("fr", "train"))
        prompt.assertIsDisplayed()
        engine.close()
    }

    @Test fun temporarySaveFailureKeepsTheChoiceOnTheSameWord() {
        val engine = Engine(dir.resolve("pending").path)
        val line = "La lune se lève."
        val sense = HomeSense(0uL, "moon", listOf(HomeExample(line, "The moon rises.", "lune", "moon")))
        val saves = AtomicInteger()
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { _, body ->
            if (requireNotNull(body).has("status")) {
                saves.incrementAndGet()
                throw ReviewHttpError(503)
            }
            """{"word":"se lever","meaning":"rise","status":"new"}""".toByteArray()
        }, senseEngine = { engine })
        val taps = ReviewTaps()
        try {
            rule.setContent {
                Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                    ReviewWord(w, ReviewEntry(w.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                        { error("Changed review") }, { _, _ -> }, tools, sense = sense, promptPage = 0)
                }
            }
            rule.onNodeWithTag("word:fr:lune").performClick()
            tapLetter("review-context", line.indexOf("lève"))
            lookupShows("rise")
            rule.onNodeWithContentDescription("Known").performClick()
            rule.waitUntil(5_000) { saves.get() == 1 }
            rule.onNodeWithContentDescription("Known").assertIsSelected()
            rule.onNodeWithContentDescription("Close lookup").performClick()
            tapLetter("review-context", line.indexOf("lève"))
            lookupShows("rise")
            rule.onNodeWithContentDescription("Known").assertIsSelected()
            rule.onNodeWithContentDescription("Learning").performClick()
            rule.waitUntil(5_000) { saves.get() == 2 }
            rule.onNodeWithContentDescription("Learning").assertIsSelected()
            val edit = tools.edits.list().single()
            assertEquals(WordStatus.LEARNING, edit.target)
            assertEquals("se lever", edit.shown?.word)
            assertEquals("rise", edit.shown?.meaning)
            assertEquals(line.indexOf("lève"), edit.tap.start)
        } finally { engine.close() }
    }

    @Test fun identicalSpellingsUseSeparateReadingsAndOnlyWordsCanChangeTheirStatus() {
        val engine = Engine(dir.resolve("two-senses").path)
        val line = "Je me sens perdu sans le sens du mot."
        val first = line.indexOf("sens")
        val last = line.lastIndexOf("sens")
        val term = ScreenWord("fr", "perdu", "perdu", "lost", emptyList())
        val sense = HomeSense(0uL, "lost", listOf(HomeExample(line, "I feel lost without the meaning of the word.", "perdu", "lost")))
        val saves = AtomicInteger()
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            check(url.endsWith("/review/selection"))
            val data = requireNotNull(body)
            check(data.getString("term") == "sens" && data.getString("sentence") == line)
            when (data.getInt("start")) {
                last -> """{"word":"sens","meaning":"meaning","status":"known"}"""
                first -> {
                    if (data.has("status")) {
                        check(data.getString("expectedWord") == "se sentir" && data.getString("expectedMeaning") == "feel")
                        if (data.getString("status") == "known") throw ReviewHttpError(403)
                        saves.incrementAndGet()
                    }
                    val status = if (saves.get() == 0) "new" else "learning"
                    """{"word":"se sentir","meaning":"feel","status":"$status"}"""
                }
                else -> error("Wrong occurrence")
            }.toByteArray()
        }, senseEngine = { engine })
        val taps = ReviewTaps()
        try {
            rule.setContent {
                Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                    ReviewWord(term, ReviewEntry(term.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                        { error("Changed the review word") }, { _, _ -> }, tools, sense = sense, promptPage = 0)
                }
            }
            rule.onNodeWithTag("word:fr:perdu").performClick()
            tapLetter("review-context", last)
            lookupShows("meaning")
            rule.onNodeWithContentDescription("Known").assertIsSelected()
            tapLetter("review-context", first)
            lookupShows("feel")
            val known = rule.onNodeWithContentDescription("Known")
            val learning = rule.onNodeWithContentDescription("Learning")
            known.assertIsNotSelected().performClick()
            shown("Couldn’t save this word.")
            known.assertIsNotSelected()
            learning.assertIsNotSelected().performClick()
            rule.waitUntil(5_000) { rule.onAllNodesWithText("Couldn’t save this word.").fetchSemanticsNodes().isEmpty() &&
                rule.onAllNodesWithTag("status-check", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            learning.assertIsSelected()
            tapLetter("review-context", last)
            lookupShows("meaning")
            known.assertIsSelected()
            tapLetter("review-context", first)
            lookupShows("feel")
            learning.assertIsSelected()
            assertEquals(1, saves.get())
            assertTrue(engine.learningWords().isEmpty())
        } finally {
            engine.close()
        }
    }

    @Test fun tapLooksUpAnExampleWordAndHoldingSelectsWithoutSpeakingOrDismissing() {
        val graded = homeWithExample()
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("the moon")
        val sentence = rule.onNodeWithTag("example-sentence").assertIsDisplayed()
        tapLetter("example-sentence", 5)
        lookupShows("the moon")
        sentence.assertIsDisplayed()
        rule.onNodeWithContentDescription("Close lookup").performClick()
        rule.onNodeWithContentDescription("Hear sentence").performClick()
        rule.runOnIdle { assertEquals(listOf("lune" to "fr", "La lune brille." to "fr"), spoken) }
        // Replay after the double-tap window, then start a separate selection.
        rule.onNodeWithContentDescription("Hear sentence").performClick()
        val expected = listOf("lune" to "fr", "La lune brille." to "fr", "La lune brille." to "fr")
        rule.runOnIdle { assertEquals(expected, spoken) }
        sentence.performTouchInput { advanceEventTime(600L); longClick() }
        rule.waitForIdle()
        val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        App.instance.filesDir.resolve("review-selection.png").outputStream().use {
            assertTrue(shot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        rule.waitUntil(3_000) { rule.onAllNodes(isPopup()).fetchSemanticsNodes().size >= 2 }
        sentence.assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(expected, spoken)
            assertFalse(graded.value)
        }
    }

    @Test fun pictureChatKeepsItsContextOnRetryAndFollowUpAndReturnsWithoutGrading() {
        val graded = homeWithExample()
        val input = rule.onNodeWithTag("llm-ask")
        input.performTextReplacement("Unrelated draft")
        val homeChat = Ask.chat
        val homeSize = rule.onNodeWithTag("home").fetchSemanticsNode().size
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("the moon")
        action("Chat")
        val chatSize = rule.onNodeWithTag("word-chat").fetchSemanticsNode().size
        assertTrue(chatSize.width >= homeSize.width && chatSize.height >= homeSize.height)
        input.assertIsDisplayed()
        rule.onNodeWithText("Reset").assertDoesNotExist()
        rule.onNodeWithText("Want to go through", substring = true).assertDoesNotExist()
        capture("word-chat", "review-chat-empty.png")
        rule.runOnIdle { assertFalse(llm.bound) }
        rule.onNodeWithText("Is this example sentence correct?").assertIsDisplayed()
        rule.onNodeWithText("Is this translation right?").performClick()
        shown("Offline")
        rule.onNodeWithText("Retry").performClick()
        shown("Yes, la lune means the moon.")
        input.performTextReplacement("Why la?")
        input.performImeAction()
        shown("Lune is feminine.")
        capture("word-chat", "review-chat-reply.png")
        rule.runOnIdle {
            assertEquals(3, llm.requests.size)
            assertEquals(1, llm.chats.size)
            assertFalse(homeChat in llm.chats)
            assertEquals(llm.requests[0].toString(), llm.requests[1].toString())
            val thread = llm.requests.last()
            assertEquals(3, thread.length())
            val question = thread.getJSONObject(0).getString("content")
            for (part in listOf("la lune", "the moon", "La lune brille.", "The moon shines.", "Is this translation right?")) {
                assertTrue(question.contains(part))
            }
            assertEquals("Why la?", thread.getJSONObject(2).getString("content"))
        }
        input.performTextReplacement("Discard on reset")
        rule.onNodeWithContentDescription("Reset chat").performClick()
        rule.onNodeWithText("Lune is feminine.").assertDoesNotExist()
        assertEquals("", input.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        rule.runOnIdle { assertFalse(llm.bound) }
        rule.onNodeWithText("Help me remember it.").performScrollTo().performClick()
        shown("Lune is feminine.")
        rule.runOnIdle {
            assertEquals(2, llm.chats.size)
            assertEquals(1, llm.requests.last().length())
            assertTrue(llm.requests.last().getJSONObject(0).getString("content").contains("La lune brille."))
        }
        rule.onNodeWithContentDescription("Back to word").performClick()
        rule.onNodeWithContentDescription("Word picture").assertIsDisplayed()
        rule.runOnIdle { assertFalse(llm.bound) }
        rule.onNodeWithTag("home").performTouchInput { click(Offset(4f, 4f)) }
        input.assertTextEquals("Unrelated draft")
        assertEquals(homeChat, Ask.chat)
        assertFalse(graded.value)
    }

    @Test fun missingLlmLeavesTheQuestionEditable() {
        homeWithExample()
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("the moon")
        rule.runOnIdle { llm.available = false }
        action("Chat")
        val input = rule.onNodeWithTag("llm-ask")
        input.performTextReplacement("Why la?")
        rule.onNodeWithContentDescription("Send question").performClick()
        rule.onNodeWithText("Can’t reach LLM", substring = true).assertIsDisplayed()
        input.assertTextEquals("Why la?")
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
        showHomeCard()
        reveal()
        rule.onNodeWithTag("review-good").performClick()
        ask.assertIsDisplayed().assertTextEquals("A draft")
        assertTrue(graded.value)
    }

    @Test fun offlineEditingNeedsNoWordsServer() {
        show(server = "")
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        rule.onNodeWithText("Edit translation").performClick()
        rule.onNodeWithTag("translation-field").performTextReplacement("moonlight")
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(8_000) { rule.onAllNodesWithText("Save").fetchSemanticsNodes().isEmpty() }
        shown("moonlight")
        assertEquals(0, posts.get())
    }

    @Test fun editTranslationRequestsCardsOnceAndLateResultsNeverTakeOverTyping() {
        val wait = CountDownLatch(1)
        val attempts = AtomicInteger()
        val tools = ReviewTools(dir, dir, "", ai = {
            attempts.incrementAndGet()
            wait.await(8, TimeUnit.SECONDS)
            moonProposal
        })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                ReviewWord(w, ReviewEntry(w.meaning), taps, {}, {}, { error("Graded") }, {}, { _, _ -> },
                    tools, onCardsSaved = { error("Saved without confirmation") })
            }
        }
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("moon")
        action("Edit translation")
        val field = rule.onNodeWithTag("translation-field")
        try {
            shown("Suggesting cards…")
            field.performTextReplacement("my wording")
        } finally { wait.countDown() }
        shown("Suggested")
        field.assertTextEquals("Translation", "my wording")
        rule.onNodeWithText("Suggested").performClick()
        shown("La lune se lève.")
        rule.onNodeWithText("Current").performClick()
        field.assertTextEquals("Translation", "my wording")
        rule.onNodeWithText("Save").performClick()
        rule.waitUntil(5_000) { tools.correction(w) == "my wording" }
        assertEquals(1, attempts.get())
    }

    @Test fun failedCardSuggestionNeedsExplicitRetryAndKeepsTheOriginal() {
        val attempts = AtomicInteger()
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, _ ->
            if (url.endsWith("/stuck?target=en")) return@ReviewTools """{"words":[]}""".toByteArray()
            attempts.incrementAndGet()
            throw java.io.IOException("Offline")
        }, ai = { null })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                ReviewWord(w, ReviewEntry(w.meaning), taps, {}, {}, { error("Graded") }, {}, { _, _ -> },
                    tools, onCardsSaved = { error("Saved without confirmation") })
            }
        }
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("moon")
        action("Edit translation")
        shown("Retry")
        assertEquals(1, attempts.get())
        rule.onNodeWithText("Retry").performClick()
        rule.waitUntil(5_000) { attempts.get() == 2 }
        shown("Retry")
        rule.onNodeWithTag("translation-field").assertTextEquals("Translation", "moon")
        rule.onNodeWithContentDescription("Cancel").performClick()
        shown("moon")
        assertEquals(2, attempts.get())
    }

    @Test fun manualExamplesCanBeComparedOfflineBeforeSaving() {
        val engine = Engine(dir.resolve("manual").path)
        val tools = ReviewTools(dir, dir, "", fetch = { _, _ -> error("Offline") }, ai = { null }, senseEngine = { engine })
        val result = mutableStateOf<List<HomeSense>?>(null)
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).then(taps.watch)) {
                ReviewWord(w, ReviewEntry(w.meaning), taps, {}, {}, { error("Graded") }, {}, { _, _ -> },
                    tools, onCardsSaved = { result.value = it })
            }
        }
        rule.onNodeWithTag("word:fr:lune").performClick()
        shown("moon")
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Suggest cards").assertDoesNotExist()
        rule.onNodeWithText("Edit translation").performClick()
        val field = rule.onNodeWithTag("translation-field")
        field.performTextReplacement("the moon")
        rule.onNodeWithText("Add examples").performClick()
        shown("the moon")
        rule.onNodeWithContentDescription("Cancel edits").performClick()
        field.assertTextEquals("Translation", "the moon")
        assertNull(tools.correction(w))
        rule.onNodeWithText("Add examples").performClick()
        shown("the moon")
        rule.onNodeWithText("Preview").performClick()
        shown("Add a sentence for example 1 on card 1.")
        rule.onNodeWithTag("sense-0-line-0").performTextReplacement("La lune se lève.")
        rule.onNodeWithText("+ Add example").performScrollTo().performClick()
        rule.onNodeWithTag("sense-0-line-1").performScrollTo().performTextReplacement("On voit la lune.")
        rule.onNodeWithText("Preview").performClick()
        shown("La lune se lève.")
        shown("On voit la lune.")
        assertTrue(engine.homeSenses(w.lang, w.word).isEmpty())
        rule.onNodeWithText("Save card").performClick()
        rule.waitUntil(5_000) { result.value != null }
        assertEquals("the moon", result.value!!.single().meaning)
        assertEquals(2, result.value!!.single().examples.size)
        engine.close()
    }

    @Test fun contextualReviewRevealsOnlyTheAnswerForThisExample() {
        val word = ScreenWord("fr", "remettre", "remettre", "to submit, to hand in", emptyList())
        val line = "Il faut remettre ce dossier demain."
        val example = HomeExample(line, "We have to hand in this file tomorrow.", "remettre", "to hand in")
        val rows = listOf(
            HomeSense(0uL, word.meaning, listOf(example)),
            HomeSense(7uL, "to postpone", listOf(
                HomeExample("On peut remettre la réunion.", "We can postpone the meeting.", "remettre", "to postpone")
            )),
        )
        val card = uk.ccez.keys.core.homeCardWithSenses(word, 0uL, rows)
        val taps = ReviewTaps()
        val tools = ReviewTools(dir, dir, "")
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("single-answer").then(taps.watch)) {
                ReviewWord(word, ReviewEntry(word.meaning), taps, {}, { error("Skipped") }, { error("Graded") }, {},
                    { text, lang -> spoken.add(text to lang) }, tools, sense = card.sense,
                    promptPage = card.promptPage?.toInt())
            }
        }
        val prompt = rule.onNodeWithTag("review-context", useUnmergedTree = true)
        val before = prompt.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("review-meaning").assertDoesNotExist()
        rule.onNodeWithTag("word:fr:remettre").performClick()
        rule.onNodeWithTag("review-meaning").assertTextEquals("to hand in")
        assertEquals(before, prompt.fetchSemanticsNode().boundsInRoot)
        capture("single-answer", "review-single-answer.png")
    }

    @Test fun glossTracksTheInflectedWordAndTranslationStaysAboveGrades() {
        val word = ScreenWord("fr", "prêter", "prêter", "to lend", emptyList())
        val line = "Je te prête mon vélo."
        val translation = "I'll lend you my bike."
        val example = HomeExample(line, translation, "prête", word.meaning)
        val sense = HomeSense(0uL, word.meaning, listOf(example))
        val engine = Engine(dir.resolve("manual").path)
        val dictionary = dir.resolve("fr.tsv.gz")
        java.util.zip.GZIPOutputStream(dictionary.outputStream()).bufferedWriter().use {
            it.write("te\t[\"\", [[\"pronoun\",\"\",[\"you\"]]], []]\n")
            it.write("vélo\t[\"\", [[\"noun\",\"\",[\"bicycle\"]]], []]\n")
        }
        engine.installDictionary("fr", dictionary.path)
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            check(url.endsWith("/review/selection"))
            val token = requireNotNull(body).getString("term")
            val meaning = mapOf("Je" to "I", "te" to "you", "prête" to "lend", "mon" to "my", "vélo" to "bicycle")
            JSONObject().put("word", token).put("meaning", meaning.getValue(token)).put("status", "new")
                .toString().toByteArray()
        }, senseEngine = { engine })
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("alignment").then(taps.watch)) {
                val base = LocalContext.current
                llm = remember(base) { TestLlm(base) }
                CompositionLocalProvider(LocalContext provides llm) {
                    ReviewWord(word, ReviewEntry(word.meaning), taps, {}, { error("Skipped") }, { error("Graded") }, {},
                        { text, lang -> spoken.add(text to lang) }, tools, sense = sense, promptPage = 0)
                }
            }
        }
        val wordNode = rule.onNodeWithTag("word:fr:prêter")
        val source = rule.onNodeWithTag("review-context", useUnmergedTree = true)
        val grades = rule.onNodeWithTag("review-good")
        fun anchors() = listOf(source, grades).map { it.fetchSemanticsNode().boundsInRoot }
        val closed = source.fetchSemanticsNode().boundsInRoot
        grades.assertDoesNotExist()
        rule.onNodeWithText(translation, useUnmergedTree = true).assertDoesNotExist()
        wordNode.performClick()
        shown(translation)
        val before = anchors()
        assertEquals(closed, before[0])
        val layouts = mutableListOf<TextLayoutResult>()
        source.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val i = line.indexOf(example.form)
        val x = before[0].left + (layout.getBoundingBox(i).left + layout.getBoundingBox(i + example.form.lastIndex).right) / 2
        val gloss = rule.onNodeWithTag("review-meaning").fetchSemanticsNode().boundsInRoot
        val english = rule.onNodeWithTag("example-translation").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(x - before[0].center.x) > 5f)
        assertEquals(x, gloss.center.x, 2f)
        assertTrue(gloss.bottom <= before[0].top && before[0].bottom <= english.top && english.bottom < before[1].top)
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        capture("alignment", "review-aligned.png")
        for (token in listOf("Je", "prête", "mon", "vélo", "te")) {
            tapLetter("review-context", line.indexOf(token) + token.lastIndex)
            val selected = mutableListOf<TextLayoutResult>()
            source.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(selected) }
            val span = selected.single().layoutInput.text.spanStyles.single()
            assertEquals(token, line.substring(span.start, span.end))
            if (token == "vélo") lookupShows("bicycle")
            if (token == "te") break
            rule.onNodeWithContentDescription("Close lookup").performClick()
        }
        lookupShows("you")
        rule.onNodeWithTag("lookup-meaning", useUnmergedTree = true).assertTextEquals("you")
        capture("alignment", "review-lookup.png")
        rule.onNodeWithContentDescription("Hear word").performClick()
        assertEquals(listOf(line to "fr", "te" to "fr"), spoken)
        rule.onNodeWithContentDescription("Chat").performClick()
        assertTrue(llm.requests.isEmpty())
        rule.onNodeWithText("Walk me through the sentence.").assertIsDisplayed()
        rule.onNodeWithText("Is this example sentence correct?").performClick()
        shown("Offline")
        val question = llm.requests.single().getJSONObject(0).getString("content")
        assertTrue(question.contains("French flashcard · te") && question.contains(line) && question.contains(translation))
        assertTrue(question.contains("Is this example sentence correct?"))
        assertFalse(question.contains("to lend"))
        rule.onNodeWithContentDescription("Back to word").performClick()
        assertEquals(before, anchors())
        tapTranslation()
        examplesHidden()
        assertEquals(before, anchors())
        tapTranslation()
        rule.onNodeWithContentDescription("More options").performClick()
        shown("Edit card")
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        engine.close()
    }

    @Test fun swipeExamplesTogetherWithoutGradingSkippingOrBuyingMorePictures() {
        val term = ScreenWord("fr", "entraver", "entraver", "to hinder", emptyList())
        val engine = Engine(dir.resolve("local").path)
        val first = "Un arbre tombé entrave la circulation."
        val second = "La pluie entrave les recherches."
        val suggestions = """[{"synonyms":["to obstruct","to hinder"],"examples":[
            {"line":"$first","translation":"A fallen tree is obstructing traffic.","form":"entrave","focus":"to obstruct"},
            {"line":"$second","translation":"Rain is hindering the search.","form":"entrave","focus":"to hinder"}]}]"""
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, body ->
            when {
                url.endsWith("/stuck?target=en") -> """{"words":[]}""".toByteArray()
                url.endsWith("/review/suggest") -> {
                    assertEquals("entraver", checkNotNull(body).getString("word"))
                    suggestions.toByteArray()
                }
                url.endsWith("/stuck/example") -> {
                    posts.incrementAndGet()
                    val data = checkNotNull(body)
                    assertEquals(first, data.getString("line"))
                    assertEquals("to obstruct", data.getString("meaning"))
                    assertTrue(data.getBoolean("automatic"))
                    """{"id":11}""".toByteArray()
                }
                url.endsWith("/stuck/example/11") -> { downloads.incrementAndGet(); picture() }
                url.endsWith("/stuck/example/12") -> { downloads.incrementAndGet(); picture(0xff16574c.toInt()) }
                else -> error("Unexpected request")
            }
        }, senseEngine = { engine })
        val current = mutableStateOf<HomeSense?>(null)
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("group-home").then(taps.watch)) {
                androidx.compose.runtime.key(current.value) {
                    ReviewWord(term, ReviewEntry(term.meaning), taps, {}, { error("Skipped") }, { error("Graded") },
                        {}, { text, lang -> spoken.add(text to lang) }, tools, sense = current.value,
                        onCardsSaved = {
                            val row = it.single()
                            current.value = row.copy(suggestPicture = true,
                                examples = listOf(row.examples.first(), row.examples.last().copy(art = 12uL)))
                        })
                }
            }
        }
        fun highlight(expected: String) {
            val text = rule.onNodeWithTag("review-meaning", useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.Text].single()
            assertEquals(expected, text.text)
            val span = text.spanStyles.single()
            assertEquals(expected, text.text.substring(span.start, span.end))
        }
        fun sky(): Int {
            val image = rule.onNodeWithTag("example-picture").captureToImage().asAndroidBitmap()
            return image.getPixel(image.width / 3, image.height / 3)
        }
        val word = rule.onNodeWithTag("word:fr:entraver")
        word.performClick()
        shown(term.meaning)
        action("Edit translation")
        shown("These fit on one card")
        shown(first)
        shown(second)
        shown("A fallen tree is obstructing traffic.")
        shown("Rain is hindering the search.")
        rule.onNodeWithTag("sense-0-Meaning").assertDoesNotExist()
        rule.onNodeWithText("Add card").assertDoesNotExist()
        capture("sense-editor", "review-group-preview.png")
        rule.onNodeWithText("Edit").performClick()
        rule.onNodeWithTag("sense-0-line-1").performScrollTo().performTextReplacement("Un autre exemple.")
        rule.onNodeWithContentDescription("Cancel edits").performClick()
        shown(second)
        shown("These fit on one card")
        assertTrue(engine.homeSenses("fr", term.word).isEmpty())
        rule.onNodeWithText("Save card").performClick()
        rule.waitUntil(8_000) { current.value != null }
        examplesHidden()
        assertEquals(0uL, engine.homeSenses("fr", term.word).single().id)
        assertEquals(0, posts.get())
        word.performClick()
        shown("to obstruct")
        shown(first)
        tapTranslation()
        examplesHidden()
        rule.onNodeWithContentDescription("More options").performClick()
        shown("Edit card")
        rule.onNodeWithText("Make 2 pictures").assertDoesNotExist()
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        captureMenu("review-single-card.png")
        rule.onNodeWithText("Edit card").performClick()
        shown("Save card")
        rule.onNodeWithText("View all 1 meanings").assertDoesNotExist()
        rule.onNodeWithTag("sense-0-Meaning").assertIsDisplayed()
        shown(first)
        shown(second)
        rule.onNodeWithContentDescription("Cancel").performClick()
        tapTranslation()
        shown(first)
        shown("A fallen tree is obstructing traffic.")
        highlight("to obstruct")
        rule.waitUntil(8_000) { downloads.get() == 2 && taps.pictureVisible }
        rule.waitForIdle()
        assertEquals(1, posts.get())
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        fun arrowBounds() = listOf("example-previous", "example-next").map {
            rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        val arrows = arrowBounds()
        capture("group-home", "review-group-first.png")
        val blue = sky()
        rule.onNodeWithTag("example-pages").performTouchInput { swipeLeft() }
        shown("Rain is hindering the search.")
        highlight("to hinder")
        rule.onNodeWithTag("example-count").assertTextEquals("2 / 2")
        assertEquals(arrows, arrowBounds())
        rule.onNodeWithTag("example-next").performTouchInput { click() }
        rule.onNodeWithContentDescription("Hear sentence").performClick()
        rule.runOnIdle { assertEquals(second to "fr", spoken.last()) }
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        assertEquals(1, posts.get())
        assertEquals(2, downloads.get())
        assertNotEquals(blue, sky())
        capture("group-home", "review-group-second.png")
        rule.onNodeWithTag("example-picture").performTouchInput { swipeRight() }
        shown("A fallen tree is obstructing traffic.")
        highlight("to obstruct")
        assertEquals(blue, sky())
        val picture = rule.onNodeWithTag("example-picture")
        val beforeHide = picture.fetchSemanticsNode().boundsInRoot
        tapTranslation()
        examplesHidden()
        assertEquals(beforeHide, picture.fetchSemanticsNode().boundsInRoot)
        rule.onNodeWithTag("example-picture").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        highlight("to hinder")
        examplesHidden()
        assertNotEquals(blue, sky())
        tapTranslation()
        shown(second)
        rule.onNodeWithTag("example-count").assertTextEquals("2 / 2")
        assertEquals(1, posts.get())
        assertEquals(2, downloads.get())
        engine.close()
    }

    @Test fun splitPreviewIsEditableAndEverySenseHasItsOwnSentenceAndAnswer() {
        val term = ScreenWord("de", "beschließen", "beschließen", "to decide, to resolve; to end", emptyList())
        val engine = Engine(dir.resolve("local").path)
        val suggestions = """[{"synonyms":["to decide"],"examples":[{"line":"Wir beschließen zu gehen.",
            "translation":"We decide to go.","form":"beschließen","focus":"to decide","cue":"zu gehen"}]},
            {"synonyms":["to end"],"examples":[{"line":"Wir beschließen den Abend mit Musik.",
            "translation":"We end the evening with music.","form":"beschließen","focus":"to end","cue":"den Abend mit Musik"}]}]"""
        val tools = ReviewTools(dir, dir, "https://words.invalid", fetch = { url, _ ->
            if (url.endsWith("/stuck?target=en")) return@ReviewTools """{"words":[]}""".toByteArray()
            val proposal = if (posts.incrementAndGet() == 1) suggestions else
                """[{"synonyms":["to end"],"examples":[{"line":"Sie beschließen das Fest.",
                    "translation":"They end the party.","form":"beschließen","focus":"to end","cue":"das Fest"}]}]"""
            val message = JSONObject().put("content", proposal)
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message))).toString().toByteArray()
        }, senseEngine = { engine })
        val current = mutableStateOf<HomeSense?>(null)
        val taps = ReviewTaps()
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Palette.bg).testTag("split-home").then(taps.watch)) {
                androidx.compose.runtime.key(current.value) {
                    ReviewWord(term, ReviewEntry(term.meaning), taps, {}, {}, { error("Graded") }, {}, { _, _ -> },
                        tools, sense = current.value, promptPage = current.value?.let { 0 }, onCardsSaved = { saved ->
                            current.value = saved.firstOrNull { it.id == current.value?.id } ?: saved.firstOrNull()
                        })
                }
            }
        }
        val word = rule.onNodeWithTag("word:de:beschließen")
        word.performClick()
        shown(term.meaning)
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("Cards & examples").assertDoesNotExist()
        rule.onNodeWithText("Suggest cards").assertDoesNotExist()
        rule.onNodeWithText("Edit translation").assertIsDisplayed()
        assertEquals(0, posts.get())
        rule.onNodeWithText("Make a picture").assertDoesNotExist()
        captureMenu("review-suggest.png")
        rule.onNodeWithText("Edit translation").performClick()
        shown("Split into 2 cards")
        assertEquals(1, posts.get())
        shown("Wir beschließen zu gehen.")
        assertTrue(engine.homeSenses("de", term.word).isEmpty())
        shown("Wir beschließen den Abend mit Musik.")
        capture("sense-editor", "review-split.png")
        rule.onNodeWithText("Wir beschließen zu gehen.").performClick()
        val first = rule.onNodeWithTag("sense-0-Meaning")
        first.assertTextEquals("Meaning", "to decide")
        capture("sense-editor", "review-edit-set.png")
        first.performTextReplacement("to decide, to resolve")
        rule.onNodeWithText("Preview").performClick()
        shown("to decide, to resolve")
        rule.onNodeWithText("Save cards").performClick()
        rule.waitUntil(5_000) { current.value != null }
        val rows = engine.homeSenses("de", term.word)
        assertEquals(2, rows.size)
        assertNotEquals(rows[0].id, rows[1].id)
        examplesHidden()
        rule.onNodeWithText("to decide, to resolve", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("We decide to go.", useUnmergedTree = true).assertDoesNotExist()
        word.performClick()
        shown("to decide")
        shown("We decide to go.")
        rule.runOnIdle { current.value = rows[1] }
        examplesHidden()
        word.performClick()
        shown("to end")
        shown("We end the evening with music.")
        capture("split-home", "review-sense.png")
        action("Edit card")
        first.assertTextEquals("Meaning", "to end")
        rule.onNodeWithTag("sense-1-Meaning").assertDoesNotExist()
        rule.onNodeWithText("Wir beschließen zu gehen.").assertDoesNotExist()
        rule.onNodeWithText("Restore original card").assertDoesNotExist()
        rule.onNodeWithText("Save cards").assertDoesNotExist()
        capture("sense-editor", "review-single-edit.png")
        first.performTextReplacement("to conclude")
        rule.onNodeWithText("View all 2 meanings").performClick()
        shown("Wir beschließen zu gehen.")
        shown("to conclude")
        capture("sense-editor", "review-all-meanings.png")
        rule.onNodeWithContentDescription("Back to this card").performClick()
        first.assertTextEquals("Meaning", "to conclude")
        assertEquals(rows, engine.homeSenses("de", term.word))
        rule.onNodeWithText("Save card").performClick()
        rule.waitUntil(5_000) { current.value?.meaning == "to conclude" }
        val updated = engine.homeSenses("de", term.word)
        assertEquals(rows.first(), updated.first())
        assertEquals(rows.last().id, updated.last().id)
        assertEquals(2, updated.size)
        word.performClick()
        shown("to conclude")
        action("Edit card")
        rule.onNodeWithText("View all 2 meanings").performClick()
        rule.onNode(hasText("Wir beschließen den Abend mit Musik.") and
            hasAnyAncestor(hasTestTag("sense-editor"))).assertIsDisplayed()
        rule.onNodeWithText("Suggesting cards…").assertDoesNotExist()
        rule.onNodeWithText("Current").assertDoesNotExist()
        assertEquals(1, posts.get())
        assertEquals(updated, engine.homeSenses("de", term.word))
        rule.onNodeWithText("Edit").performClick()
        rule.onNodeWithText("Restore original card").performScrollTo().performClick()
        rule.onNodeWithText("Restore").performClick()
        rule.waitUntil(5_000) { current.value == null }
        assertTrue(engine.homeSenses("de", term.word).isEmpty())
        word.performClick()
        shown(term.meaning)
        engine.close()
    }

    @After fun clean() { dir.deleteRecursively() }
}
