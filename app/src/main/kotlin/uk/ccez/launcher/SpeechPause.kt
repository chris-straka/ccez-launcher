// Adapted from ccez-keys (MIT). See assets/licenses/keys-dictation.txt.
package uk.ccez.launcher

/**
 * A tap ends after a pause. Count 20 ms frames of 16 kHz mono PCM so that
 * scheduling delays never count as silence. Require several voiced frames
 * in a short window to ignore a tap, and give quiet syllables time to finish.
 */
internal class SpeechPause {
    private companion object {
        const val SAMPLES_PER_FRAME = 320
        const val NORMAL_RMS = 320L
        const val SOFT_RMS = 60L
        const val WINDOW = 15
        const val PAUSE_FRAMES = 1100 / 20
        const val TIMEOUT_FRAMES = 7000 / 20
    }

    private var samples = 0
    private var energy = 0L
    private var frames = 0
    private var recent = 0
    private val energies = LongArray(WINDOW)
    private var quiet = 0
    var heard = false
        private set
    val speaking get() = heard && quiet < 10

    fun ended(pcm: ByteArray, length: Int): Boolean {
        for (i in 0 until length - 1 step 2) {
            val sample = (pcm[i].toInt() and 255) or (pcm[i + 1].toInt() shl 8)
            energy += sample * sample
            if (++samples < SAMPLES_PER_FRAME) continue
            // Five frames in 300 ms. Below normal volume also require a
            // change in loudness, so a quiet steady hum won't start a send.
            val loud = energy >= NORMAL_RMS * NORMAL_RMS * SAMPLES_PER_FRAME
            val soft = energy >= SOFT_RMS * SOFT_RMS * SAMPLES_PER_FRAME
            energies[frames % WINDOW] = if (soft && !loud) energy else 0L
            energy = 0
            samples = 0
            frames++
            recent = ((recent shl 1) or (if (loud) 1 else 0)) and ((1 shl WINDOW) - 1)
            val softSpeech = soft && !loud && varies()
            if (recent.countOneBits() >= 5 || softSpeech) heard = true
            quiet = if (loud || softSpeech) 0 else quiet + 1
            if (heard && quiet >= PAUSE_FRAMES) return true
            if (!heard && frames >= TIMEOUT_FRAMES) return true
        }
        return false
    }

    private fun varies(): Boolean {
        // Ignore a single spike or dip, e.g. tapping the mic in a quiet room.
        val levels = energies.filter { it > 0 }.sorted()
        return levels.size >= 5 && levels[levels.lastIndex - 1] >= levels[1] * 3
    }
}
