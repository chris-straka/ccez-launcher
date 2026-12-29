package uk.ccez.launcher

import android.app.Activity
import android.app.KeyguardManager
import android.os.Bundle
import android.os.SystemClock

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
            val spoken = lockPronunciation.take(SystemClock.elapsedRealtime()) ?: return
            Speaker.say(applicationContext, spoken.text, spoken.lang)
        } finally {
            finish()
        }
    }
}

internal data class SpokenWord(val text: String, val lang: String)

/** Wallpaper callbacks and the shortcut run on the main thread. Keep only
 * the word actually drawn, in memory, through the unlock transition. */
internal class LockPronunciation {
    private var pending: SpokenWord? = null
    private var unlockedAt: Long? = null

    fun shown(letter: LockLetter) {
        val text = if (letter.lang == "ja") letter.reading.ifBlank { letter.word } else letter.word
        pending = SpokenWord(text, letter.lang)
        unlockedAt = null
    }

    fun unlocked(now: Long) {
        if (unlockedAt == null) unlockedAt = now
    }

    fun clear() { pending = null }

    fun take(now: Long): SpokenWord? {
        val word = pending
        pending = null
        // The shortcut may arrive before ACTION_USER_PRESENT. The activity
        // checks Android's lock state independently in either callback order.
        val since = unlockedAt ?: now
        return word?.takeIf { now - since in 0..15_000L }
    }
}

internal val lockPronunciation = LockPronunciation()
