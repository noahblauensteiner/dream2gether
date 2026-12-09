package app.dream2gether.core.space

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpaceEditsTest {
    @Test
    fun `special days are added sorted, replaced and removed, keeping the rest of space md`() {
        val store = InMemorySpaceStore().also { DemoSpace.create(it) }
        val before = SpaceReader.space(store)
        val edits = SpaceEdits(store)
        edits.addSpecialDay("12-09 Sam's birthday")
        edits.addSpecialDay("6-14 Our anniversary")
        assertEquals(listOf("06-14 Our anniversary", "12-09 Sam's birthday"), edits.specialDays())
        edits.addSpecialDay("06-14 Our anniversary | Best moment this year?")
        assertEquals(listOf("06-14 Our anniversary | Best moment this year?", "12-09 Sam's birthday"), edits.specialDays())
        edits.removeSpecialDay("12-09 Sam's birthday")
        assertEquals(listOf("06-14 Our anniversary | Best moment this year?"), edits.specialDays())
        val after = SpaceReader.space(store)
        assertEquals(before.copy(specialDays = after.specialDays), after)
    }

    @Test
    fun `a mistyped day is refused, an old mistyped line is kept`() {
        val store = InMemorySpaceStore().also { DemoSpace.create(it) }
        assertFailsWith<SpaceEdits.BadSpecialDay> { SpaceEdits(store).addSpecialDay("anniversary") }
        val space = SpaceReader.space(store)
        store.writeText(SpaceLayout.SPACE_NOTE, app.dream2gether.core.notes.SpaceNote.write(space.copy(specialDays = listOf("14-06 oops"))))
        val list = SpaceEdits(store).addSpecialDay("01-01 New year")
        assertEquals(listOf("01-01 New year", "14-06 oops"), list)
        assertTrue(SpaceReader.space(store).specials.size == 1)
    }
}
