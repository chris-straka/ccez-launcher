package uk.ccez.launcher

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.HomeExample
import uk.ccez.keys.core.ScreenWord
import uk.ccez.keys.core.WordStatus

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

    @Test fun wordsResolvesTheExactOccurrenceAndOwnsTheStatusChange() {
        val line = "🎯 Je me sens perdu sans le sens de ce mot."
        val verb = SentenceSelection("fr", "sens", line, line.indexOf("sens"), "I feel lost without the meaning of this word.")
        val noun = verb.copy(start = line.lastIndexOf("sens"))
        val requests = mutableListOf<JSONObject>()
        var pulls = 0
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            check(url == "https://words.invalid/review/selection")
            val data = requireNotNull(body)
            requests += data
            val first = data.getInt("start") == verb.start
            JSONObject().put("word", if (first) "se sentir" else "sens")
                .put("meaning", if (first) "feel" else "meaning")
                .put("status", data.optString("status", if (first) "new" else "known")).toString().toByteArray()
        }, senseEngine = { error("No local dictionary or save") }, selectionSaved = { pulls++ })
        val shown = requireNotNull(tools.preview(verb).reading)
        assertEquals(SentenceReading("se sentir", "feel", WordStatus.NEW), shown)
        assertEquals(SentenceReading("sens", "meaning", WordStatus.KNOWN), tools.preview(noun).reading)
        assertEquals(0, pulls)
        assertEquals(SentenceReading("se sentir", "feel", WordStatus.LEARNING), tools.saveSelection(verb, WordStatus.LEARNING, shown).reading)
        assertEquals(SentenceReading("se sentir", "feel", WordStatus.KNOWN), tools.saveSelection(verb, WordStatus.KNOWN, shown).reading)
        assertEquals(2, pulls)
        assertEquals(listOf(verb.start, noun.start, verb.start, verb.start), requests.map { it.getInt("start") })
        assertEquals(listOf("", "", "learning", "known"), requests.map { it.optString("status") })
        requests.forEach { request ->
            assertEquals(if (request.has("status")) 8 else 5, request.length())
            if (request.has("status")) {
                assertEquals("se sentir", request.getString("expectedWord"))
                assertEquals("feel", request.getString("expectedMeaning"))
            }
            assertEquals("fr", request.getString("lang"))
            assertEquals("sens", request.getString("term"))
            assertEquals(line, request.getString("sentence"))
            assertEquals(verb.translation, request.getString("translation"))
        }
    }

    @Test fun uncertainOrUnconfirmedSelectionsNeverPretendToBeSaved() {
        val tap = SentenceSelection("fr", "porte", "Elle porte un sac.", 5, "")
        var calls = 0
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { _, _ ->
            when (++calls) {
                1 -> throw ReviewHttpError(503)
                2 -> """{"word":"porter","meaning":"carries","status":"known"}"""
                3 -> """{"word":"porter","meaning":null,"status":"learning"}"""
                4 -> """{"word":"","meaning":"carries","status":"learning"}"""
                else -> """{"word":"porter","meaning":"carries"}"""
            }.toByteArray()
        }, selectionSaved = { error("No successful save") })
        val shown = SentenceReading("porter", "carries", WordStatus.NEW)
        assertNull(tools.saveSelection(tap.copy(start = 0), WordStatus.LEARNING, shown).reading)
        assertNull(tools.saveSelection(tap, WordStatus.NEW, shown).reading)
        assertEquals(0, calls)
        repeat(5) { assertNull(tools.saveSelection(tap, WordStatus.LEARNING, shown).reading) }
        assertEquals(5, calls)
        assertNull(ReviewTools(root, root, "").saveSelection(tap, WordStatus.KNOWN, shown).reading)
    }

    @Test fun offlineHelpIsOnlyForUnavailablePreviews() {
        val tap = SentenceSelection("fr", "porte", "Elle porte un sac.", 5, "")
        fun response(code: Int) = ReviewTools(root, root, "https://words.invalid",
            fetch = { _, _ -> throw ReviewHttpError(code) }).preview(tap)
        assertTrue(response(503).offline)
        assertTrue(response(408).offline)
        assertTrue(response(429).offline)
        assertFalse(response(401).offline)
        assertFalse(response(403).offline)
        assertFalse(response(409).offline)
        assertTrue(ReviewTools(root, root, "").preview(tap).offline)
        assertFalse(response(422).offline)
        assertFalse(response(400).offline)
        assertNull(response(503).reading)
    }

    @Test fun changedMeaningOnlyRefreshesThePreview() {
        val tap = SentenceSelection("fr", "porte", "Elle porte un sac.", 5, "")
        val requests = mutableListOf<JSONObject>()
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { _, body ->
            requests += requireNotNull(body)
            if (requests.size == 1) throw ReviewHttpError(409)
            """{"word":"porter","meaning":"carries","status":"new"}""".toByteArray()
        }, selectionSaved = { error("No successful save") })
        val result = tools.saveSelection(tap, WordStatus.KNOWN, SentenceReading("porte", "door", WordStatus.NEW))
        assertTrue(result.changed)
        assertEquals("carries", result.reading?.meaning)
        assertEquals(listOf("known", ""), requests.map { it.optString("status") })
        assertEquals("door", requests.first().getString("expectedMeaning"))
        assertFalse(requests.last().has("expectedMeaning"))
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
            assertEquals("deepseek-flash", body.getString("model"))
            """{"choices":[{"message":{"content":${JSONObject.quote(school)}}}]}""".toByteArray()
        }, ai = { error("Unexpected direct fallback") })
        val other = word.copy(lang = "de", word = "Schule", shown = "die Schule")
        assertEquals("the school", tools.suggestSenses(other, other.meaning).single().meaning)
    }

    private class DirectCall(url: String, val code: Int = 200) : HttpURLConnection(URL(url)) {
        val sent = ByteArrayOutputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getOutputStream() = sent
        override fun getResponseCode() = code
        override fun getInputStream() = """{"choices":[{"message":{"content":"ok"}}]}""".byteInputStream()
    }

    @Test fun directSuggestionsUseTheApprovedModelAndSupportOlderKeys() {
        for (configured in listOf("new-flash", null, "   ")) {
            val response = mapOf("status" to "ok", "key" to "fixture", "model" to configured)
            val body = JSONObject().put("model", "deepseek-flash").put("reasoning_effort", "high")
            val call = DirectCall("https://api.deepseek.com/chat/completions")
            assertEquals("ok", directSuggestion(body, response::get) { url ->
                assertEquals(call.url.toString(), url)
                call
            })
            assertFalse(call.instanceFollowRedirects)
            assertEquals("Bearer fixture", call.getRequestProperty("Authorization"))
            val sent = JSONObject(call.sent.toString("UTF-8"))
            assertEquals(configured?.takeIf { it.isNotBlank() } ?: "deepseek-flash", sent.getString("model"))
            assertEquals("high", sent.getString("reasoning_effort"))
            assertFalse(sent.toString().contains("fixture"))
            assertEquals("deepseek-flash", body.getString("model"))
        }
    }

    @Test fun directSuggestionsRequireApprovalAndRejectOtherDestinationsAndRedirects() {
        for (status in listOf("denied", "approve", "none", "ok")) {
            val fields = mapOf("status" to status, "key" to if (status == "ok") "" else "fixture")
            assertNull(directSuggestion(JSONObject(), fields::get) { error("Unexpected connection") })
        }
        val approved = mapOf("status" to "ok", "key" to "fixture")
        for (url in listOf("http://api.deepseek.com/chat/completions",
                "https://api.deepseek.com.invalid/chat/completions", "https://api.deepseek.com/other")) {
            val call = DirectCall(url)
            assertThrows(IOException::class.java) { directSuggestion(JSONObject(), approved::get) { call } }
            assertNull(call.getRequestProperty("Authorization"))
            assertEquals(0, call.sent.size())
        }
        val redirect = DirectCall("https://api.deepseek.com/chat/completions", 307)
        val error = assertThrows(ReviewHttpError::class.java) { directSuggestion(JSONObject(), approved::get) { redirect } }
        assertEquals(307, error.code)
        assertFalse(redirect.instanceFollowRedirects)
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
