package uk.ccez.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.HomeSense

/** Home, drawer, search and settings, through the real screens. */
@RunWith(AndroidJUnit4::class)
class LauncherUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    companion object {
        // Hold the home role so the first-run dialog stays out of the way.
        @JvmStatic @org.junit.BeforeClass fun deviceReady() {
            val ui = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
            ui.executeShellCommand("cmd role add-role-holder android.app.role.HOME uk.ccez.launcher").close()
            // Plain names and clock while screens are under test.
            App.instance.settings.set("words.app_name_langs", "false")
            App.instance.settings.set("words.clock_lang", "false")
        }
    }

    @Test fun askUsesAllSpaceBesideSketchpad() {
        val settings = App.instance.settings
        val draw = settings.bool("home.draw")
        fun micRight() = rule.onNodeWithContentDescription("Dictate and send a question")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot.right
        try {
            settings.set("home.draw", "true")
            val pencil = rule.onNodeWithTag("sketchpad").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val field = rule.onNodeWithTag("llm-ask").assertIsDisplayed()
            val width = field.fetchSemanticsNode().boundsInRoot.width
            val gap = with(rule.density) { 8.dp.toPx() }
            assertEquals(gap, pencil.left - micRight(), 1f)
            settings.set("home.draw", "false")
            rule.onNodeWithTag("sketchpad").assertDoesNotExist()
            assertEquals(pencil.right, micRight(), 1f)
            assertEquals(width + pencil.width + gap, field.fetchSemanticsNode().boundsInRoot.width, 1f)
        } finally {
            settings.set("home.draw", draw.toString())
        }
    }

    @Test fun homeShowsClockAndPins() {
        rule.onNodeWithTag("home").assertIsDisplayed()
        rule.onNodeWithTag("clock").assertIsDisplayed()
        rule.waitForIdle()
    }

    private fun withSearchExtras(test: () -> Unit) {
        val settings = App.instance.settings
        val before = settings.bool("search.apps_only")
        try {
            settings.set("search.apps_only", "false")
            test()
        } finally {
            settings.set("search.apps_only", before.toString())
        }
    }

    @Test fun searchDefaultsToAppsOnlyWithoutContactsPermission() {
        val ctx = rule.activity
        val permissions = ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        org.junit.Assert.assertFalse(android.Manifest.permission.READ_CONTACTS in permissions.requestedPermissions.orEmpty())
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.onNodeWithText("Search apps").assertIsDisplayed()
        val field = rule.onNodeWithTag("search")
        field.performTextInput("settings")
        rule.onNodeWithTag("result-app").assertIsDisplayed().assertTextContains("Settings")
        rule.onNodeWithTag("result-settings").assertDoesNotExist()
        field.performTextClearance()
        field.performTextInput("2+3*4")
        rule.onNodeWithTag("result-calc").assertDoesNotExist()
        field.performTextClearance()
        field.performTextInput("5 km to mi")
        rule.onNodeWithTag("result-unit").assertDoesNotExist()
    }

    @Test fun swipeUpOpensDrawerSearchAnswersSums() = withSearchExtras {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.onNodeWithTag("drawer").assertIsDisplayed()
        rule.onNodeWithTag("search").assertIsDisplayed()
        rule.onNodeWithTag("search").performTextInput("2+3*4")
        rule.onNodeWithTag("result-calc").assertIsDisplayed()
        rule.onNodeWithText("14").assertIsDisplayed()
        rule.onNodeWithTag("search").performTextClearance()
        rule.onNodeWithTag("search").performTextInput("5 km to mi")
        rule.onNodeWithTag("result-unit").assertIsDisplayed()
    }

    @Test fun searchFindsAppsAndSettingsPages() = withSearchExtras {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        rule.onNodeWithTag("search").performTextInput("bluetooth")
        rule.onNodeWithTag("result-settings").assertIsDisplayed()
        rule.onNodeWithTag("search").performTextClearance()
        rule.onNodeWithTag("search").performTextInput("sett")
        rule.onAllNodesWithText("Settings")[0].assertIsDisplayed()
    }

    @Test fun theDrawerPutsAnAppUsedLatelyBeforeOnesNotUsed() {
        val app = App.instance
        rule.waitUntil(timeoutMillis = 10_000) { app.use.loaded.value && app.apps.loaded.value }
        val shown = app.apps.apps.value.filter { it.key !in app.layout.data.value.hidden && it.user != app.apps.privateUser }
        // The A–Z first of the apps not used yet, and the A–Z last, used now.
        val unused = shown.first { app.use.opens.value[it.id.pkg] == null }
        val used = shown.last { it.id.pkg != unused.id.pkg }
        app.use.launched(used.id.pkg)
        rule.waitUntil(timeoutMillis = 5_000) { app.use.opens.value[used.id.pkg] != null }
        // An app off the screen is further down.
        fun before(a: AppEntry, b: AppEntry): Boolean {
            val x = rule.onAllNodesWithTag("app:${a.key}").fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return false
            val y = rule.onAllNodesWithTag("app:${b.key}").fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return true
            return x.top < y.top - 1f || (kotlin.math.abs(x.top - y.top) <= 1f && x.left < y.left)
        }
        try {
            app.settings.set("drawer.by_use", "true")
            rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
            rule.onNodeWithTag("drawer-grid").assertIsDisplayed()
            org.junit.Assert.assertTrue("${used.label} before ${unused.label}", before(used, unused))
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            // Off: A–Z again.
            app.settings.set("drawer.by_use", "false")
            rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
            rule.onNodeWithTag("drawer-grid").assertIsDisplayed()
            org.junit.Assert.assertTrue("${unused.label} before ${used.label}", before(unused, used))
        } finally {
            app.settings.set("drawer.by_use", "true")
        }
    }

    @Test fun hiddenAppsMoveBelowTheDividerAndStaySearchableUntilMovedToPrivate() {
        val app = App.instance
        rule.waitUntil(timeoutMillis = 10_000) { app.apps.loaded.value }
        val before = app.layout.data.value
        val camera = app.apps.apps.value.first { it.label == "Camera" }
        val tag = "app:${camera.key}"
        try {
            rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
            val grid = rule.onNodeWithTag("drawer-grid")
            grid.performScrollToNode(hasTestTag(tag))
            rule.onNodeWithTag(tag).performTouchInput { longClick() }
            rule.onNodeWithTag("menu-hide").performClick()
            grid.performScrollToNode(hasTestTag("hidden-divider"))
            grid.performScrollToNode(hasTestTag(tag))
            val line = rule.onNodeWithTag("hidden-divider").assertIsDisplayed().fetchSemanticsNode()
            val cell = rule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
            org.junit.Assert.assertTrue(cell.boundsInRoot.top >= line.boundsInRoot.bottom)
            val search = rule.onNodeWithTag("search")
            search.performTextInput("camera")
            val hit = rule.onNodeWithTag("result-app").assertIsDisplayed().assertTextContains("Camera")
            hit.performTouchInput { longClick() }
            rule.onNodeWithTag("menu-private").performClick()
            rule.onNodeWithTag("result-app").assertDoesNotExist()
            search.performTextClearance()
            rule.onNodeWithTag("hidden-divider").assertDoesNotExist()
            // The pager can keep the other page composed just off screen.
            val inDrawer = rule.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag("drawer-grid")))
            val inPrivate = rule.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag("hidden-grid")))
            inDrawer.assertDoesNotExist()
            grid.performTouchInput { swipeRight() }
            rule.onNodeWithText("Private").assertIsDisplayed()
            inPrivate.assertIsDisplayed().performTouchInput { longClick() }
            rule.onNodeWithTag("menu-show").performClick()
            inPrivate.assertDoesNotExist()
            rule.onNodeWithTag("hidden-grid").performTouchInput { swipeLeft() }
            grid.performScrollToNode(hasTestTag(tag))
            inDrawer.assertIsDisplayed()
            org.junit.Assert.assertFalse(camera.key in app.layout.data.value.privateApps)
        } finally {
            app.layout.replace(before)
        }
    }

    @Test fun holdingOnePinOnAnotherMakesAFolder() {
        // Two app pins on home: seeded on first run, made here when not
        // (a skipped test passed for a run that checked nothing).
        if (App.instance.layout.data.value.pins.filterIsInstance<Pin.App>().size < 2) {
            val two = App.instance.apps.apps.value.filter { !it.otherProfile }.take(2)
            org.junit.Assert.assertEquals("two apps installed", 2, two.size)
            App.instance.layout.update { d -> two.forEach { e -> d.pins.add(Pin.App(e.id)) } }
            rule.waitForIdle()
        }
        val before = App.instance.layout.data.value.pins.filterIsInstance<Pin.App>()
        val origin = rule.onNodeWithTag("pins").fetchSemanticsNode().boundsInRoot.topLeft
        val first = rule.onNodeWithTag("app:${before[0].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        val second = rule.onNodeWithTag("app:${before[1].id.key()}").fetchSemanticsNode().boundsInRoot.center - origin
        rule.onNodeWithTag("pins").performTouchInput {
            down(first)
            advanceEventTime(800)
            moveTo(second)
            // Rested over its icon (a quick drop moves instead, 2026-11-18).
            advanceEventTime(900)
            up()
        }
        rule.waitForIdle()
        val after = App.instance.layout.data.value
        org.junit.Assert.assertTrue(
            "a folder pin appears",
            after.pins.any { it is Pin.FolderRef },
        )
        // Put it back: dissolve every folder.
        App.instance.layout.update { d ->
            val out = mutableListOf<Pin>()
            for (p in d.pins) {
                if (p is Pin.FolderRef) out.addAll(d.folders[p.folderId]?.items.orEmpty()) else out.add(p)
            }
            d.pins.clear()
            d.pins.addAll(out)
            d.folders.clear()
        }
    }

    @Test fun againWithSlightMovementSavesOnceAndHomeStaysFreeOfCounts() {
        val app = App.instance
        val e = Words.engine(app)
        val word = freshWord()
        val clock = app.settings.bool("home.clock")
        val count = app.settings.number("words.count")
        try {
            e.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settings.set("home.clock", "false")
            app.settings.set("words.count", "12")
            app.settingsChanged()
            fun visible() = rule.onAllNodesWithTag("word:fr:$word").fetchSemanticsNodes().isNotEmpty()
            toggleReview()
            rule.waitUntil(timeoutMillis = 20_000) { visible() }
            val before = Today.reviewed.value
            rule.onNodeWithTag("word:fr:$word").performClick()
            rule.onNodeWithTag("review-again").performTouchInput {
                swipe(center, center + Offset(height / 4f, 0f), durationMillis = 135)
            }
            rule.waitUntil(timeoutMillis = 10_000) { !visible() && !e.reviewDue("fr", word) && Today.reviewed.value > before }
            assertEquals(before + 1, Today.reviewed.value)
            rule.onNodeWithTag("today").assertDoesNotExist()
            rule.onNodeWithText("1 word today").assertDoesNotExist()
            rule.onNodeWithText("words today", substring = true).assertDoesNotExist()
        } finally {
            e.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.NEW)
            app.settings.set("home.clock", clock.toString())
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    @Test fun newLearningCardsArriveOnceAndOnlyTheChosenMeaningRetires() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val tools = ReviewTools(app.filesDir, app.cacheDir, "https://words.invalid")
        val term = "louer"
        val corrected = uk.ccez.keys.core.ScreenWord("fr", "soleil", "soleil", "sun", emptyList())
        val before = Today.reviewed.value
        val count = app.settings.number("words.count")
        val learning = uk.ccez.keys.core.WordStatus.LEARNING
        val data = """[{"lang":"fr","word":"louer","cards":[
            {"id":0,"meaning":"to rent","examples":[
            {"line":"Je loue un vélo.","translation":"I rent a bike.","focus":"to rent","form":"loue"},
            {"line":"Nous louons une maison.","translation":"We rent a house.","focus":"to rent","form":"louons"}]},
            {"id":0,"meaning":"to praise","examples":[
            {"line":"Elle loue son courage.","translation":"She praises his courage.","focus":"to praise","form":"loue"},
            {"line":"On a loué ses efforts.","translation":"His efforts were praised.","focus":"to praise","form":"loué"}]}]}]"""
        fun visible(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        try {
            app.settings.set("words.count", "0")
            rule.onNodeWithTag("review-handle").assertDoesNotExist()
            app.settingsChanged()
            rule.waitForIdle()
            engine.setWordStatus("fr", term, learning)
            engine.setWordStatus("fr", corrected.word, learning)
            tools.edit(corrected, "the sun")
            var pulls = 0
            tools.syncCards(engine) { url, query ->
                assertEquals("https://words.invalid/review/cards", url)
                check(term in query.toString() && corrected.word !in query.toString())
                pulls++
                data.toByteArray()
            }
            assertEquals(1, pulls)
            assertEquals(2, engine.homeSenses("fr", term).size)
            // A correction started on the plain card can finish after the import.
            val original = corrected.copy(word = term, shown = term)
            tools.correctOriginal(original, "to rent out")
            check(engine.homeSenses("fr", term).isEmpty())
            tools.syncCards(engine) { _, query ->
                check(term !in query.toString())
                "[]".toByteArray()
            }
            tools.correctOriginal(original, null)
            tools.syncCards(engine) { _, _ -> data.toByteArray() }
            assertEquals(2, engine.homeSenses("fr", term).size)
            assertEquals("the sun", tools.correction(corrected))
            // Old automatic cards refresh once, even after a restart. The
            // server supplies the comparison copy without receiving local edits.
            val beforeRefresh = engine.homeSenses("fr", term)
            val upgrade = org.json.JSONArray(data)
            val item = upgrade.getJSONObject(0)
            val cards = item.getJSONArray("cards")
            item.put("usageVersion", 1).put("previous", org.json.JSONArray(cards.toString()))
            for (i in 0 until cards.length()) cards.getJSONObject(i).getJSONArray("examples").remove(1)
            tools.syncCards(engine) { _, query ->
                val request = query.getJSONObject(0)
                check(request.getBoolean("refresh") && request.getString("word") == term)
                check(request.length() == 3 && corrected.word !in query.toString())
                upgrade.toString().toByteArray()
            }
            val refreshed = engine.homeSenses("fr", term)
            assertEquals(beforeRefresh.map { it.id }, refreshed.map { it.id })
            assertEquals(listOf(1, 1), refreshed.map { it.examples.size })
            tools.syncCards(engine) { _, query ->
                check(term !in query.toString() && corrected.word !in query.toString())
                "[]".toByteArray()
            }
            // The hub assigns identity independently of the local scheduler.
            item.put("rev", 1).put("status", "learning").put("token", "first")
            cards.getJSONObject(0).put("sid", 31).put("primary", true)
            cards.getJSONObject(1).put("sid", 32).put("primary", false)
            check(tools.syncStudy(engine) { url, body ->
                assertEquals("https://words.invalid/deck/study", url)
                check(term in body.toString() && corrected.word !in body.toString())
                upgrade.toString().toByteArray()
            })
            assertEquals(refreshed.map { it.id }, engine.homeSenses("fr", term).map { it.id })
            tools.syncStudy(engine) { _, body ->
                check("first" in body.toString() && corrected.word !in body.toString())
                "[]".toByteArray()
            }
            engine.setWordStatus("fr", corrected.word, uk.ccez.keys.core.WordStatus.NEW)
            app.settings.set("words.count", "12")
            Words.applyWordSettings(app, engine)
            toggleReview()
            rule.waitUntil(15_000) { rule.onAllNodesWithTag("word:fr:louer").fetchSemanticsNodes().isNotEmpty() }
            val word = rule.onNodeWithTag("word:fr:louer")
            fun noAnswer() {
                rule.onNodeWithTag("example-pages").assertDoesNotExist()
                rule.onNodeWithTag("example-count").assertDoesNotExist()
                rule.onNodeWithText("I rent a bike.", useUnmergedTree = true).assertDoesNotExist()
            }
            noAnswer()
            val front = rule.onNodeWithTag("review-context", useUnmergedTree = true)
            val text = front.assertIsDisplayed().fetchSemanticsNode().config[SemanticsProperties.Text].single()
            val focus = text.spanStyles.single()
            assertEquals("Je loue un vélo.", text.text)
            assertEquals("loue", text.text.substring(focus.start, focus.end))
            rule.onNodeWithText("to rent", useUnmergedTree = true).assertDoesNotExist()
            fun bounds(vararg tags: String) = tags
                .map { rule.onNodeWithTag(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
            fun anchors() = bounds("word:fr:louer", "ask-strip", "review-again", "review-good", "review-easy")
            val closed = bounds("word:fr:louer", "ask-strip")
            rule.onNodeWithTag("review-good").assertDoesNotExist()
            capture("review-closed")
            word.performClick()
            rule.onNodeWithText("to rent").assertIsDisplayed()
            val baseline = anchors()
            assertEquals(closed, baseline.take(2))
            rule.onNodeWithText("Je loue un vélo.").assertIsDisplayed()
            rule.onNodeWithText("I rent a bike.").assertIsDisplayed()
            rule.onNodeWithTag("example-count").assertDoesNotExist()
            rule.onNodeWithTag("example-next").assertDoesNotExist()
            capture("review-examples")
            rule.onNodeWithText("to rent").performClick()
            noAnswer()
            capture("review-auto")
            assertEquals(baseline, anchors())
            rule.onNodeWithContentDescription("More options").performClick()
            rule.onNodeWithText("Show examples").assertDoesNotExist()
            rule.onNodeWithText("Hide examples").assertDoesNotExist()
            rule.onNodeWithText("Mark word known").assertDoesNotExist()
            rule.onNodeWithText("Mark meaning known").assertDoesNotExist()
            rule.onNodeWithText("Mark known").assertIsDisplayed()
            rule.onNodeWithText("This meaning").assertDoesNotExist()
            rule.onNodeWithText("Edit card").assertIsDisplayed()
            rule.onNodeWithText("Make a picture").assertDoesNotExist()
            capture("review-meaning-known")
            rule.onNodeWithText("Mark known").performClick()
            rule.waitUntil(10_000) {
                engine.homeSenses("fr", term).first().known && !visible("to rent") &&
                    rule.onAllNodesWithTag("word:fr:louer").fetchSemanticsNodes().isNotEmpty()
            }
            noAnswer()
            assertEquals(learning, engine.wordStatus("fr", term))
            assertEquals(listOf(true, false), engine.homeSenses("fr", term).map { it.known })
            rule.onNodeWithText("Elle loue son courage.").assertIsDisplayed()
            word.performClick()
            rule.onNodeWithText("to praise").assertIsDisplayed()
            rule.onNodeWithText("She praises his courage.").assertIsDisplayed()
            rule.onNodeWithContentDescription("More options").performClick()
            // The editor can also restore the known card.
            rule.onNodeWithText("Edit card").assertIsDisplayed()
            rule.onNodeWithText("Whole word").assertDoesNotExist()
            rule.onNodeWithText("Mark known").performClick()
            rule.waitUntil(10_000) { engine.wordStatus("fr", term) == uk.ccez.keys.core.WordStatus.KNOWN }
            assertEquals(before, Today.reviewed.value)
        } finally {
            tools.edit(corrected, null)
            engine.setWordStatus("fr", corrected.word, uk.ccez.keys.core.WordStatus.NEW)
            engine.setWordStatus("fr", term, uk.ccez.keys.core.WordStatus.NEW)
            engine.saveHomeSenses("fr", term, emptyList())
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    @Test fun aStudyDownloadUpdatesTheClosedPromptButNeverChangesAnOpenAnswer() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val tools = ReviewTools(app.filesDir, app.cacheDir, "https://words.invalid")
        val term = "porter"
        val tag = "word:fr:$term"
        val before = Today.reviewed.value
        val count = app.settings.number("words.count")
        fun sync(rev: Int, objectFr: String, objectEn: String) {
            check(tools.syncStudy(engine) { _, body ->
                check(term in body.toString())
                """[{"lang":"fr","word":"porter","rev":$rev,"token":"v$rev","status":"learning","cards":[
                    {"id":0,"primary":true,"sid":61,"meaning":"to wear","examples":[
                    {"line":"Il porte un $objectFr.","form":"porte","focus":"to wear","translation":"He wears a $objectEn."}]},
                    {"id":0,"primary":false,"sid":62,"meaning":"to carry","examples":[
                    {"line":"Elle porte une valise.","form":"porte","focus":"to carry","translation":"She carries a suitcase."}]}]}]""".toByteArray()
            })
        }
        fun waitFor(line: String) = rule.waitUntil(8_000) {
            rule.onAllNodesWithText(line, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        try {
            engine.setWordStatus("fr", term, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settings.set("words.count", "12")
            app.settingsChanged()
            toggleReview()
            rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("review-context", useUnmergedTree = true).assertDoesNotExist()
            val turn = Words.homeTurn
            sync(1, "manteau", "coat")
            waitFor("Il porte un manteau.")
            rule.onNodeWithTag(tag).performClick()
            waitFor("He wears a coat.")
            sync(2, "chapeau", "hat")
            rule.onNodeWithText("He wears a coat.").assertIsDisplayed()
            rule.onNodeWithText("He wears a hat.").assertDoesNotExist()
            pressBack()
            rule.onNodeWithTag(tag).assertDoesNotExist()
            toggleReview()
            waitFor("Il porte un chapeau.")
            rule.onNodeWithTag(tag).performClick()
            waitFor("He wears a hat.")
            assertEquals(before, Today.reviewed.value)
            assertEquals(turn, Words.homeTurn)
        } finally {
            engine.setWordStatus("fr", term, uk.ccez.keys.core.WordStatus.NEW)
            engine.saveHomeSenses("fr", term, emptyList())
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    @Test fun swipeFromHomeWordOpensAppDrawerWithExamplesHidden() {
        val app = App.instance
        val e = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val term = "entraver"
        val before = Today.reviewed.value
        val count = app.settings.number("words.count")
        try {
            val example = HomeExample("La pluie entrave les recherches.", "Rain is hindering the search.", "entrave", "to hinder")
            check(e.saveHomeSenses("fr", term, listOf(HomeSense(0uL, "to hinder", listOf(example)))))
            e.setWordStatus("fr", term, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settings.set("words.count", "12")
            app.settingsChanged()
            toggleReview()
            rule.waitUntil(15_000) { rule.onAllNodesWithTag("word:fr:entraver").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText(example.line).assertDoesNotExist()
            val travel = with(rule.density) { Offset(5.dp.toPx(), 70.dp.toPx()) }
            rule.onNodeWithTag("word:fr:entraver").performTouchInput {
                swipe(center, center - travel, durationMillis = 270)
            }
            rule.waitUntil(8_000) { rule.onAllNodesWithTag("search").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithTag("search").assertIsDisplayed()
            assertEquals(before, Today.reviewed.value)
            check(e.reviewDue("fr", term))
            rule.waitForIdle()
            val image = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            app.filesDir.resolve("review-drawer.png").outputStream().use {
                check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            e.setWordStatus("fr", term, uk.ccez.keys.core.WordStatus.NEW)
            e.saveHomeSenses("fr", term, emptyList())
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    @Test fun twoMeaningsOfOneWordHaveSeparateGradesAndHistory() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val word = "voler"
        val cards = listOf(
            HomeSense(0uL, "to fly", listOf(HomeExample("Cet oiseau aime voler.", "This bird likes to fly.", "voler", "to fly"))),
            HomeSense(0uL, "to steal", listOf(HomeExample("Il a essayé de voler ma montre.", "He tried to steal my watch.", "voler", "to steal"))),
        )
        val tag = "word:fr:$word"
        fun visible() = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        fun checkCard(): HomeSense {
            rule.waitUntil(15_000) { visible() }
            rule.onNodeWithTag("example-sentence").assertDoesNotExist()
            val prompt = rule.onNodeWithTag("review-context", useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.Text].single().text
            for (card in cards) {
                rule.onNodeWithText(card.meaning, useUnmergedTree = true).assertDoesNotExist()
                rule.onNodeWithText(card.examples.single().translation, useUnmergedTree = true).assertDoesNotExist()
            }
            rule.onNodeWithTag(tag).performClick()
            val card = cards.single { rule.onAllNodesWithText(it.meaning).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(card.examples.single().line, prompt)
            rule.onNodeWithText(card.examples.single().translation).assertIsDisplayed()
            pressBack()
            rule.onNodeWithTag(tag).assertDoesNotExist()
            toggleReview()
            rule.onNodeWithTag("review-meaning").assertDoesNotExist()
            return card
        }
        val before = Today.reviewed.value
        try {
            check(engine.saveHomeSenses("fr", word, cards))
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settingsChanged()
            toggleReview()
            val first = checkCard()
            val second = cards.single { it != first }
            rule.onNodeWithTag("review-easy").assertDoesNotExist()
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag("review-easy").performClick()
            rule.waitUntil(10_000) { Today.reviewed.value == before + 1 }
            assertEquals(second, checkCard())
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag("review-good").performClick()
            rule.waitUntil(10_000) { !visible() && Today.reviewed.value == before + 2 }
            previousWord()
            assertEquals(second, checkCard())
            rule.onNodeWithTag("review-good").assertIsSelected()
            previousWord()
            assertEquals(first, checkCard())
            rule.onNodeWithTag("review-easy").assertIsSelected()
            rule.onNodeWithTag("review-again").performClick()
            rule.waitUntil(10_000) { !visible() }
            previousWord()
            assertEquals(second, checkCard())
            rule.onNodeWithTag("review-good").assertIsSelected()
            previousWord()
            assertEquals(first, checkCard())
            rule.onNodeWithTag("review-again").assertIsSelected()
            assertEquals(before + 2, Today.reviewed.value)
        } finally {
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.NEW)
            engine.saveHomeSenses("fr", word, emptyList())
            app.settingsChanged()
        }
    }

    @Test fun previousShowsTheFinalGradeAndLetsMeCorrectItOnce() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val word = freshWord()
        val tag = "word:fr:$word"
        fun visible() = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        val before = Today.reviewed.value
        try {
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settingsChanged()
            toggleReview()
            rule.waitUntil(15_000) { visible() }
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag("review-easy").performClick()
            rule.waitUntil(10_000) { !visible() && Today.reviewed.value == before + 1 }
            previousWord()
            rule.waitUntil(10_000) { visible() }
            rule.onNodeWithTag("review-easy").assertIsSelected()
            org.junit.Assert.assertFalse(engine.reviewDue("fr", word))
            rule.onNodeWithTag("review-meaning").assertDoesNotExist()
            rule.onNodeWithTag("previous-word").assertDoesNotExist()
            rule.onNodeWithTag(tag).assertIsDisplayed()
            rule.onNodeWithTag("review-again").performClick()
            rule.waitUntil(10_000) { !visible() && Today.reviewed.value == before + 1 }
            org.junit.Assert.assertFalse(engine.reviewDue("fr", word))
            previousWord()
            rule.waitUntil(10_000) { visible() }
            rule.onNodeWithTag("review-again").assertIsSelected()
            rule.onNodeWithTag(tag).performTouchInput { swipeRight() }
            rule.waitUntil(10_000) { !visible() }
            assertEquals(before + 1, Today.reviewed.value)
        } finally {
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.NEW)
            app.settingsChanged()
        }
    }

    @Test fun browsingThreeWordsChangesOnlyTheChosenGradeAndReturnsToTheLiveWord() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        // Keep this set separate from the random words graded by other tests.
        val words = listOf("chat", "chien", "livre", "lait", "fermer")
        val count = app.settings.number("words.count")
        val order = mutableListOf<String>()
        fun visible(w: String) = rule.onAllNodesWithTag("word:fr:$w").fetchSemanticsNodes().isNotEmpty()
        fun schedule() = org.json.JSONObject(app.filesDir.resolve("launcher-core/screen-words.json").readText())
        fun card(w: String) = schedule().getJSONObject("fr\t$w")
        val before = Today.reviewed.value
        try {
            words.forEach { engine.setWordStatus("fr", it, uk.ccez.keys.core.WordStatus.LEARNING) }
            val due = engine.learningWords().filter { it.lang == "fr" && engine.reviewDue(it.lang, it.word) }
            assertEquals(words.toSet(), due.map { it.word }.toSet())
            app.settings.set("words.count", "12")
            app.settingsChanged()
            // Start a Home visit with the five words already in the queue.
            rule.activityRule.scenario.recreate()
            rule.waitUntil(10_000) { rule.activity.hasWindowFocus() }
            toggleReview()
            rule.waitUntil(15_000) { words.any(::visible) }
            val initial = words.first(::visible)
            // A refresh swaps the live word in place. The first grade below
            // must apply to the new word, even without an intervening skip.
            app.settings.set("words.count", "11")
            app.settingsChanged()
            rule.waitUntil(10_000) { !visible(initial) && words.any(::visible) }
            repeat(4) {
                rule.waitUntil(15_000) { words.any(::visible) }
                val word = words.first(::visible)
                order.add(word)
                rule.onNodeWithTag("word:fr:$word").performClick()
                rule.onNodeWithTag("review-easy").assertIsDisplayed().performClick()
                rule.waitUntil(10_000) { !engine.reviewDue("fr", word) }
                rule.waitUntil(10_000) { !visible(word) && Today.reviewed.value == before + order.size }
            }
            assertEquals(4, order.distinct().size)
            val live = words.single { it !in order }
            rule.waitUntil(10_000) { visible(live) }
            val grades = order.associateWith { card(it).toString() }
            for (i in 3 downTo 1) {
                previousWord()
                rule.waitUntil(10_000) { visible(order[i]) }
                rule.onNodeWithTag("review-easy").assertIsSelected()
                assertEquals(before + 4, Today.reviewed.value)
            }
            rule.onNodeWithTag("previous-word").assertDoesNotExist()
            rule.onNodeWithTag("word:fr:${order[1]}").assertIsDisplayed()
            assertEquals(grades, order.associateWith { card(it).toString() })
            rule.onNodeWithTag("review-good").performClick()
            rule.waitUntil(10_000) { visible(live) && card(order[1]).toString() != grades[order[1]] }
            val corrected = card(order[1])
            assertEquals(1, corrected.getInt("reps"))
            assertEquals(600L, corrected.getLong("due") - corrected.getLong("last"))
            for (w in order - order[1]) assertEquals(grades[w], card(w).toString())
            repeat(3) { previousWord() }
            rule.waitUntil(10_000) { visible(order[1]) }
            rule.onNodeWithTag("review-good").assertIsSelected().performClick()
            rule.waitUntil(10_000) { visible(live) }
            assertEquals(corrected.toString(), card(order[1]).toString())
            assertEquals(before + 4, Today.reviewed.value)
        } finally {
            words.forEach { engine.setWordStatus("fr", it, uk.ccez.keys.core.WordStatus.NEW) }
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    @Test fun previousAfterASkipShowsTheSkippedWordWithoutGrading() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val words = freshWords(2)
        fun visible(w: String) = rule.onAllNodesWithTag("word:fr:$w").fetchSemanticsNodes().isNotEmpty()
        val before = Today.reviewed.value
        try {
            words.forEach { engine.setWordStatus("fr", it, uk.ccez.keys.core.WordStatus.LEARNING) }
            app.settingsChanged()
            toggleReview()
            rule.waitUntil(15_000) { words.any(::visible) }
            val first = words.first(::visible)
            val next = words.first { it != first }
            rule.onNodeWithTag("word:fr:$first").performTouchInput { swipeLeft() }
            rule.waitUntil(10_000) { visible(next) }
            pressBack()
            rule.onNodeWithTag("word:fr:$next").assertDoesNotExist()
            toggleReview()
            rule.onNodeWithTag("word:fr:$next").assertIsDisplayed()
            previousWord()
            rule.waitUntil(10_000) { visible(first) }
            assertEquals(before, Today.reviewed.value)
            rule.onNodeWithTag("word:fr:$first").performTouchInput { swipeLeft() }
            rule.waitUntil(10_000) { visible(next) }
            assertEquals(before, Today.reviewed.value)
            previousWord()
            rule.waitUntil(10_000) { visible(first) }
            // Skipped, so there's no grade to show yet.
            rule.onNodeWithTag("review-easy").assertDoesNotExist()
            rule.onNodeWithTag("word:fr:$first").performClick()
            rule.onNodeWithTag("review-easy").performClick()
            rule.waitUntil(10_000) { visible(next) && Today.reviewed.value == before + 1 }
            org.junit.Assert.assertFalse(engine.reviewDue("fr", first))
        } finally {
            words.forEach { engine.setWordStatus("fr", it, uk.ccez.keys.core.WordStatus.NEW) }
            app.settingsChanged()
        }
    }

    private fun toggleReview() {
        rule.onNodeWithTag("review-handle").performTouchInput { click() }
    }

    private fun previousWord() {
        rule.onNodeWithTag("previous-word").performTouchInput { click() }
    }

    private fun pressBack() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test fun homeTapTogglesOneCardAndBackHidesItWithoutGrading() {
        val app = App.instance
        val engine = Words.engine(app)
        check(app.settings.get("words.server") == "")
        val word = freshWord()
        val tag = "word:fr:$word"
        val clock = app.settings.bool("home.clock")
        val count = app.settings.number("words.count")
        val before = Today.reviewed.value
        val turn = Words.homeTurn
        try {
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.LEARNING)
            app.settings.set("home.clock", "false")
            app.settings.set("words.count", "12")
            app.settingsChanged()
            val card = rule.onNodeWithTag(tag)
            card.assertDoesNotExist()
            val row = rule.onNodeWithTag("date-and-app").assertIsDisplayed()
            val position = row.fetchSemanticsNode().boundsInRoot
            capture("review-hidden")
            assertEquals(turn, Words.homeTurn)
            rule.onNodeWithTag("home-empty").performTouchInput { click() }
            rule.waitUntil(15_000) { rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            capture("review-shown")
            assertEquals(position, row.fetchSemanticsNode().boundsInRoot)
            toggleReview()
            card.assertDoesNotExist()
            toggleReview()
            card.assertIsDisplayed()
            pressBack()
            card.assertDoesNotExist()
            toggleReview()
            card.performTouchInput { click() }
            rule.onNodeWithTag("review-good").assertIsDisplayed()
            pressBack()
            card.assertDoesNotExist()
            toggleReview()
            card.assertIsDisplayed()
            rule.onNodeWithTag("review-good").assertDoesNotExist()
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
            card.assertDoesNotExist()
            assertEquals(turn + 1uL, Words.homeTurn)
            assertEquals(before, Today.reviewed.value)
            org.junit.Assert.assertTrue(engine.reviewDue("fr", word))
        } finally {
            engine.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.NEW)
            app.settings.set("home.clock", clock.toString())
            app.settings.set("words.count", count.toString())
            app.settingsChanged()
        }
    }

    private fun capture(name: String) {
        val app = App.instance
        rule.waitForIdle()
        val image = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        app.filesDir.resolve("$name.png").outputStream().use {
            check(image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun reviewReturnsAfterDrawingAndOnlyAButtonGradesIt() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val e = Words.engine(ctx)
        // A real word (the core saves nothing it can't find in the
        // dictionary), a different one most runs: a graded word keeps its
        // FSRS card and isn't due again for a while.
        val word = freshWord()
        e.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.LEARNING)
        // The keyboard and home use the same core schedule.
        App.instance.settings.set("words.count", "12")
        App.instance.settingsChanged()
        try {
            val tag = "word:fr:$word"
            fun visible() = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            toggleReview()
            rule.waitUntil(timeoutMillis = 20_000) { visible() }
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag("review-easy").assertIsDisplayed()
            rule.onNodeWithTag("review-again").assertIsDisplayed()
            pressBack()
            rule.onNodeWithTag(tag).assertDoesNotExist()
            toggleReview()
            rule.onNodeWithTag("sketchpad").performClick()
            rule.onNodeWithTag("review-good").assertDoesNotExist()
            org.junit.Assert.assertTrue(e.reviewDue("fr", word))
            rule.onNodeWithTag("sketchpad").performClick()
            rule.waitUntil(timeoutMillis = 10_000) { visible() }
            rule.onNodeWithTag(tag).performClick()
            rule.onNodeWithTag("review-good").performClick()
            rule.waitUntil(timeoutMillis = 10_000) { !visible() && !e.reviewDue("fr", word) }
            // Graded Good: the core no longer offers it right away.
            val due = Words.screenWords(ctx, emptyList()).map { it.word }
            org.junit.Assert.assertFalse("graded word not due again", word in due)
        } finally {
            e.setWordStatus("fr", word, uk.ccez.keys.core.WordStatus.NEW)
            App.instance.settings.set("words.count", "4")
            App.instance.settingsChanged()
        }
    }

    @Test fun extraSearchResultsSkipWordLookups() = withSearchExtras {
        rule.onNodeWithTag("llm-ask").performTouchInput { swipeUp() }
        val field = rule.onNodeWithTag("search")
        field.performTextInput("libre")
        field.assertTextContains("libre")
        rule.onNodeWithTag("word-card").assertDoesNotExist()
        rule.onNodeWithTag("word-known").assertDoesNotExist()
        field.performTextClearance()
        field.performTextInput("2+3")
        rule.onNodeWithTag("result-calc").assertIsDisplayed()
    }

    @Test fun aGatedAppAsksOneWordFirst() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val e = Words.engine(ctx)
        val gateWord = freshWord()
        e.setWordStatus("fr", gateWord, uk.ccez.keys.core.WordStatus.LEARNING)
        App.instance.settings.set("words.count", "12")
        App.instance.settingsChanged()
        val camera = App.instance.apps.apps.value.firstOrNull { it.label == "Camera" }
        org.junit.Assume.assumeTrue("needs Camera", camera != null)
        App.instance.layout.update { it.gates.add(camera!!.key) }
        try {
            rule.onNodeWithTag("app:${camera!!.key}").performClick()
            rule.waitUntil(timeoutMillis = 15_000) {
                rule.onAllNodesWithTag("gate").fetchSemanticsNodes().isNotEmpty()
            }
            val dueBefore = Words.screenWords(ctx, emptyList()).map { it.word }
            val grades = listOf("gate-again", "gate-good", "gate-easy")
            val word = rule.onNodeWithTag("gate-word")
            val closed = word.fetchSemanticsNode().boundsInRoot
            for (grade in grades) rule.onNodeWithTag(grade).assertDoesNotExist()
            word.performClick()
            for (grade in grades) rule.onNodeWithTag(grade).assertIsDisplayed()
            assertEquals(closed, word.fetchSemanticsNode().boundsInRoot)
            rule.onNodeWithTag("gate-good").performClick()
            // The app opens over us; the core tells whether the grade landed.
            val deadline = System.currentTimeMillis() + 10_000
            var graded = false
            while (System.currentTimeMillis() < deadline) {
                val dueAfter = Words.screenWords(ctx, emptyList()).map { it.word }
                if (dueAfter.size < dueBefore.size) {
                    graded = true
                    break
                }
                Thread.sleep(250)
            }
            org.junit.Assert.assertTrue("one fewer word due after Good", graded)
        } finally {
            App.instance.layout.update { it.gates.remove(camera!!.key) }
            e.setWordStatus("fr", gateWord, uk.ccez.keys.core.WordStatus.NEW)
            App.instance.settings.set("words.count", "4")
            App.instance.settingsChanged()
        }
    }

    @Test fun returningHomeLeavesCopiedTextAlone() {
        val cm = rule.activity.getSystemService(android.content.ClipboardManager::class.java)
        cm.setPrimaryClip(android.content.ClipData.newPlainText("", "libre"))
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.onNodeWithTag("home").assertIsDisplayed()
        rule.onNodeWithTag("clip-strip").assertDoesNotExist()
        rule.onNodeWithText("libre").assertDoesNotExist()
        assertEquals("libre", cm.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun longPressOnEmptyHomeOpensSettings() {
        rule.onNodeWithTag("home-empty").performTouchInput { longClick() }
        rule.onNodeWithTag("settings").assertIsDisplayed()
        rule.onNodeWithTag("setting:home.accent").assertIsDisplayed()
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("setting:words.count"))
        rule.onNodeWithTag("setting:words.count").assertIsDisplayed()
    }

    private fun freshWord() = freshWords(1).single()

    /** Pick distinct dictionary words. Earlier runs may have graded some of them. */
    private fun freshWords(count: Int) = listOf(
        "maison", "fenêtre", "cuisine", "voiture", "chemin", "montagne", "rivière", "forêt", "nuage", "orage",
        "jardin", "village", "marché", "boulanger", "fromage", "poisson", "cerise", "citron", "farine", "beurre",
        "bouteille", "chaise", "armoire", "couteau", "fourchette", "assiette", "serviette", "oreiller", "couverture", "lampe",
        "écharpe", "manteau", "chaussure", "chapeau", "ceinture", "parapluie", "valise", "billet", "gare", "avion",
        "bateau", "vélo", "camion", "moteur", "roue", "pont", "tunnel", "colline", "plage", "sable",
        "falaise", "étoile", "lune", "soleil", "printemps", "automne", "hiver", "glace", "neige", "vent",
    ).shuffled().asSequence().filter { Words.engine(App.instance).reviewDue("fr", it) }
        .take(count).toList().also { check(it.size == count) }
}
