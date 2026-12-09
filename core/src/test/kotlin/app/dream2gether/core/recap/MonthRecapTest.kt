package app.dream2gether.core.recap

import app.dream2gether.core.extract.FakeLlm
import app.dream2gether.core.model.Category
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.notes.MonthNote
import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonthRecapTest {
    private val october = YearMonthKey(2026, 10)
    private val answer = """{"title":"October: Soup & Storms","emoji":"🍂","journal":"## Our month\nWe made ramen.\n\nThen a storm came."}"""

    private fun demo() = InMemorySpaceStore().also { DemoSpace.create(it) }

    @Test
    fun `stats are counted in code`() {
        val store = demo()
        val s = MonthStats.compute(october, SpaceReader.nights(store), SpaceReader.moments(store))
        assertEquals(12, s.nightsRecorded)
        assertEquals(12, s.moments.size)
        assertEquals(2, s.longestStreak)
        assertEquals(LocalDate(2026, 10, 3), s.streakFrom)
        assertEquals(listOf(Category.US, Category.SILLY, Category.COZY), s.categories.take(3).map { it.first })
        assertEquals("Mila & Jonas' place" to 2, s.places.first())
        assertEquals(2, s.firsts.size)
        assertEquals(3, s.starred.size)
        assertEquals("🍜", s.momentDays[7])
        assertEquals("Six hours for one bowl of soup and I'd do it again tomorrow.", s.quote?.second)
    }

    @Test
    fun `iso weeks and month bounds`() {
        assertEquals(40, MonthStats.isoWeek(LocalDate(2026, 10, 1)))
        assertEquals(1, MonthStats.isoWeek(LocalDate(2026, 1, 1)))
        assertEquals(53, MonthStats.isoWeek(LocalDate(2027, 1, 1)))
        assertEquals(LocalDate(2026, 9, 28), MonthStats.mondayOf(LocalDate(2026, 10, 1)))
        assertEquals(LocalDate(2026, 2, 28), YearMonthKey(2026, 2).last)
        assertEquals("2026-10", YearMonthKey.parse("2026-10").toString())
    }

    @Test
    fun `writes title and journal from the model, without headings`() {
        val store = demo()
        val llm = FakeLlm(answer)
        val r = MonthRecap(store) { "2026-11-01T09:00:00+01:00" }.run(october, llm)
        assertEquals(MonthRecap.Outcome.WROTE, r.outcome)
        val text = store.readText("months/2026-10.md")!!
        assertContains(text, "# 🍂 October: Soup & Storms")
        assertContains(text, "## Journal\n\nOur month\nWe made ramen.")
        assertContains(text, "| 5 | 6 | 7 🍜 |")
        assertContains(text, "### Week 41 · 5–11 Oct")
        assertContains(text, "![[m-2026-10-07-ramen-n9qe]]")
        assertContains(text, "- 🥇 Podium: 💞 love & us (4) · 🤪 silly & funny (4) · 🛋️ cozy at home (3)")
        assertContains(text, "longest streak **2 nights** (3–4 Oct)")
        assertContains(llm.requests.single().user, "Wed 7 Oct 🍜 Ramen from scratch [food, cozy] (starred) (first time)")
    }

    @Test
    fun `keeps edited words, refreshes numbers, rewrites only when asked`() {
        val store = demo()
        MonthRecap(store) { "t" }.run(october, FakeLlm(answer))
        val path = "months/2026-10.md"
        store.writeText(path, store.readText(path)!!.replace("Then a storm came.", "Then a storm came. We loved it.") + "\n## Notes\n\nPrint this one.\n")

        // A new private moment changes the numbers but not the words.
        val ramen = MomentNote.read(store.readText("moments/2026-10/m-2026-10-07-ramen-n9qe.md")!!)
        store.writeText("moments/2026-10/m-2026-10-07-ramen-n9qe.md", MomentNote.write(ramen.copy(private = true)))
        val llm = FakeLlm(answer)
        val kept = MonthRecap(store) { "t" }.run(october, llm)
        assertEquals(MonthRecap.Outcome.KEPT_EDITS, kept.outcome)
        assertEquals(0, llm.requests.size)
        val text = store.readText(path)!!
        assertContains(text, "We loved it.")
        assertContains(text, "(+1 kept private)")
        assertFalse(text.contains("![[m-2026-10-07-ramen-n9qe]]"), "private moments aren't listed")
        assertContains(text, "## Notes\n\nPrint this one.")

        val rewritten = MonthRecap(store) { "t" }.run(october, FakeLlm(answer), rewrite = true)
        assertEquals(MonthRecap.Outcome.WROTE, rewritten.outcome)
        assertFalse(store.readText(path)!!.contains("We loved it."))
        assertContains(store.readText(path)!!, "Print this one.")
    }

    @Test
    fun `without a model only the numbers change`() {
        val store = demo()
        val before = MonthNote.read(store.readText("months/2026-10.md")!!)
        val r = MonthRecap(store) { "t" }.run(october, null)
        assertEquals(MonthRecap.Outcome.NUMBERS_ONLY, r.outcome)
        assertEquals(before.journal, MonthNote.read(store.readText("months/2026-10.md")!!).journal)

        val empty = MonthRecap(store) { "t" }.run(YearMonthKey(2026, 11), FakeLlm(answer))
        assertEquals(MonthRecap.Outcome.NUMBERS_ONLY, empty.outcome)
        assertContains(store.readText("months/2026-11.md")!!, "_No moments this month yet._")
        assertNull(empty.stats.streakFrom)
    }

    @Test
    fun `demo month page reads back with its words`() {
        val page = MonthNote.read(demo().readText("months/2026-10.md")!!)
        assertEquals("October: Chestnuts, Storms & a Very Brave Spider", page.title)
        assertTrue(page.journal.startsWith("October started with wet leaves"))
    }
}
