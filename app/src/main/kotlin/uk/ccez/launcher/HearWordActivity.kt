package uk.ccez.launcher

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Samsung's lock-screen editor can place a launchable activity in a corner.
 * Android authenticates the swipe. No screen over the keyguard, no extra
 * biometric prompt, and no intent data gets read aloud.
 */
class HearWordActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            if (savedInstanceState != null || getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) return
            val spoken = lastLockWord.take(SystemClock.elapsedRealtime()) ?: return
            Speaker.say(applicationContext, spoken.text, spoken.lang)
        } finally {
            finish()
        }
    }
}

internal data class SpokenWord(val text: String, val lang: String)

internal fun LockLetter.spoken() = SpokenWord(if (lang == "ja") reading.ifBlank { word } else word, lang)

/** Only a real unlock publishes a word to Ask. The optional speaker
 * shortcut consumes its own one-shot request independently. */
internal class LastLockWord {
    private var pending: LockLetter? = null
    private var unlockedAt: Long? = null
    private var played = false
    var recent by mutableStateOf<UnlockedWord?>(null)
        private set

    fun shown(letter: LockLetter) {
        recent = null
        pending = letter
        played = false
        unlockedAt = null
    }

    fun unlocked(now: Long) {
        if (unlockedAt != null) return
        unlockedAt = now
        recent = pending?.let(::UnlockedWord)
    }

    fun clear() {
        pending = null
        recent = null
    }

    fun take(now: Long): SpokenWord? {
        if (played) return null
        played = true
        // The shortcut may arrive before ACTION_USER_PRESENT. The activity
        // checks Android's lock state independently in either callback order.
        val since = unlockedAt ?: now
        return pending?.takeIf { now - since in 0..15_000L }?.spoken()
    }
}

internal val lastLockWord = LastLockWord()
