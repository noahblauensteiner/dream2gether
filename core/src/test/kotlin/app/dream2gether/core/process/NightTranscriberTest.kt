package app.dream2gether.core.process

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.model.Segment
import app.dream2gether.core.model.Space
import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NightTranscriberTest {
    private class FakeStt : SpeechToText {
        override val name = "fake-whisper"
        var hint: String? = null
        override fun transcribe(wavPath: String, language: String, hint: String?): List<Segment> {
            this.hint = hint
            return listOf(Segment(0, 0, 3_000, "Favourite moment?"), Segment(1, 3_000, 9_000, "The pancakes!"))
        }
    }

    private fun recorded(): Pair<InMemorySpaceStore, NightId> {
        val store = InMemorySpaceStore()
        SpaceInit.create(store, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna", glossaryPeople = listOf("Rosi")))
        val pending = PendingRecording.of("noah", "pixel", LocalDateTime(2026, 12, 9, 22, 41), UtcOffset(hours = 1), 9, null, "m4a")
        return store to RecordedNight.save(store, pending, byteArrayOf(1)).id
    }

    @Test
    fun `a recorded night gets its transcript`() {
        val (store, id) = recorded()
        val stt = FakeStt()
        NightTranscriber(store, stt) { "2026-12-10T03:00:00+01:00" }.transcribe(id, "/tmp/x.wav")
        val night = SpaceReader.night(store, id)!!
        assertEquals(NightStatus.TRANSCRIBED, night.status)
        assertEquals(listOf("Favourite moment?", "The pancakes!"), night.transcript.map { it.text })
        assertEquals("fake-whisper", night.processing?.sttModel)
        assertEquals("2026-12-10T03:00:00+01:00", night.processing?.processedAt)
        assertEquals("Noah, Kim, Rosi", stt.hint)
    }

    @Test
    fun `a night with moments keeps them and its status`() {
        val store = InMemorySpaceStore()
        DemoSpace.create(store)
        val id = NightId("s-2026-10-07-2250-sam")
        NightTranscriber(store, FakeStt()) { "t" }.transcribe(id, "/tmp/x.wav")
        val night = SpaceReader.night(store, id)!!
        assertEquals(NightStatus.EXTRACTED, night.status)
        assertEquals(1, night.moments.size)
        assertEquals(2, night.transcript.size)
    }

    @Test
    fun `refuses unknown nights and nights without audio`() {
        val (store, _) = recorded()
        assertFailsWith<NightTranscriber.NoSuchNight> { NightTranscriber(store, FakeStt()) { "t" }.transcribe(NightId("s-2026-01-01-2200-noah"), "x") }
        NightProcessor(store, app.dream2gether.core.extract.FakeLlm("""{"moments":[],"dreams":[]}"""), { "t" }).process(
            NightProcessor.NightInput("kim", "test", LocalDateTime(2026, 12, 9, 23, 0), UtcOffset(hours = 1), null,
                TypedChat.parse("Kim: hi"), 5, null, "typed"),
        )
        assertFailsWith<NightTranscriber.NoAudio> { NightTranscriber(store, FakeStt()) { "t" }.transcribe(NightId("s-2026-12-09-2300-kim"), "x") }
    }
}
