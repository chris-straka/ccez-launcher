package uk.ccez.launcher

import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.ScreenWord

class ReviewToolsTest {
    private val root = Files.createTempDirectory("word-card").toFile()
    private val word = ScreenWord("fr", "école", "l’école", "school", emptyList())
    private val school = """[{"synonyms":["the school"],"examples":[{"line":"Les élèves sortent de l’école.","form":"école",
        "focus":"the school","translation":"The students leave the school.","cue":"Les élèves"}]}]"""
    private val data = """{"words":[
        {"word":"école","lang":"de","picture":4,"meaning":"other"},
        {"word":"E\u0301cole","lang":"fr","picture":8,"meaning":"  her school ","making":true,
         "note":{"line":"Son école est grande.","form":"école","translation":"Her school is big.","hook":null}}]}"""
    @After fun clean() { root.deleteRecursively() }

    @Test fun oneGlossUsesTheTranslationOrAsksForTheExactOccurrence() {
        val hint = ReviewHint("Je lis ce livre.", "lis", "I read this book.")
        val labels = listOf("pound (weight)", "book (printed work)", "book (part of a longer work)")
        val offline = ReviewTools(root, root, "")
        assertEquals("book", offline.contextualMeaning("fr", hint, "livre", 10, labels))
        val unclear = hint.copy(translation = "I am reading this.")
        assertNull(offline.contextualMeaning("fr", unclear, "livre", 10, labels))
        var calls = 0
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { _, body ->
            calls++
            val json = body!!.getJSONArray("messages").getJSONObject(1).getString("content")
            val input = JSONObject(json)
            assertEquals("livre", input.getString("term"))
            assertEquals("Je lis ce ", input.getString("before"))
            assertEquals(".", input.getString("after"))
            """{"choices":[{"message":{"content":"book"}}]}""".toByteArray()
        })
        repeat(2) { assertEquals("book", tools.contextualMeaning("fr", unclear, "livre", 10, labels)) }
        assertEquals(1, calls)
    }

    @Test fun editsUseTheSavedWordAndLanguageAndSurviveOffline() {
        val tools = ReviewTools(root, root, "")
        tools.edit(word, "  a school  ")
        val reopened = ReviewTools(root, root, "")
        assertEquals("a school", reopened.correction(word.copy(shown = "école")))
        assertNull(reopened.correction(word.copy(lang = "de")))
        assertTrue(runCatching { tools.edit(word, "  ") }.isFailure)
        assertEquals("a school", tools.correction(word))
        reopened.edit(word, null)
        assertNull(tools.correction(word))
    }

    @Test fun refreshMatchesAccentsAndLanguageAndRetainsTheLastPictureWhileMaking() {
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/stuck?target=en", url)
            assertNull(body)
            data.toByteArray()
        })
        val hint = tools.refresh(word)
        assertTrue(hint.making)
        assertEquals(8L, hint.picture)
        assertEquals("her school", hint.pictureMeaning)
        assertEquals("école", hint.form)
        assertEquals("Her school is big.", hint.translation)
        assertEquals("", hint.hook)
        assertEquals(hint, ReviewTools(root, root, "https://words.invalid").cached(word))
        assertNull(ReviewTools(root, root, "https://other.invalid").cached(word))
        assertEquals(ReviewHint(), tools.cached(word.copy(lang = "es")))
    }

    @Test fun missingOrInvalidPictureMeaningLeavesTheDictionaryAsFallback() {
        val json = JSONObject(data)
        val row = json.getJSONArray("words").getJSONObject(1)
        for (value in listOf(JSONObject.NULL, "", "  ", 123)) {
            row.put("meaning", value)
            assertNull(reviewHint(json, "fr", "école").pictureMeaning)
        }
        row.remove("meaning")
        assertNull(reviewHint(json, "fr", "école").pictureMeaning)
        row.put("meaning", "her school")
        row.remove("picture")
        assertNull(reviewHint(json, "fr", "école").pictureMeaning)
    }

    @Test fun automaticPicturesUseOneReservationAndNeverReplaceAnExistingLink() {
        var posts = 0
        val example = HomeExample("Mon école.", "My school.", "école", "school")
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/stuck/example", url)
            posts++
            val request = checkNotNull(body)
            assertTrue(request.getBoolean("automatic"))
            assertEquals("école", request.getString("word"))
            assertEquals("fr", request.getString("lang"))
            assertEquals("en", request.getString("target"))
            assertEquals("school", request.getString("meaning"))
            assertEquals(example.line, request.getString("line"))
            """{"id":45}""".toByteArray()
        })
        repeat(2) { assertEquals(45L, tools.ensureExampleArt(word, "school, college", example)) }
        assertTrue(runCatching { tools.ensureExampleArt(word.copy(lang = "en"), "", example) }.isFailure)
        for (linked in listOf(example.copy(art = 5uL), example.copy(picture = 9uL), example.copy(line = ""))) {
            assertTrue(runCatching { tools.ensureExampleArt(word, "school", linked) }.isFailure)
        }
        assertEquals(1, posts)
        tools.forgetMissingArt(word, "school", example, 9L)
        assertEquals(45L, tools.artId(word, "school", example))
        tools.forgetMissingArt(word, "school", example, 45L)
        assertNull(tools.artId(word, "school", example))
    }

    @Test fun frenchSuggestionSuppliesTheBareHeadwordForLarousseAndKeepsEditsLocal() {
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/review/suggest", url)
            val suggestion = checkNotNull(body)
            assertEquals("fr", suggestion.getString("lang"))
            assertEquals("école", suggestion.getString("word"))
            assertFalse(suggestion.getBoolean("onlyCurrent"))
            val term = suggestion.getJSONObject("context")
            assertEquals(word.shown, term.getString("term"))
            assertFalse(term.has("sentence"))
            assertFalse(suggestion.toString().contains("campus"))
            school.replace(",\"cue\":\"Les élèves\"", "").toByteArray()
        }, ai = { error("Unexpected direct fallback") })
        tools.edit(word, "campus")
        assertEquals("the school", tools.suggestSenses(word, word.meaning).single().meaning)
        assertEquals("campus", tools.correction(word))
    }

    @Test fun otherLanguagesSkipTheFrenchDictionaryLookup() {
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/ai/deepseek/chat/completions", url)
            assertTrue(checkNotNull(body).has("messages"))
            """{"choices":[{"message":{"content":${JSONObject.quote(school)}}}]}""".toByteArray()
        }, ai = { error("Unexpected direct fallback") })
        val other = word.copy(lang = "de", word = "Schule", shown = "die Schule")
        assertEquals("the school", tools.suggestSenses(other, other.meaning).single().meaning)
    }

    @Test fun highEffortFallbackUsesTheExampleWithoutSendingTheEditedGloss() {
        val tools = ReviewTools(root, root, "", ai = { body ->
            assertEquals("high", body.getString("reasoning_effort"))
            assertEquals("enabled", body.getJSONObject("thinking").getString("type"))
            val term = JSONObject(body.getJSONArray("messages").getJSONObject(1).getString("content"))
            assertEquals(word.shown, term.getString("term"))
            assertEquals("Son école est grande.", term.getString("sentence"))
            assertFalse(body.toString().contains("campus"))
            school
        })
        tools.edit(word, "campus")
        assertEquals("the school", tools.suggestSenses(word, word.meaning, sentence = "Son école est grande.").single().meaning)
        assertEquals("campus", tools.correction(word))
    }

    @Test fun directSuggestionsNeedAClueOutsideTheTargetInTheSourceLine() {
        for (cue in listOf("", "école", "The students", "un livre", ".")) {
            val tools = ReviewTools(root, root, "", ai = { school.replace("\"cue\":\"Les élèves\"", "\"cue\":\"$cue\"") })
            assertTrue(runCatching { tools.suggestSenses(word, word.meaning) }.isFailure)
        }
    }

    @Test fun missingServerFailureAndEmptyAnswersTryKeysOnceEach() {
        var calls = 0
        for (response in listOf("", "offline", "null", "   ")) {
            val server = if (response.isEmpty()) "" else "https://words.invalid"
            val tools = ReviewTools(root, root, server, fetch = { _, _ ->
                if (response == "offline") throw java.io.IOException()
                val content = if (response == "null") "null" else "\"$response\""
                """{"choices":[{"message":{"content":$content}}]}""".toByteArray()
            }, ai = { calls++; school })
            assertEquals("the school", tools.suggestSenses(word, word.meaning).single().meaning)
        }
        assertEquals(4, calls)
    }

    @Test fun savedPictureKeysSurviveCacheEvictionAndSeparateSentencesMeaningsAndServers() {
        val cache = root.resolve("cache")
        val server = "https://words.invalid"
        val example = HomeExample("Une école.", "A school.", "école", "school")
        val tools = ReviewTools(root, cache, server, fetch = { url, body ->
            assertEquals("$server/stuck/example", url)
            assertEquals("school", checkNotNull(body).getString("meaning"))
            assertEquals(example.line, body.getString("line"))
            """{"id":23}""".toByteArray()
        })
        assertEquals(23L, tools.ensureExampleArt(word, "school, college", example))
        cache.deleteRecursively()
        val next = ReviewTools(root, cache, server)
        assertEquals(23L, next.artId(word, "school", example))
        assertNull(next.artId(word, "school", example.copy(line = "Cette école.")))
        assertNull(next.artId(word, "college", example.copy(focus = "")))
        assertNull(ReviewTools(root, cache, "https://elsewhere.invalid").artId(word, "school", example))
    }

    @Test fun senseSuggestionsAreUnsavedDraftsAndInvalidResponsesAreRejected() {
        val rows = """[{"synonyms":["school"],"examples":[{"line":"Je suis à l’école.","form":"école",
            "focus":"school","translation":"I'm at school."}]},{"synonyms":["school of thought"],"examples":[
            {"line":"Il appartient à cette école.","form":"école","focus":"school of thought",
            "translation":"He belongs to that school of thought."}]}]"""
        var response = rows
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/review/suggest", url)
            val term = checkNotNull(body).getJSONObject("context")
            assertEquals("l’école", term.getString("term"))
            assertEquals("school", term.getString("meaning"))
            response.toByteArray()
        })
        tools.edit(word, "my edit")
        val drafts = tools.suggestSenses(word, "school")
        assertEquals(listOf("school", "school of thought"), drafts.map { it.meaning })
        assertTrue(drafts.all { it.id == 0uL })
        assertEquals("my edit", tools.correction(word))
        assertTrue(runCatching { tools.suggestSenses(word, "school", onlyCurrent = true) }.isFailure)
        response = """[{"synonyms":["school","college"],"examples":[
            {"line":"Une école.","form":"école","focus":"school","translation":"A school."},
            {"line":"Cette école.","form":"école","focus":"college","translation":"This college."}]}]"""
        val group = tools.suggestSenses(word, "school").single()
        assertEquals("school, college", group.meaning)
        assertEquals(listOf("school", "college"), group.examples.map { it.focus })
        val full = response
        response = full.replace("\"focus\":\"college\"", "\"focus\":\"school\"")
        assertTrue(runCatching { tools.suggestSenses(word, "school") }.isFailure)
        response = school.replace("[\"the school\"]", "[\"the school\",\"the schoolhouse\"]")
        val single = tools.suggestSenses(word, "school").single()
        assertEquals("the school, the schoolhouse", single.meaning)
        assertEquals(1, single.examples.size)
        response = full.replace("college", "school")
        assertTrue(runCatching { tools.suggestSenses(word, "school") }.isFailure)
        response = rows.replace("\"focus\":\"school\"", "\"focus\":\"building\"")
        assertTrue(runCatching { tools.suggestSenses(word, "school") }.isFailure)
        response = rows.replace("\"form\":\"école\"", "\"form\":null")
        assertTrue(runCatching { tools.suggestSenses(word, "school") }.isFailure)
    }
}
