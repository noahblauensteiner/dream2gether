package app.dream2gether.core.process

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.model.Segment
import app.dream2gether.core.model.Space
import app.dream2gether.core.process.NightQueue.Step
import app.dream2gether.core.process.NightQueue.Todo
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.NightList
import app.dream2gether.core.space.NightRow
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NightQueueTest {
    private fun row(id: String, status: NightStatus, by: String = "noah", device: String = "pixel-8", audio: Boolean = true) =
        NightRow(NightId(id), "day", "22:00", 5, by.replaceFirstChar { it.uppercase() }, status, emptyList(), 0,
            if (audio) "audio/$id.m4a" else null, memberId = by, device = device)

    @Test
    fun `this phone's own nights, oldest first, each with its next step`() {
        val nights = listOf(
            row("s-2026-12-09-2240-noah", NightStatus.TRANSCRIBED),
            row("s-2026-12-08-2300-noah", NightStatus.RECORDED),
            row("s-2026-12-07-2300-noah", NightStatus.EXTRACTED),
            row("s-2026-12-06-2300-noah", NightStatus.FAILED),
            row("s-2026-12-05-2300-kim", NightStatus.RECORDED, by = "kim", device = "kims-phone"),
            row("s-2026-12-04-2300-noah", NightStatus.RECORDED, device = "mac"),
            row("s-2026-12-03-2300-noah", NightStatus.RECORDED, audio = false),
        )
        assertEquals(
            listOf(Todo(NightId("s-2026-12-08-2300-noah"), Step.TRANSCRIBE), Todo(NightId("s-2026-12-09-2240-noah"), Step.PICK)),
            NightQueue.pending(nights, me = "noah", device = "pixel-8", hasSpeech = true, hasLanguage = true),
        )
        assertEquals(
            listOf(Todo(NightId("s-2026-12-08-2300-noah"), Step.TRANSCRIBE)),
            NightQueue.pending(nights, me = "noah", device = "pixel-8", hasSpeech = true, hasLanguage = false),
            "no moment model: transcribing still happens",
        )
        assertEquals(
            listOf(Todo(NightId("s-2026-12-09-2240-noah"), Step.PICK)),
            NightQueue.pending(nights, me = "noah", device = "pixel-8", hasSpeech = false, hasLanguage = true),
        )
    }

    @Test
    fun `a failure lands in the night note and clears once transcribing works`() {
        val store = InMemorySpaceStore()
        SpaceInit.create(store, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna"))
        val pending = PendingRecording.of("noah", "pixel-8", LocalDateTime(2026, 12, 9, 22, 41), UtcOffset(hours = 1), 9, null, "m4a")
        val id = RecordedNight.save(store, pending, byteArrayOf(1)).id

        NightQueue.markFailed(store, id, "Can't decode the recording\n  at Decoder.kt:12")
        val note = store.readText(SpaceLayout.nightNote(id))!!
        assertContains(note, "status: failed")
        assertContains(note, "error: Can't decode the recording")
        val row = NightList.build(store).single()
        assertEquals(NightStatus.FAILED, row.status)
        assertEquals("Can't decode the recording", row.error)
        assertEquals("noah", row.memberId)
        assertEquals("pixel-8", row.device)
        assertEquals(emptyList(), NightQueue.pending(listOf(row), "noah", "pixel-8", hasSpeech = true, hasLanguage = true))

        val stt = object : SpeechToText {
            override val name = "fake"
            override fun transcribe(wavPath: String, language: String, hint: String?) = listOf(Segment(0, 0, 2_000, "Pancakes!"))
        }
        NightTranscriber(store, stt) { "2026-12-10T03:00:00+01:00" }.transcribe(id, "/tmp/x.wav")
        val night = SpaceReader.night(store, id)!!
        assertEquals(NightStatus.TRANSCRIBED, night.status)
        assertNull(night.error)
    }
}
