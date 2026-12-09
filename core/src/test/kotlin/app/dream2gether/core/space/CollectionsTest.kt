package app.dream2gether.core.space

import app.dream2gether.core.model.CollectionKind
import app.dream2gether.core.model.MomentId
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class CollectionsTest {
    private val ramen = MomentId("m-2026-10-07-ramen-n9qe")
    private val storm = MomentId("m-2026-10-17-storm-t3ob")
    private val goat = MomentId("m-2026-10-20-goat-x1aa")

    @Test
    fun `create, add, reorder and remove, all in the note`() {
        val store = InMemorySpaceStore()
        val c = Collections(store)
        val food = c.create("🍝 Best food of 2026")
        assertEquals("best-food-of-2026", food.fileName)
        assertEquals("best-food-of-2026-2", c.create("Best food of 2026!").fileName, "never overwrites")

        c.add(food.fileName, ramen)
        c.add(food.fileName, storm)
        c.add(food.fileName, goat)
        c.add(food.fileName, ramen)
        assertEquals(listOf(ramen, storm, goat), c.get(food.fileName).moments)

        c.move(food.fileName, goat, -1)
        assertEquals(listOf(ramen, goat, storm), c.get(food.fileName).moments)
        c.move(food.fileName, ramen, -1)
        assertEquals(listOf(ramen, goat, storm), c.get(food.fileName).moments, "already at the top")

        c.remove(food.fileName, goat)
        val note = store.readText(SpaceLayout.collection(food.fileName))!!
        assertContains(note, "![[${ramen.value}]]\n![[${storm.value}]]")
        assertEquals(listOf(food.fileName), c.containing(storm).map { it.fileName })
    }

    @Test
    fun `lists collections by title and canvases next to them`() {
        val store = InMemorySpaceStore()
        val c = Collections(store)
        c.create("Zoo days", CollectionKind.PROJECT)
        c.create("Autumn", CollectionKind.ARTWORK)
        store.writeText("collections/october-board.canvas", "{}")
        assertEquals(listOf("Autumn", "Zoo days"), c.list().map { it.title })
        assertEquals(listOf("collections/october-board.canvas"), c.canvases())
    }
}
