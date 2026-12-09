package app.dream2gether.core.recap

import app.dream2gether.core.notes.MonthNote
import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import app.dream2gether.core.space.SpaceReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WrappedStoryTest {
    private val october = YearMonthKey(2026, 10)

    @Test
    fun `the demo October tells its story page by page`() {
        val store = InMemorySpaceStore().also { DemoSpace.create(it) }
        val stats = MonthStats.compute(october, SpaceReader.nights(store), SpaceReader.moments(store))
        val pages = WrappedStory.pages(stats, MonthNote.read(store.readText("months/2026-10.md")!!))
        assertEquals(
            listOf("🗓️", "🏆", "✨", "🎭", "⭐", "💬", "📖"),
            pages.drop(1).dropLast(1).map { it.emoji }.filter { it != "📷" },
        )
        assertEquals("October: Chestnuts, Storms & a Very Brave Spider", pages.first().headline)
        assertEquals("12 favourite moments · 12 nights of talking", pages.first().lines.single())
        assertTrue(pages[1].lines.single().startsWith("Longest streak: 2 nights in a row (Sat 3 Oct"))
        assertTrue(pages.first { it.emoji == "🏆" }.lines.first().startsWith("🥇 "))
        assertEquals("💬", pages.first { it.headline.startsWith("“Six hours") }.emoji)
        assertEquals("See you next month", pages.last().headline)
    }

    @Test
    fun `an empty month is short and kind`() {
        val stats = MonthStats.compute(YearMonthKey(2026, 11), emptyList(), emptyList())
        val pages = WrappedStory.pages(stats, null)
        assertEquals(listOf("November Wrapped", "See you next month"), pages.map { it.headline })
        assertEquals("0 favourite moments · 0 nights of talking", pages.first().lines.single())
    }
}
