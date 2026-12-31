package uk.ccez.launcher

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WordSyncTest {
    @Test fun retryStopsAfterSuccessOrLeavingHome() = runBlocking {
        var calls = 0
        assertTrue(syncWhileVisible({ true }, { }) { ++calls == 2 })
        assertEquals(2, calls)
        var visible = true
        assertFalse(syncWhileVisible({ visible }, { visible = false }) { calls++; false })
        assertEquals(3, calls)
    }

    @Test fun offlineRetriesAreBounded() = runBlocking {
        val waits = mutableListOf<Long>()
        var calls = 0
        assertFalse(syncWhileVisible({ true }, { waits += it }) { calls++; false })
        assertEquals(listOf(2_000L, 8_000L), waits)
        assertEquals(3, calls)
    }
}
