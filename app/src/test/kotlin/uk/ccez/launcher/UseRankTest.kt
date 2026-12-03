package uk.ccez.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class UseRankTest {
    private val now = 1_800_000_000_000L
    private val hour = 3600_000L
    private val day = UseRank.DAY_MS
    private val az = listOf("atlas", "bento", "cello", "dune", "ember", "flute")

    private fun rank(opens: Map<String, List<Long>>) = UseRank.ordered(az, opens, now) { it }

    @Test fun neverUsedKeepsAToZ() {
        assertEquals(az, rank(emptyMap()))
        assertEquals(listOf("dune", "atlas", "bento", "cello", "ember", "flute"), rank(mapOf("dune" to listOf(now - hour))))
    }

    @Test fun usedLatelyBeatsUsedLongAgo() {
        val order = rank(
            mapOf(
                "atlas" to listOf(now - 10 * day),
                "cello" to listOf(now - 2 * day),
                "flute" to listOf(now - 5 * 60_000L),
            ),
        )
        assertEquals(listOf("flute", "cello", "atlas", "bento", "dune", "ember"), order)
    }

    @Test fun usedEveryDayBeatsOnceToday() {
        val daily = (0 until 7).map { now - it * day - 3 * hour }
        val order = rank(mapOf("bento" to daily, "ember" to listOf(now - hour)))
        assertEquals(listOf("bento", "ember"), order.take(2))
    }

    @Test fun oneVisitCountsOnce() {
        val opens = HashMap<String, MutableList<Long>>()
        UseRank.add(opens, "atlas", now)
        UseRank.add(opens, "atlas", now + 30_000L)
        UseRank.add(opens, "atlas", now + 2 * 60_000L)
        assertEquals(listOf(now, now + 2 * 60_000L), opens["atlas"])
    }

    @Test fun oldTimesGo() {
        val opens = hashMapOf(
            "atlas" to mutableListOf(now - 20 * day, now - day),
            "bento" to mutableListOf(now - 15 * day),
        )
        UseRank.prune(opens, now)
        assertEquals(mapOf("atlas" to listOf(now - day)), opens)
    }
}
