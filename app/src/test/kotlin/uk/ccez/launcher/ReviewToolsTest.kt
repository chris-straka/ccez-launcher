package uk.ccez.launcher

import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.ScreenWord

class ReviewToolsTest {
    private val root = Files.createTempDirectory("word-card").toFile()
    private val word = ScreenWord("fr", "école", "l’école", "school", emptyList())
    private val data = """{"words":[
        {"word":"école","lang":"de","picture":4},
        {"word":"E\u0301cole","lang":"fr","picture":8,"making":true,
         "note":{"line":"Son école est grande.","form":"école","translation":"Her school is big.","hook":null}}]}"""
    @After fun clean() { root.deleteRecursively() }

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
        assertEquals("école", hint.form)
        assertEquals("Her school is big.", hint.translation)
        assertEquals("", hint.hook)
        assertEquals(hint, ReviewTools(root, root, "https://words.invalid").cached(word))
        assertNull(ReviewTools(root, root, "https://other.invalid").cached(word))
        assertEquals(ReviewHint(), tools.cached(word.copy(lang = "es")))
    }

    @Test fun onlyMakePostsTheSavedHeadwordAndChosenTranslationAndRecognizesTheDailyLimit() {
        var posts = 0
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertEquals("https://words.invalid/stuck/ask", url)
            posts++
            val request = checkNotNull(body)
            assertEquals("école", request.getString("word"))
            assertEquals("fr", request.getString("lang"))
            assertEquals("en", request.getString("target"))
            assertEquals("my school", request.getString("meaning"))
            assertEquals("", request.getString("line"))
            """{"tomorrow":true}""".toByteArray()
        })
        assertTrue(tools.make(word, "my school"))
        assertEquals(1, posts)
        assertTrue(runCatching { tools.make(word.copy(lang = "en"), "") }.isFailure)
        assertEquals(1, posts)
    }

    @Test fun suggestionFallsBackToTheDisplayedTermWithoutSendingTheUsersEdit() {
        val tools = ReviewTools(root, root, "https://words.invalid", fetch = { url, body ->
            assertTrue(url.endsWith("/translate"))
            assertEquals(word.shown, body?.getString("text"))
            assertEquals("fr", body?.getString("from"))
            assertEquals("en", body?.getString("to"))
            JSONObject().put("text", "the school").toString().toByteArray()
        }, ai = { null })
        tools.edit(word, "campus")
        assertEquals("the school", tools.suggest(word))
        assertEquals("campus", tools.correction(word))
    }
}
