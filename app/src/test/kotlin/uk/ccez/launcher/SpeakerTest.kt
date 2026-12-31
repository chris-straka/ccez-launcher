package uk.ccez.launcher

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SpeakerTest {
    @Test fun fastMacDoesNotWaitForAnInitializingPhone() = runBlocking {
        assertTrue(startSpeech(CompletableDeferred(true), CompletableDeferred(), { error("double start") }))
    }

    @Test fun phoneCanStartWhileTheMacIsStillPending() = runBlocking {
        val remote = CompletableDeferred<Boolean>()
        var starts = 0
        assertTrue(startSpeech(remote, CompletableDeferred(true), { starts++; true }, 0))
        remote.complete(true)
        assertEquals(1, starts)
    }

    @Test fun slowPhoneChecksWhetherTheMacHasAlreadyStarted() = runBlocking {
        val remote = CompletableDeferred<Boolean>()
        val phone = CompletableDeferred<Boolean>()
        val waiting = launch(start = CoroutineStart.UNDISPATCHED) {
            assertTrue(startSpeech(remote, phone, { error("double start") }, 0))
        }
        remote.complete(true)
        phone.complete(true)
        waiting.join()
    }

    @Test fun anOldTapCannotPlayAfterTheEngineBinds() = runBlocking {
        val phone = CompletableDeferred<Boolean>()
        val old = launch(start = CoroutineStart.UNDISPATCHED) {
            startSpeech(CompletableDeferred(false), phone, { error("old tap") })
        }
        old.cancelAndJoin()
        phone.complete(true)
        assertTrue(startSpeech(CompletableDeferred(false), phone, { true }))
    }

    @Test fun aRejectedPhoneRequestCanStillUseTheMac() = runBlocking {
        val remote = CompletableDeferred<Boolean>()
        assertTrue(startSpeech(remote, CompletableDeferred(true), { remote.complete(true); false }, 0))
        assertFalse(startSpeech(CompletableDeferred(false), CompletableDeferred(false), { error("no voice") }))
        assertFalse(startSpeech(CompletableDeferred(false), CompletableDeferred(true), { false }))
    }
}
