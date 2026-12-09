package app.dream2gether.core.record

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResamplerTest {
    private fun tone(hz: Double, rate: Int, seconds: Double, amp: Float = 0.5f) =
        FloatArray((rate * seconds).toInt()) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    private fun resample(input: FloatArray, inRate: Int, chunk: Int = input.size): FloatArray {
        val r = Resampler(inRate)
        val out = ArrayList<Float>()
        val sink: (FloatArray, Int) -> Unit = { a, n -> for (i in 0 until n) out += a[i] }
        var at = 0
        while (at < input.size) {
            val n = minOf(chunk, input.size - at)
            r.push(input.copyOfRange(at, at + n), n, sink)
            at += n
        }
        r.finish(sink)
        return out.toFloatArray()
    }

    private fun rms(a: FloatArray, from: Int = 0, to: Int = a.size) =
        sqrt((from until to).sumOf { (a[it] * a[it]).toDouble() } / (to - from))

    private fun zeroCrossings(a: FloatArray) = (1 until a.size).count { (a[it - 1] < 0) != (a[it] < 0) }

    @Test
    fun `speech-band tone keeps its pitch, level and length`() {
        val out = resample(tone(1_000.0, 44_100, 1.0), 44_100)
        assertEquals(16_000.0, out.size.toDouble(), 2.0)
        assertEquals(2_000.0, zeroCrossings(out).toDouble(), 4.0, "1 kHz = 2000 crossings a second")
        assertEquals(0.5 / sqrt(2.0), rms(out, 500, 15_500), 0.02)
    }

    @Test
    fun `tones above 8 kHz are filtered out, not folded in`() {
        val out = resample(tone(11_000.0, 44_100, 1.0), 44_100)
        assertTrue(rms(out, 500, 15_500) < 0.02, "rms ${rms(out, 500, 15_500)}")
    }

    @Test
    fun `chunk size doesn't change the result`() {
        val input = tone(440.0, 48_000, 0.5)
        val whole = resample(input, 48_000)
        val chunked = resample(input, 48_000, chunk = 333)
        assertEquals(whole.size, chunked.size)
        for (i in whole.indices) assertEquals(whole[i], chunked[i], 1e-5f)
    }

    @Test
    fun `same rate passes through`() {
        val input = tone(440.0, 16_000, 0.1)
        assertEquals(input.toList(), resample(input, 16_000).toList())
    }

    @Test
    fun `stereo to mono and back to bytes`() {
        val mono = Pcm.toMono(shortArrayOf(16_384, -16_384, 32_767, 32_767), 4, 2)
        assertEquals(listOf(0f, 32_767 / 32_768f), mono.toList())
        val bytes = Pcm.toLe16(floatArrayOf(0.5f, -2f), 2)
        val back = Wav.readMono16k(Wav.header(16_000, bytes.size.toLong()) + bytes)
        assertEquals(0.5f, back[0], 1e-3f)
        assertEquals(-1f, back[1], 1e-3f)
    }
}
