package uk.ccez.launcher

import java.io.ByteArrayOutputStream
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** One 16 kHz, mono, 16-bit recording. The mic never waits for a preview decode. */
internal class WhisperAudio {
    private companion object {
        const val SECOND = 16_000 * 2
        const val WINDOW = 4 * SECOND
    }

    private val pcm = object : ByteArrayOutputStream() {
        fun recent() = buf.copyOfRange((count - WINDOW).coerceAtLeast(0), count)
    }
    private val pause = SpeechPause()
    private val previews = Channel<ByteArray>(Channel.RENDEZVOUS)
    private var nextPreview = 0
    @Volatile private var finished = false

    /** True at the end of the utterance or the recording limit. */
    @Synchronized fun append(bytes: ByteArray, length: Int): Boolean {
        if (finished) return true
        pcm.write(bytes, 0, length)
        if (pause.ended(bytes, length) || pcm.size() >= 60 * SECOND) return true
        if (pause.heard && nextPreview == 0) nextPreview = pcm.size() + SECOND * 7 / 10
        if (pause.speaking && pcm.size() >= nextPreview) {
            // Whisper handles one request at a time. Skip this window if it's busy.
            previews.trySend(pcm.recent())
            nextPreview = pcm.size() + SECOND
        }
        return false
    }

    @Synchronized fun finish(): Boolean {
        finished = true
        previews.close()
        return pause.heard
    }

    /** Closing the preview stream requests a fresh pass over the entire recording. */
    suspend fun transcribe(decode: (ByteArray) -> String?, preview: suspend (String) -> Unit): String? {
        for (window in previews) {
            if (finished) break
            val words = decode(window)
            if (!finished && !words.isNullOrBlank()) preview(words)
        }
        currentCoroutineContext().ensureActive()
        val full = synchronized(this) { if (pause.heard) pcm.toByteArray() else null }
        return full?.let(decode)
    }
}
