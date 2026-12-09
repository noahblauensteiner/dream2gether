package app.dream2gether.core.recap

import app.dream2gether.core.model.MomentId
import app.dream2gether.core.record.Wav
import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.MomentEdits
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HandoverZipTest {
    private val ramen = MomentId("m-2026-10-07-ramen-n9qe")

    private fun entries(bytes: ByteArray): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out[e.name] = z.readBytes()
            }
        }
        return out
    }

    @Test
    fun `the demo month zips with note, photos and wav clips`() {
        val store = InMemorySpaceStore().also { DemoSpace.create(it) }
        MomentEdits(store).addPhoto(ramen, byteArrayOf(1, 2, 3))
        val bundle = HandoverExport(store) { "now" }.build(YearMonthKey(2026, 10))
        val buf = ByteArrayOutputStream()
        val steps = mutableListOf<Pair<Int, Int>>()
        val w = HandoverZip.write(bundle, store, buf) { d, t -> steps += d to t }
        assertEquals(1, w.photos)
        assertEquals(12, w.clips)
        assertTrue(w.missing.isEmpty())
        assertEquals(14 to 14, steps.last())

        val zip = entries(buf.toByteArray())
        assertEquals("fav-moments-2026-10/fav-moments-2026-10.md", zip.keys.first())
        assertContentEquals(byteArrayOf(1, 2, 3), zip["fav-moments-2026-10/photos/2026-10-07-ramen-1.jpg"])
        val clip = zip["fav-moments-2026-10/audio/2026-10-07-ramen.wav"]!!
        assertEquals("RIFF", clip.copyOfRange(0, 4).decodeToString())
    }

    @Test
    fun `a clip the cutter can't make is listed, not fatal`() {
        val store = InMemorySpaceStore().also { DemoSpace.create(it) }
        val bundle = HandoverExport(store) { "now" }.build(YearMonthKey(2026, 10))
        val w = HandoverZip.write(bundle, store, ByteArrayOutputStream(), cutter = { error("no codec") })
        assertEquals(0, w.clips)
        assertEquals(12, w.missing.size)
    }

    @Test
    fun `wav cut keeps the format and the right samples`() {
        val rate = 16_000
        val samples = ShortArray(rate * 2) { it.toShort() } // 2 s, sample value = index
        val data = ByteArray(samples.size * 2).also { b -> samples.forEachIndexed { i, s -> b[2 * i] = s.toByte(); b[2 * i + 1] = (s.toInt() shr 8).toByte() } }
        val wav = Wav.header(rate, data.size.toLong()) + data
        val cut = Wav.cut(wav, 500, 1_000)
        val read = Wav.readMono16k(cut)
        assertEquals(8_000, read.size)
        assertEquals(8_000, (read.first() * 32768).toInt())
        assertEquals(0, Wav.readMono16k(Wav.cut(wav, 5_000, 6_000)).size)
        assertEquals(32_000, Wav.readMono16k(Wav.cut(wav, -100, 99_999)).size)
    }
}
