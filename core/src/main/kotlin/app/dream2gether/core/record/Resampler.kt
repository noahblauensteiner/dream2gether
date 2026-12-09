package app.dream2gether.core.record

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Streaming sample-rate converter for speech: windowed-sinc, with a low-pass at the new Nyquist so
 * the phone's 44.1 kHz audio doesn't fold noise into whisper's 16 kHz band. Feed it any number of
 * chunks; memory stays small however long the night was.
 */
class Resampler(private val inRate: Int, private val outRate: Int = WHISPER_RATE, private val halfWidth: Int = 16) {
    private val step = inRate.toDouble() / outRate
    private val cutoff = min(1.0, outRate.toDouble() / inRate) * 0.95
    private var buf = FloatArray(4096)
    private var size = 0

    /** Absolute index of buf[0] in the input stream. */
    private var base = 0L

    /** Input position of the next output sample. */
    private var t = 0.0

    /** Converts [count] mono samples and hands the output to [out] (reused array, valid length given). */
    fun push(samples: FloatArray, count: Int = samples.size, out: (FloatArray, Int) -> Unit) {
        if (inRate == outRate) { out(samples, count); return }
        ensure(size + count)
        samples.copyInto(buf, size, 0, count)
        size += count
        drain(out, flushing = false)
    }

    /** Ends the stream: pads with silence so the last samples come out too. */
    fun finish(out: (FloatArray, Int) -> Unit) {
        if (inRate == outRate) return
        ensure(size + halfWidth + 1)
        buf.fill(0f, size, size + halfWidth + 1)
        val realEnd = base + size
        size += halfWidth + 1
        drain(out, flushing = true, stopAt = realEnd)
    }

    private fun drain(out: (FloatArray, Int) -> Unit, flushing: Boolean, stopAt: Long = Long.MAX_VALUE) {
        val result = FloatArray(OUT_CHUNK)
        var n = 0
        while (true) {
            val center = floor(t).toLong()
            if (center + halfWidth >= base + size) break
            if (flushing && t >= stopAt) break
            result[n++] = sampleAt(center)
            t += step
            if (n == result.size) { out(result, n); n = 0 }
        }
        if (n > 0) out(result, n)
        // Drop what no future output sample needs.
        val keepFrom = (floor(t).toLong() - halfWidth).coerceAtLeast(base)
        val drop = (keepFrom - base).toInt()
        if (drop > 0) {
            buf.copyInto(buf, 0, drop, size)
            size -= drop
            base += drop
        }
    }

    private fun sampleAt(center: Long): Float {
        var acc = 0.0
        var weights = 0.0
        for (k in center - halfWidth + 1..center + halfWidth) {
            val i = (k - base).toInt()
            if (i < 0 || i >= size) continue
            val x = t - k
            val w = kernel(x)
            acc += buf[i] * w
            weights += w
        }
        return if (weights == 0.0) 0f else (acc / weights).toFloat()
    }

    /** Low-pass sinc at [cutoff], shaped by a Hann window over ±[halfWidth] samples. */
    private fun kernel(x: Double): Double {
        if (x <= -halfWidth || x >= halfWidth) return 0.0
        val y = cutoff * x
        val sinc = if (y == 0.0) 1.0 else sin(PI * y) / (PI * y)
        val window = 0.5 * (1 + cos(PI * x / halfWidth))
        return cutoff * sinc * window
    }

    private fun ensure(capacity: Int) {
        if (capacity > buf.size) buf = buf.copyOf(maxOf(capacity, buf.size * 2))
    }

    companion object {
        const val WHISPER_RATE = 16_000
        private const val OUT_CHUNK = 4096
    }
}

/** 16-bit PCM helpers for the decode path. */
object Pcm {
    /** Interleaved 16-bit frames → mono floats in -1..1 (channels averaged). */
    fun toMono(interleaved: ShortArray, count: Int, channels: Int, out: FloatArray = FloatArray(count / channels)): FloatArray {
        val frames = count / channels
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) sum += interleaved[f * channels + c]
            out[f] = sum / (channels * 32768f)
        }
        return out
    }

    /** Floats in -1..1 → little-endian 16-bit bytes, clipped. */
    fun toLe16(samples: FloatArray, count: Int, out: ByteArray = ByteArray(count * 2)): ByteArray {
        for (i in 0 until count) {
            val s = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt()
            out[2 * i] = s.toByte()
            out[2 * i + 1] = (s shr 8).toByte()
        }
        return out
    }
}
