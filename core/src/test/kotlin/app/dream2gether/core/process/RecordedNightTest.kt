package app.dream2gether.core.process

import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.model.Space
import app.dream2gether.core.record.Levels
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RecordedNightTest {
    private fun store() = InMemorySpaceStore().also {
        SpaceInit.create(it, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna"))
    }

    private val pending = PendingRecording.of(
        "noah", "pixel-8", LocalDateTime(2026, 12, 9, 22, 41, 5), UtcOffset(hours = 1), 192,
        "What was your favourite moment today?", "m4a",
    )

    @Test
    fun `saves audio and a bare night note`() {
        val store = store()
        val night = RecordedNight.save(store, pending, byteArrayOf(1, 2, 3))
        assertEquals("s-2026-12-09-2241-noah", night.id.value)
        assertEquals(listOf<Byte>(1, 2, 3), store.files["audio/2026-12/s-2026-12-09-2241-noah.m4a"]!!.toList())
        val read = SpaceReader.night(store, night.id)!!
        assertEquals(NightStatus.RECORDED, read.status)
        assertEquals(192, read.durationS)
        assertEquals("s-2026-12-09-2241-noah.m4a", read.audioFile)
        assertTrue(read.transcript.isEmpty())
        assertContains(store.readText("sessions/2026-12/s-2026-12-09-2241-noah.md")!!, "recorded by Noah")
    }

    @Test
    fun `never overwrites, and checks the member`() {
        val store = store()
        RecordedNight.save(store, pending, byteArrayOf(1))
        assertFailsWith<RecordedNight.Exists> { RecordedNight.save(store, pending, byteArrayOf(2)) }
        assertFailsWith<IllegalArgumentException> { RecordedNight.save(store, pending.copy(recordedBy = "alex", audio = "s-2026-12-09-2241-alex.m4a"), byteArrayOf(1)) }
    }

    @Test
    fun `pending recordings survive as JSON`() {
        val back = PendingRecording.fromJson(pending.toJson())
        assertEquals(pending, back)
        assertEquals("s-2026-12-09-2241-noah", back.id.value)
        assertEquals("2026-12-09T22:41:05+01:00", back.recordedAt)
    }

    @Test
    fun `peak levels in dBFS`() {
        assertEquals(Levels.FLOOR_DB, Levels.peakDb(0))
        assertEquals(0.0, Levels.peakDb(32768), 0.01)
        assertEquals(-6.0, Levels.peakDb(16384), 0.1)
    }
}
