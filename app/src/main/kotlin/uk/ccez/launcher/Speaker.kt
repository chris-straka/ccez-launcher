package uk.ccez.launcher

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.widget.Toast
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import uk.ccez.voice.MacVoice

/** The phone prepares during the Mac's head start. Both starts run on main,
 * so a late Mac reply cannot slip between the last check and the handoff. */
internal suspend fun startSpeech(
    mac: Deferred<Boolean>,
    phone: Deferred<Boolean>,
    playPhone: () -> Boolean,
    headStartMs: Long = 120,
): Boolean {
    if (withTimeoutOrNull(headStartMs) { mac.await() } == true) return true
    if (phone.await()) {
        currentCoroutineContext().ensureActive()
        if (mac.isCompleted && mac.await()) return true
        if (playPhone()) return true
    }
    // An absent or rejected phone voice must not cut off a usable Mac.
    return mac.await()
}

object Speaker {
    private val mac by lazy { MacVoice(App.instance) }
    private var tap: Job? = null
    @Volatile private var latest = 0L
    private var speaking: String? = null
    private val preparing = Mutex()
    @Volatile private var engine: TextToSpeech? = null
    private var selected: String? = null

    private fun unavailable() {
        Toast.makeText(App.instance, "Voice unavailable", Toast.LENGTH_SHORT).show()
    }

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = Unit
        @Deprecated("Used by older speech engines")
        override fun onError(utteranceId: String?) {
            App.instance.scope.launch(Dispatchers.Main) {
                if (utteranceId != null && utteranceId == speaking) {
                    speaking = null
                    resetPhone()
                    unavailable()
                }
            }
        }
    }

    private fun resetPhone() {
        val id = latest
        App.instance.scope.launch {
            preparing.withLock {
                if (id != latest) return@withLock
                runCatching { engine?.shutdown() }
                engine = null
                selected = null
            }
        }
    }

    private suspend fun open(ctx: Context): TextToSpeech? {
        val initialized = CompletableDeferred<Int>()
        val t = TextToSpeech(ctx.applicationContext) { initialized.complete(it) }
        try {
            if (withTimeoutOrNull(3_000) { initialized.await() } != TextToSpeech.SUCCESS) return null
            t.setOnUtteranceProgressListener(progress)
            t.setSpeechRate(1f)
            engine = t
            return t
        } finally {
            if (engine !== t) runCatching { t.shutdown() }
        }
    }

    /** Keep Binder calls to discover and load voices off the home thread.
     * Warming never speaks, synthesizes or sends the text being displayed. */
    private suspend fun prepare(ctx: Context, lang: String, id: Long): Boolean = preparing.withLock {
        if (id != latest) return@withLock false
        try {
            val t = engine ?: open(ctx) ?: return@withLock false
            if (selected == lang) return@withLock true
            selected = null
            val language = Locale.forLanguageTag(lang).language
            val candidates = t.voices.orEmpty()
                .filter { it.locale.language == language && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                .sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }.thenBy { it.latency })
            for (voice in candidates) {
                currentCoroutineContext().ensureActive()
                if (runCatching { t.setVoice(voice) }.getOrNull() == TextToSpeech.SUCCESS) {
                    selected = lang
                    return@withLock true
                }
            }
            false
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            false
        }
    }

    fun warm(ctx: Context, lang: String) {
        val app = ctx.applicationContext
        MacVoice.warm(app, lang)
        val id = latest
        if (tap?.isActive != true) App.instance.scope.launch { prepare(app, lang, id) }
    }

    fun say(ctx: Context, text: String, lang: String) {
        if (text.isBlank()) return
        val id = ++latest
        speaking = null
        tap?.cancel()
        mac.stop()
        runCatching { engine?.stop() }
        val app = ctx.applicationContext
        tap = App.instance.scope.launch(Dispatchers.Main.immediate) {
            val phone = async(Dispatchers.IO) { prepare(app, lang, id) }
            val remote = CompletableDeferred<Boolean>()
            mac.say(text, lang, canStart = { id == latest },
                started = { remote.complete(true) }, local = { remote.complete(false) },
                done = { ok -> if (!ok && id == latest && remote.isCompleted) unavailable() })
            val started = startSpeech(remote, phone, playPhone = {
                val ok = runCatching {
                    engine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id.toString()) == TextToSpeech.SUCCESS
                }.getOrDefault(false)
                if (ok) {
                    speaking = id.toString()
                    mac.stop()
                } else resetPhone()
                ok
            })
            if (!started) unavailable()
        }
    }
}
