package app.dream2gether.core.record

import kotlin.math.log10
import kotlin.math.sqrt

/** Loudness of 16-bit audio frames, in dBFS (0 = full scale). */
object Levels {
    /** What digital silence reports, instead of minus infinity. */
    const val FLOOR_DB = -120.0

    /** From a peak amplitude (0–32767), e.g. Android's `MediaRecorder.getMaxAmplitude()`. */
    fun peakDb(peak: Int): Double =
        if (peak <= 0) FLOOR_DB else maxOf(FLOOR_DB, 20 * log10(peak / 32768.0))

    fun rmsDb(samples: ShortArray, count: Int = samples.size): Double {
        if (count <= 0) return FLOOR_DB
        var sum = 0.0
        for (i in 0 until count) {
            val s = samples[i] / 32768.0
            sum += s * s
        }
        val rms = sqrt(sum / count)
        return if (rms <= 0.0) FLOOR_DB else maxOf(FLOOR_DB, 20 * log10(rms))
    }
}
