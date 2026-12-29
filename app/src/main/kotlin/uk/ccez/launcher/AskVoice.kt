// Adapted from ccez-keys (MIT). See assets/licenses/keys-dictation.txt.
package uk.ccez.launcher

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.ln1p
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uk.ccez.whisper.IWhisper

internal data class VoiceState(
    val listening: Boolean = true,
    val heard: String = "",
    val levels: List<Float> = emptyList(),
    val problem: String? = null,
) {
    fun preview(words: String) =
        if (!listening || problem != null || words.isBlank()) this else copy(heard = words.trim())

    // Sample at capture time, even when two buffers have the same volume.
    // Log compression is display-only. Never change the audio sent to Whisper.
    fun sample(level: Float): VoiceState {
        if (!listening || problem != null || !level.isFinite()) return this
        val height = ln1p(99f * level.coerceIn(0f, 1f)) / ln1p(99f)
        return copy(levels = levels.takeLast(METER_BARS - 1) + height)
    }

    companion object { const val METER_BARS = 21 }
}

internal interface AskMic {
    fun allowed(): Boolean
    fun start()
    fun stopListening()
    fun close()
}

/** Both speech paths run locally. Only a nonempty final transcript may be submitted. */
internal class AskVoice(
    private val ctx: Context,
    private val onState: (VoiceState?) -> Unit,
    private val onText: (String) -> Unit,
) : AskMic {
    private val app = App.instance
    private var recognizer: SpeechRecognizer? = null
    private var pending: kotlinx.coroutines.Job? = null
    private var stopping = false
    private var state: VoiceState? = null
    private class Capture(val mic: AudioRecord, val lang: String) {
        val audio = WhisperAudio()
    }
    @Volatile private var recording: Capture? = null

    override fun allowed() = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun set(s: VoiceState?) {
        state = s
        onState(s)
    }

    override fun start() {
        val locale = Locale.getDefault()
        val lang = locale.language
        stop()
        if (!allowed()) { set(VoiceState(listening = false, problem = "mic")); return }
        val r = runCatching {
            if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx))
                SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else null
        }.getOrNull() ?: return record(lang)
        recognizer = r
        stopping = false
        val request = intent(locale.toLanguageTag())
        set(VoiceState())
        r.setRecognitionListener(object : RecognitionListener {
            private var speechStarted = false

            override fun onPartialResults(b: Bundle?) {
                if (recognizer !== r) return
                val words = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() } ?: return
                speechStarted = true
                state?.let { set(it.preview(words)) }
            }
            override fun onResults(b: Bundle?) {
                if (recognizer !== r) return
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                val text = t.trim()
                if (text.isEmpty()) return problem("none")
                onText(text)
                finish()
            }
            override fun onError(error: Int) {
                if (recognizer !== r) return
                when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_SERVER,
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        // Android owns its audio. Never reopen the mic after Stop or a lost utterance.
                        if (stopping || speechStarted) problem("error") else record(lang)
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> problem("mic")
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> problem("none")
                    else -> problem("error")
                }
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() { speechStarted = true }
            override fun onRmsChanged(rms: Float) {
                if (recognizer === r && !stopping) state?.let { set(it.sample(rms / 10f)) }
            }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (recognizer !== r) return
                stopping = true
                state?.let { set(it.copy(listening = false)) }
            }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        pending = app.scope.launch(Dispatchers.Main) {
            // Some services cannot enumerate their models. Try live speech in that case.
            val installed = if (Build.VERSION.SDK_INT >= 33) installedLanguages(r, request) else null
            if (recognizer !== r) return@launch
            if (installed != null) {
                val tags = installed.map { it.replace('_', '-') }
                val tag = tags.firstOrNull { it.equals(locale.toLanguageTag(), true) }
                    ?: tags.firstOrNull { it.substringBefore('-').equals(lang, true) }
                    ?: return@launch record(lang)
                request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            }
            try { r.startListening(request) } catch (_: RuntimeException) { record(lang) }
        }
    }

    @androidx.annotation.RequiresApi(33)
    private suspend fun installedLanguages(r: SpeechRecognizer, request: Intent): List<String>? =
        kotlinx.coroutines.withTimeoutOrNull(1200) {
            kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                try {
                    r.checkRecognitionSupport(request, ctx.mainExecutor, object : RecognitionSupportCallback {
                        override fun onSupportResult(support: RecognitionSupport) {
                            if (cont.isActive) cont.resume(support.installedOnDeviceLanguages)
                        }
                        override fun onError(error: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                    })
                } catch (_: RuntimeException) { if (cont.isActive) cont.resume(null) }
            }
        }

    private fun intent(lang: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    private fun record(lang: String) {
        stop()
        val target = Intent("uk.ccez.whisper.HEAR").setPackage("uk.ccez.whisper")
        if (ctx.packageManager.resolveService(target, 0) == null) return problem("whisper")
        set(VoiceState())
        if (!allowed()) return problem("mic")
        val rate = 16000
        val mic = try {
            val size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(rate)
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        } catch (_: SecurityException) {
            return problem("mic")
        } catch (_: IllegalArgumentException) {
            return problem("error")
        }
        val capture = Capture(mic, lang)
        recording = capture
        val started = runCatching {
            mic.startRecording()
            mic.recordingState == AudioRecord.RECORDSTATE_RECORDING
        }.getOrDefault(false)
        if (!started) return problem("error")
        pending = app.scope.launch {
            val text = runCatching { whisper(capture) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (text == null) problem("whisper")
                else if (text.isBlank()) problem("none")
                else {
                    onText(text)
                    finish()
                }
            }
        }
        app.scope.launch {
            val buf = ByteArray(3200)
            while (recording === capture) {
                val n = runCatching { mic.read(buf, 0, buf.size) }.getOrDefault(-1)
                if (recording !== capture) return@launch
                val done = n <= 0 || capture.audio.append(buf, n)
                if (!done) {
                    val peak = loudest(buf, n)
                    withContext(Dispatchers.Main) {
                        if (recording === capture) state?.let { set(it.sample(peak / 8000f)) }
                    }
                }
                if (done) {
                    withContext(Dispatchers.Main) {
                        if (recording === capture) {
                            if (n <= 0) problem("error") else submit(capture)
                        }
                    }
                    return@launch
                }
            }
        }
    }

    private fun stopMic() {
        val capture = recording ?: return
        recording = null
        runCatching { capture.mic.stop() }
        capture.mic.release()
    }

    private fun submit(capture: Capture) {
        stopMic()
        if (!capture.audio.finish()) return problem("none")
        val current = state ?: return
        set(current.copy(listening = false))
    }

    /** The loudest 16-bit sample. */
    private fun loudest(pcm: ByteArray, length: Int): Int {
        var max = 0
        var i = 0
        while (i + 1 < length) {
            val v = kotlin.math.abs(((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xff)).toShort().toInt())
            if (v > max) max = v
            i += 2
        }
        return max
    }

    private suspend fun whisper(capture: Capture): String? {
        val (service, conn) = kotlinx.coroutines.withTimeoutOrNull(10_000) { bind() } ?: return null
        return try {
            if (service == null) return null
            capture.audio.transcribe({ pcm -> hear(service, pcm, capture.lang) }) { words ->
                withContext(Dispatchers.Main) {
                    if (recording === capture) state?.let { set(it.preview(words)) }
                }
            }
        } finally {
            conn?.let { runCatching { ctx.unbindService(it) } }
        }
    }

    private fun hear(service: IWhisper, pcm: ByteArray, lang: String): String? {
        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return null
        return try {
            app.scope.launch(Dispatchers.IO) {
                // Whisper may close its end early (an error): never a crash here.
                runCatching { ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { it.write(pcm) } }
            }
            val json = service.hear(pipe[0], lang) ?: return null
            val segs = JSONObject(json).getJSONArray("segments")
            (0 until segs.length()).joinToString(" ") { segs.getJSONObject(it).getString("text").trim() }.trim()
        } catch (e: Exception) {
            null
        } finally {
            runCatching { pipe[0].close() }
        }
    }

    /** The service and its connection (to unbind); a null service when it isn't installed. */
    private suspend fun bind(): Pair<IWhisper?, ServiceConnection?> = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (cont.isActive) cont.resumeWith(Result.success(IWhisper.Stub.asInterface(binder) to this))
            }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val ok = runCatching {
            ctx.bindService(Intent("uk.ccez.whisper.HEAR").setPackage("uk.ccez.whisper"), conn, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!ok) {
            runCatching { ctx.unbindService(conn) }
            if (cont.isActive) cont.resumeWith(Result.success(null to null))
        }
        cont.invokeOnCancellation { runCatching { ctx.unbindService(conn) } }
    }

    override fun stopListening() {
        recording?.let { submit(it); return }
        // A support check can still be pending when the user taps Stop.
        if (pending?.isActive == true) return finish()
        stopping = true
        state?.let { set(it.copy(listening = false)) }
        try { recognizer?.stopListening() ?: finish() } catch (_: RuntimeException) { problem("error") }
    }

    private fun stop() {
        pending?.cancel()
        pending = null
        val r = recognizer
        recognizer = null
        r?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        stopMic()
    }

    private fun problem(reason: String) {
        stop()
        set(VoiceState(listening = false, problem = reason))
    }

    private fun finish() {
        stop()
        set(null)
    }

    override fun close() = finish()
}
