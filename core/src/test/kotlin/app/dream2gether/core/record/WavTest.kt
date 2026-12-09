package app.dream2gether.core.record

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class WavTest {
    private fun wav(samples: ShortArray, rate: Int = 16_000, channels: Int = 1, extraChunk: Boolean = false): ByteArray {
        val data = samples.size * 2
        val extra = if (extraChunk) 8 + 3 + 1 else 0 // odd-sized LIST chunk plus its pad byte
        val out = ByteArray(44 + extra + data)
        fun ascii(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
        fun i32(at: Int, v: Int) = (0..3).forEach { out[at + it] = (v shr (8 * it)).toByte() }
        fun i16(at: Int, v: Int) = (0..1).forEach { out[at + it] = (v shr (8 * it)).toByte() }
        ascii(0, "RIFF"); i32(4, 36 + extra + data); ascii(8, "WAVE")
        ascii(12, "fmt "); i32(16, 16); i16(20, 1); i16(22, channels); i32(24, rate); i32(28, rate * 2 * channels); i16(32, 2 * channels); i16(34, 16)
        var at = 36
        if (extraChunk) { ascii(at, "LIST"); i32(at + 4, 3); at += 12 }
        ascii(at, "data"); i32(at + 4, data)
        samples.forEachIndexed { i, s -> i16(at + 8 + 2 * i, s.toInt()) }
        return out
    }

    @Test
    fun `reads samples as floats`() {
        val f = Wav.readMono16k(wav(shortArrayOf(0, 16_384, -32_768, 32_767)))
        assertEquals(listOf(0f, 0.5f, -1f, 32_767 / 32_768f), f.toList())
    }

    @Test
    fun `skips other chunks, including odd-sized ones`() {
        assertEquals(3, Wav.readMono16k(wav(shortArrayOf(1, 2, 3), extraChunk = true)).size)
    }

    @Test
    fun `refuses what whisper can't take`() {
        assertContains(assertFailsWith<Wav.NotSupported> { Wav.readMono16k(wav(shortArrayOf(1), rate = 44_100)) }.message!!, "44100 Hz")
        assertFailsWith<Wav.NotSupported> { Wav.readMono16k(wav(shortArrayOf(1, 2), channels = 2)) }
        assertFailsWith<Wav.NotSupported> { Wav.readMono16k("hello world!".encodeToByteArray()) }
    }

    @Test
    fun `reads what the CLI's recorder and the demo write`() {
        assertEquals(16_000, Wav.readMono16k(app.dream2gether.core.space.DemoSpace.silentWav(1, 16_000)).size)
    }
}
