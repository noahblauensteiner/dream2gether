package app.dream2gether.core.recap

import app.dream2gether.core.model.DreamMention
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.MomentEdits
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HandoverExportTest {
    private val october = YearMonthKey(2026, 10)
    private val ramen = MomentId("m-2026-10-07-ramen-n9qe")
    private val chestnuts = MomentId("m-2026-10-03-chestnuts-p8nc")

    private fun demo() = InMemorySpaceStore().also { DemoSpace.create(it) }
    private fun export(store: InMemorySpaceStore, clips: Boolean = true) =
        HandoverExport(store) { "2026-11-01T09:00:00+01:00" }.build(october, clips)

    @Test
    fun `the demo October becomes one handover note`() {
        val b = export(demo())
        assertEquals("fav-moments-2026-10", b.folder)
        assertEquals("fav-moments-2026-10.md", b.markdownFile)
        val md = b.markdown
        assertTrue(md.startsWith("---\nschema: dream2gether/journal-handover@1\ntype: monthly\nperiod: 2026-10\n"))
        assertTrue("journal_edited: false" in md)
        assertTrue("  moments_in_journal: 12\n" in md)
        assertTrue("# 🎃 October: Chestnuts, Storms & a Very Brave Spider" in md)
        listOf("## Journal", "## Highlights", "## Moments", "## The month in numbers", "## Album plan").forEach {
            assertTrue(it in md, it)
        }
        assertTrue("<!-- moment: ${ramen.value} -->" in md)
        assertTrue("### Week 40 · 28 Sep – 4 Oct" in md, md.lines().filter { it.startsWith("### ") }.toString())
        assertTrue("(moment of the month)" in md)
        // Each moment shows up once in Moments and once in the album plan.
        assertEquals(12, Regex("<!-- moment: ").findAll(md).count())
        assertEquals(12, Regex("    - \\{ moment: m-").findAll(md).count())
    }

    @Test
    fun `each moment gets its voice clip cut from the night`() {
        val store = demo()
        val b = export(store)
        assertEquals(12, b.clips.size)
        val clip = b.clips.single { it.to == "audio/2026-10-07-ramen.wav" }
        assertTrue(store.exists(clip.from), clip.from)
        assertEquals(6_500, clip.fromMs) // HearIt starts a little before the moment
        assertTrue(clip.toMs > clip.fromMs)
        assertTrue("🔊 [Hear it (" in b.markdown)
        assertTrue("voice_clips: 12" in b.markdown)

        val quiet = export(store, clips = false)
        assertTrue(quiet.clips.isEmpty())
        assertFalse("🔊 [Hear it" in quiet.markdown)
    }

    @Test
    fun `photos are copied under readable names and become the album cover`() {
        val store = demo()
        MomentEdits(store).addPhoto(ramen, byteArrayOf(1, 2, 3))
        MomentEdits(store).addPhoto(ramen, byteArrayOf(4, 5), "png")
        val b = export(store)
        assertEquals(listOf("photos/2026-10-07-ramen-1.jpg", "photos/2026-10-07-ramen-2.png"), b.photos.map { it.to })
        b.photos.forEach { assertTrue(store.exists(it.from), it.from) }
        assertTrue("![Ramen from scratch](photos/2026-10-07-ramen-1.jpg)" in b.markdown)
        assertTrue("  photos: 2\n" in b.markdown)
        assertTrue("  cover: photos/2026-10-07-ramen-1.jpg" in b.markdown)
    }

    @Test
    fun `private moments never leave`() {
        val store = demo()
        MomentEdits(store).setPrivate(chestnuts, true)
        MomentEdits(store).addPhoto(chestnuts, byteArrayOf(9))
        val b = export(store)
        assertFalse(chestnuts.value in b.markdown)
        assertFalse(b.photos.any { "chestnuts" in it.to })
        assertFalse(b.clips.any { "chestnuts" in it.to })
        assertTrue("  moments_private: 1\n" in b.markdown)
        assertTrue("(+1 kept private)" in b.markdown)
    }

    @Test
    fun `an edited journal is flagged and dreams make the dream list`() {
        val store = demo()
        val path = SpaceLayout.monthNote("2026-10")
        store.writeText(path, store.readText(path)!!.replace("October started", "Our October started"))
        val night = SpaceReader.nights(store).first()
        val name = SpaceReader.space(store).member(night.recordedBy)?.name ?: night.recordedBy
        store.writeText(
            SpaceLayout.nightNote(night.id),
            NightNote.write(night.copy(dreams = listOf(DreamMention("Go to Japan for real ramen", null))), name),
        )
        val md = export(store).markdown
        assertTrue("journal_edited: true" in md)
        assertTrue("Our October started" in md)
        assertTrue("## Dream list" in md)
        assertTrue("- 💭 Go to Japan for real ramen (added " in md)
    }

    @Test
    fun `an empty month still makes a valid note`() {
        val md = HandoverExport(InMemorySpaceStore().also { DemoSpace.create(it) }) { "now" }.build(YearMonthKey(2026, 11)).markdown
        assertTrue("period: 2026-11" in md)
        assertTrue("  moments_in_journal: 0\n" in md)
        assertTrue("_No journal yet" in md)
        assertFalse("## Highlights" in md)
        assertTrue("  items:\n```" in md)
    }

    @Test
    fun `bundle names drop the id prefix and suffix`() {
        val m = SpaceReader.moment(demo(), ramen)!!
        assertEquals("2026-10-07-ramen", HandoverExport.baseName(m))
        assertEquals("2026-10-08-ramen", HandoverExport.baseName(m.copy(date = kotlinx.datetime.LocalDate(2026, 10, 8))))
    }

    @Test
    fun `two moments with one name on one day get separate files`() {
        val store = demo()
        val twin = SpaceReader.moment(store, ramen)!!.copy(id = MomentId("m-2026-10-07-ramen-zz99"), title = "Ramen again")
        store.writeText(SpaceLayout.momentNote(twin.id), app.dream2gether.core.notes.MomentNote.write(twin))
        MomentEdits(store).addPhoto(ramen, byteArrayOf(1))
        MomentEdits(store).addPhoto(twin.id, byteArrayOf(2))
        val b = export(store)
        assertEquals(2, b.photos.map { it.to }.toSet().size, b.photos.toString())
        assertEquals(b.clips.size, b.clips.map { it.to }.toSet().size)
    }
}
