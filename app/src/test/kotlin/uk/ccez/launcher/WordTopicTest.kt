package uk.ccez.launcher

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import uk.ccez.keys.core.Ruby
import uk.ccez.keys.core.ScreenWord

class WordTopicTest {
    @Test fun theFirstQuestionCarriesTheVisibleReadingAndMeaningThroughFollowUps() {
        val term = ScreenWord("ja", "治療", "治療", "therapy", emptyList())
        val topic = WordTopic(term, listOf(Ruby("治", "ち"), Ruby("療", "りょう")), "treatment", ReviewHint())
        val first = AskTurn(true, "Is this translation right?")
        val more = AskTurn(true, "How about special treatment?")
        val messages = JSONArray(AskThread.messages(listOf(first, AskTurn(false, "Medical treatment."), more), topic.context))
        assertEquals(3, messages.length())
        val question = messages.getJSONObject(0).getString("content")
        assertTrue(question.contains("Japanese"))
        assertTrue(question.contains("治療 (ちりょう)"))
        assertTrue(question.contains("treatment"))
        assertFalse(question.contains("therapy"))
        assertTrue(question.endsWith(first.text))
        assertEquals(more.text, messages.getJSONObject(2).getString("content"))
        assertEquals(first.text, JSONArray(AskThread.messages(listOf(first))).getJSONObject(0).getString("content"))
    }

    @Test fun noTranslationOrReadingIsRequired() {
        val topic = WordTopic(ScreenWord("fr", "lune", "la lune", "", emptyList()), emptyList(), "", ReviewHint())
        assertEquals("la lune", topic.heading)
        assertTrue(topic.reading.isEmpty())
        assertTrue(topic.context.contains("French"))
        assertFalse(topic.context.contains("meaning"))
    }
}
