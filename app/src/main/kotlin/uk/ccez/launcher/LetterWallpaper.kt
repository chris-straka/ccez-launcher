package uk.ccez.launcher

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import android.widget.Toast
import androidx.core.content.ContextCompat

/** The system picker controls which screens change. No accessibility or unlock access. */
internal fun chooseLetterWallpaper(context: Context) {
    val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, LetterWallpaper::class.java))
    for (action in listOf(preview, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER), Intent(Intent.ACTION_SET_WALLPAPER))) {
        if (runCatching { context.startActivity(action) }.isSuccess) return
    }
    Toast.makeText(context, "Wallpaper picker unavailable", Toast.LENGTH_SHORT).show()
}

/** A redraw, an incoming notification, or waking twice while still locked is one turn. */
internal class LockCycle(turn: Long = -1, ready: Boolean = true) {
    var turn = turn
        private set
    var ready = ready
        private set

    private var selected: LockLetter? = null

    fun unlocked() { ready = true }

    fun locked(decks: LockDecks = LockDecks()): LockLetter {
        if (ready || turn < 0) {
            turn = if (turn < 0 || turn == Long.MAX_VALUE) 0 else turn + 1
            ready = false
            selected = null
        }
        // A sync can add or remove words while the same lock is still up.
        return selected ?: decks.at(turn).also { selected = it }
    }
}

/** Only draws on callbacks. Android owns the clock, notifications and fingerprint reader. */
class LetterWallpaper : WallpaperService() {
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java)!! }
    private val power by lazy { getSystemService(PowerManager::class.java)!! }
    private val prefs by lazy { getSharedPreferences("letter-wallpaper", MODE_PRIVATE) }
    private val cycle by lazy {
        LockCycle(prefs.getLong("turn", -1L), prefs.getBoolean("ready", true) || !keyguard.isKeyguardLocked)
    }
    private val active = mutableSetOf<LetterEngine>()

    private var watch: kotlinx.coroutines.Job? = null
    private var decks: LockDecks? = null

    private fun startWatching() {
        if (watch != null) return
        watch = LockVocabulary.watch { updated ->
            val first = decks == null
            decks = updated
            if (first) active.forEach { it.onDecksReady() }
        }
    }

    override fun onCreateEngine(): Engine = LetterEngine()

    private fun unlocked() {
        if (!cycle.ready) {
            lockPronunciation.unlocked(SystemClock.elapsedRealtime())
            cycle.unlocked()
            WordSync.maybe(App.instance)
            prefs.edit().putBoolean("ready", true).apply()
        }
    }

    private fun locked(): LockLetter? {
        val available = decks ?: return null
        val last = cycle.turn
        val example = cycle.locked(available)
        if (cycle.turn != last) prefs.edit().putLong("turn", cycle.turn).putBoolean("ready", false).apply()
        return example
    }

    private inner class LetterEngine : Engine() {
        private val wordBrush = WordBrush()
        private var targetsLock = false
        private var listening = false
        // A lock-only wallpaper can disappear before the unlock broadcast arrives.
        // Check once after the transition too. Going to sleep or pulling down the
        // shade with the keyguard still up must leave the same example in place.
        private val handler = Handler(mainLooper)
        private val checkUnlock = Runnable {
            if (listening && power.isInteractive && !keyguard.isKeyguardLocked) unlocked()
        }
        private val changes = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!listening) return
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    lockPronunciation.clear()
                } else if (intent.action == Intent.ACTION_USER_PRESENT) {
                    unlocked()
                    if (isVisible) render(clear = true)
                } else if (isVisible) render()
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setOffsetNotificationsEnabled(false)
            setTouchEventsEnabled(false)
            target(if (Build.VERSION.SDK_INT >= 34) wallpaperFlags else 0)
        }

        // On older devices both screens share a single engine. A zero flag means
        // the destination isn't known yet. Check the actual keyguard in either case.
        private fun target(flags: Int) {
            targetsLock = flags == 0 || flags and WallpaperManager.FLAG_LOCK != 0
            if (isPreview || targetsLock == listening) return
            if (targetsLock) {
                active.add(this)
                val filter = IntentFilter(Intent.ACTION_USER_PRESENT).apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                }
                ContextCompat.registerReceiver(this@LetterWallpaper, changes, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
                listening = true
                startWatching()
            } else detach()
        }

        private fun detach() {
            if (!listening) return
            listening = false
            handler.removeCallbacks(checkUnlock)
            unregisterReceiver(changes)
            active.remove(this)
            if (active.isEmpty()) {
                watch?.cancel()
                watch = null
                decks = null
                lockPronunciation.clear()
                LockVocabulary.detached()
            }
        }

        fun onDecksReady() {
            if (isVisible) render()
        }

        override fun onWallpaperFlagsChanged(which: Int) {
            target(which)
            render()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            if (visible) {
                render()
            } else if (listening && power.isInteractive) {
                handler.removeCallbacks(checkUnlock)
                if (keyguard.isKeyguardLocked) handler.postDelayed(checkUnlock, 500)
                else unlocked()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = render()
        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) = render()

        override fun onComputeColors(): WallpaperColors = WallpaperColors(Color.valueOf(Color.BLACK), null, null)

        private fun render(clear: Boolean = false) {
            val holder = surfaceHolder
            if (!holder.surface.isValid) return
            val canvas = holder.lockCanvas() ?: return
            try {
                canvas.drawColor(Color.BLACK)
                val example = when {
                    isPreview -> LetterExamples.at(0)
                    clear || !targetsLock || !isVisible || !power.isInteractive -> return
                    !keyguard.isKeyguardLocked -> {
                        unlocked()
                        return
                    }
                    else -> locked() ?: return
                }
                LetterArt.draw(canvas, example, wordBrush)
                if (!isPreview) lockPronunciation.shown(example)
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
        }

        override fun onDestroy() {
            detach()
            super.onDestroy()
        }
    }
}
