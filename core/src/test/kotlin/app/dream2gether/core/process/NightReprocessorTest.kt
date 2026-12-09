package app.dream2gether.core.process

import app.dream2gether.core.extract.FakeLlm
import app.dream2gether.core.model.Collection
import app.dream2gether.core.model.CollectionKind
import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.CollectionNote
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NightReprocessorTest {
    private fun moment(title: String, emoji: String, story: String, seg: Int) =
        """{"title":"$title","emoji":"$emoji","day_ref":"today","day_ref_end":"","approx":false,"who":"both",
            "categories":["us"],"places":[],"people":[],"first_time":false,"story":"$story","quote":"","photo_hint":"","segments":[$seg]}"""

    private fun answer(vararg moments: String) = """{"moments":[${moments.joinToString(",")}],"dreams":[]}"""

    private val first = answer(
        moment("Ramen from scratch", "🍜", "We made ramen.", 1),
        moment("Storm watching", "⛈️", "We watched a storm.", 2),
        moment("Board game night", "🎲", "We played games.", 3),
    )
    private val second = answer(
        moment("Ramen from scratch", "🍜", "We made ramen for six hours.", 1),
        moment("Storm watching", "⛈️", "We watched the storm with tea, lights off.", 2),
        moment("Pancakes", "🥞", "Pancakes for breakfast.", 4),
    )

    private val id = NightId("s-2026-10-24-2241-noah")

    private fun processed(): Pair<InMemorySpaceStore, Map<String, Moment>> {
        val store = InMemorySpaceStore()
        SpaceInit.create(store, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna"))
        NightProcessor(store, FakeLlm(first), { "t1" }).process(
            NightProcessor.NightInput(
                recordedBy = "noah", device = "test", recordedAt = LocalDateTime(2026, 10, 24, 22, 41),
                utcOffset = UtcOffset(hours = 2), question = null,
                transcript = TypedChat.parse("Kim: Favourite?\nNoah: Ramen\nKim: Storm\nNoah: Games\nKim: Pancakes"),
                durationS = 25, audio = null, sttModel = "typed",
            ),
        )
        return store to SpaceReader.moments(store).associateBy { it.title }
    }

    private fun save(store: InMemorySpaceStore, m: Moment) = store.writeText(SpaceLayout.momentNote(m.id), MomentNote.write(m))

    @Test
    fun `edited stays, loved keeps id and star, gone is removed, new is added`() {
        val (store, before) = processed()
        val ramen = before.getValue("Ramen from scratch")
        val storm = before.getValue("Storm watching")
        val games = before.getValue("Board game night")
        save(store, ramen.copy(story = "Best soup of our lives."))
        save(store, storm.copy(star = true, comments = listOf(Comment("Kim", "25 Oct", "Lovely."))))

        val r = NightReprocessor(store, FakeLlm(second), { "t2" }).reprocess(id)

        assertEquals(listOf("Ramen from scratch"), r.kept.map { it.title })
        assertEquals("Best soup of our lives.", SpaceReader.moment(store, ramen.id)!!.story)

        val refreshed = r.refreshed.single()
        assertEquals(storm.id, refreshed.id, "same id, so albums keep linking")
        val stored = SpaceReader.moment(store, storm.id)!!
        assertEquals("We watched the storm with tea, lights off.", stored.story)
        assertTrue(stored.star)
        assertEquals("Lovely.", stored.comments.single().text)

        assertEquals(listOf("Pancakes"), r.added.map { it.title })
        assertEquals(listOf(games.id), r.removed)
        assertFalse(store.exists(SpaceLayout.momentNote(games.id)))

        val night = SpaceReader.night(store, id)!!
        assertEquals(3, night.moments.size)
        assertEquals("t2", night.processing?.processedAt)
        assertEquals("typed", night.processing?.sttModel)
    }

    @Test
    fun `a moment in a collection is never removed`() {
        val (store, before) = processed()
        val games = before.getValue("Board game night")
        store.writeText(
            SpaceLayout.collection("fun"),
            CollectionNote.write(Collection("fun", CollectionKind.ALBUM, "Fun", moments = listOf(games.id))),
        )
        val r = NightReprocessor(store, FakeLlm(second), { "t2" }).reprocess(id)
        assertTrue(r.removed.isEmpty())
        assertTrue(r.kept.any { it.id == games.id })
        assertTrue(store.exists(SpaceLayout.momentNote(games.id)))
    }

    @Test
    fun `a new transcript replaces the old one`() {
        val (store, _) = processed()
        val r = NightReprocessor(store, FakeLlm(second), { "t2" })
            .reprocess(id, TypedChat.parse("Noah: Pancakes!"), sttModel = "whisper-better")
        assertEquals(1, r.night.transcript.size)
        assertEquals("whisper-better", SpaceReader.night(store, id)!!.processing?.sttModel)
    }

    @Test
    fun `unknown night`() {
        val (store, _) = processed()
        assertFailsWith<NightReprocessor.NoSuchNight> {
            NightReprocessor(store, FakeLlm(second), { "t" }).reprocess(NightId("s-2026-10-01-2200-noah"))
        }
    }
}
