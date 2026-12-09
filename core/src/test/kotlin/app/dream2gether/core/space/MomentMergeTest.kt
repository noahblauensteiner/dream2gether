package app.dream2gether.core.space

import app.dream2gether.core.extract.FakeLlm
import app.dream2gether.core.extract.MomentHash
import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.Space
import app.dream2gether.core.process.NightProcessor
import app.dream2gether.core.process.NightReprocessor
import app.dream2gether.core.process.TypedChat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MomentMergeTest {
    private fun moment(title: String, emoji: String, story: String, seg: Int) =
        """{"title":"$title","emoji":"$emoji","day_ref":"today","day_ref_end":"","approx":false,"who":"both",
            "categories":["food"],"places":[],"people":[],"first_time":false,"story":"$story","quote":"","photo_hint":"","segments":[$seg]}"""
    private val answer = """{"moments":[${moment("Ramen from scratch", "🍜", "We made ramen.", 1)},${moment("Soup night", "🍲", "Six hours of broth.", 3)}],"dreams":[]}"""
    private val night = NightId("s-2026-12-09-2241-noah")

    private fun space(): InMemorySpaceStore {
        val store = InMemorySpaceStore()
        SpaceInit.create(store, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna"))
        NightProcessor(store, FakeLlm(answer), { "t1" }).process(
            NightProcessor.NightInput(
                recordedBy = "noah", device = "pixel-8", recordedAt = LocalDateTime(2026, 12, 9, 22, 41),
                utcOffset = UtcOffset(hours = 1), question = null,
                transcript = TypedChat.parse("Kim: Favourite?\nNoah: The ramen\nKim: Yes\nNoah: Six hours of broth"),
                durationS = 40, audio = null, sttModel = "typed",
            ),
        )
        return store
    }

    @Test
    fun `the kept moment takes in the other, everywhere`() {
        val store = space()
        val byTitle = SpaceReader.moments(store).associateBy { it.title }
        val ramen = byTitle.getValue("Ramen from scratch").id
        val soup = byTitle.getValue("Soup night").id
        MomentEdits(store).setStar(soup, true)
        MomentEdits(store).comment(soup, "Kim", "Best broth", LocalDate(2026, 12, 10))
        val album = Collections(store).create("Food")
        Collections(store).add(album.fileName, soup)
        Collections(store).add(album.fileName, ramen)

        val merged = MomentMerge(store).merge(ramen, soup)
        assertEquals("We made ramen.\n\nSix hours of broth.", merged.story)
        assertTrue(merged.star)
        assertEquals(listOf(Comment("Kim", "10 Dec", "Best broth")), merged.comments)
        assertNull(SpaceReader.moment(store, soup))
        assertEquals(listOf(ramen), SpaceReader.night(store, night)!!.moments.map { it.id })
        assertEquals(listOf(ramen), Collections(store).get(album.fileName).moments)
        assertNotEquals(merged.generatedHash, MomentHash.of(merged), "counts as edited")

        NightReprocessor(store, FakeLlm(answer), { "t2" }).reprocess(night)
        assertEquals(listOf("Ramen from scratch"), SpaceReader.moments(store).map { it.title }, "re-processing doesn't bring the other back")
    }

    @Test
    fun `a moment can't be merged with itself`() {
        val store = space()
        val id = SpaceReader.moments(store).first().id
        assertFailsWith<MomentMerge.SameMoment> { MomentMerge(store).merge(id, id) }
    }
}
