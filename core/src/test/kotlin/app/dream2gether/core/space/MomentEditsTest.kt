package app.dream2gether.core.space

import app.dream2gether.core.extract.FakeLlm
import app.dream2gether.core.extract.MomentHash
import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.process.NightProcessor
import app.dream2gether.core.process.NightReprocessor
import app.dream2gether.core.process.TypedChat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MomentEditsTest {
    private val answer = """{"moments":[{"title":"Ramen from scratch","emoji":"🍜","day_ref":"today","day_ref_end":"","approx":false,
        "who":"both","categories":["food"],"places":[],"people":[],"first_time":false,"story":"We made ramen.","quote":"",
        "photo_hint":"","segments":[1]}],"dreams":[]}"""
    private val night = NightId("s-2026-12-09-2241-noah")

    private fun space(): InMemorySpaceStore {
        val store = InMemorySpaceStore()
        SpaceInit.create(store, Space("N & K", listOf(Member("noah", "Noah"), Member("kim", "Kim")), timezone = "Europe/Vienna"))
        NightProcessor(store, FakeLlm(answer), { "t1" }).process(
            NightProcessor.NightInput(
                recordedBy = "noah", device = "pixel-8", recordedAt = LocalDateTime(2026, 12, 9, 22, 41),
                utcOffset = UtcOffset(hours = 1), question = null,
                transcript = TypedChat.parse("Kim: Favourite?\nNoah: The ramen"), durationS = 20, audio = null, sttModel = "typed",
            ),
        )
        return store
    }

    @Test
    fun `an edited title shows in the night and survives re-processing`() {
        val store = space()
        val id = SpaceReader.moments(store).single().id
        val edits = MomentEdits(store)
        edits.edit(id, "  Six-hour ramen ", "🍲", "We made ramen. ==Best soup ever.==")

        val m = edits.load(id)
        assertEquals("Six-hour ramen", m.title)
        assertNotEquals(m.generatedHash, MomentHash.of(m), "counts as edited")
        assertEquals(listOf("🍲 Six-hour ramen"), SpaceReader.night(store, night)!!.moments.map { it.label })

        NightReprocessor(store, FakeLlm(answer), { "t2" }).reprocess(night)
        assertEquals("Six-hour ramen", edits.load(id).title)
        assertEquals("We made ramen. ==Best soup ever.==", edits.load(id).story)
    }

    @Test
    fun `star, private and comments don't make it count as edited`() {
        val store = space()
        val id = SpaceReader.moments(store).single().id
        val edits = MomentEdits(store)
        edits.setStar(id, true)
        edits.setPrivate(id, true)
        edits.comment(id, "Kim", " Next time: less salt. ", LocalDate(2026, 12, 10))
        edits.comment(id, "Kim", "   ", LocalDate(2026, 12, 10))

        val m = edits.load(id)
        assertTrue(m.star)
        assertTrue(m.private)
        assertEquals(listOf(Comment("Kim", "10 Dec", "Next time: less salt.")), m.comments)
        assertEquals(m.generatedHash, MomentHash.of(m))
    }

    @Test
    fun `photos are copied in with the next free number and can be taken out`() {
        val store = space()
        val id = SpaceReader.moments(store).single().id
        val edits = MomentEdits(store)
        edits.addPhoto(id, byteArrayOf(1, 2), "JPEG")
        val m = edits.addPhoto(id, byteArrayOf(3))
        val first = "${id.value}-1.jpg"
        val second = "${id.value}-2.jpg"
        assertEquals(listOf(first, second), m.photos)
        assertEquals("photos/2026-12/$first", SpaceLayout.photoPath(first))
        assertEquals(listOf<Byte>(1, 2), store.files["photos/2026-12/$first"]!!.toList())
        assertEquals("![[$first]]", MomentNote.write(m).lines().first { it.startsWith("![[") })

        edits.removePhoto(id, first)
        assertEquals(listOf(second), edits.load(id).photos)
        assertFalse(store.exists("photos/2026-12/$first"))
        assertEquals(listOf("${id.value}-3.jpg"), edits.addPhoto(id, byteArrayOf(4)).photos.drop(1), "numbers aren't reused")
        assertEquals(m.generatedHash, MomentHash.of(edits.load(id)), "photos don't count as edits")
        assertNull(SpaceLayout.photoPath("IMG_2041.jpeg"))
    }

    @Test
    fun `highlight wraps the selection and toggles back`() {
        val text = "Best soup of my life. Next time less salt."
        val on = Highlight.toggle(text, 0, 21)
        assertEquals(Highlight.Result("==Best soup of my life.== Next time less salt.", 2, 23), on)
        assertEquals(Highlight.Result(text, 0, 21), Highlight.toggle(on.text, on.selectionStart, on.selectionEnd), "selection inside the marks")
        assertEquals(Highlight.Result(text, 0, 21), Highlight.toggle(on.text, 0, 25), "selection includes the marks")
        assertEquals(Highlight.Result(text, 5, 5), Highlight.toggle(text, 5, 5))
    }
}
