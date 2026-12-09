package app.dream2gether.core.space

import app.dream2gether.core.space.ConflictCopies.Conflict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConflictCopiesTest {
    private val original = "moments/2026-12/m-2026-12-09-ramen-n9qe.md"
    private val copy = "moments/2026-12/m-2026-12-09-ramen-n9qe.sync-conflict-20261209-183412-ABCDEFG.md"

    private fun store() = InMemorySpaceStore().apply {
        writeText(original, "---\nstar: true\ntitle: Ramen\n---\nStory.\n")
        writeText(copy, "---\nstar: false\ntitle: Ramen\n---\nStory.\n\n> [!comment] Kim · 9 Dec\n> Yum\n")
        writeText("audio/2026-12/s-2026-12-09-2241-noah.m4a", "x")
    }

    @Test
    fun `finds the copy, its note and when it was saved`() {
        val found = ConflictCopies.find(store())
        assertEquals(listOf(Conflict(original, copy, "9 Dec 18:34", "ABCDEFG")), found)
        assertTrue(ConflictCopies.isCopy(copy))
        assertFalse(ConflictCopies.isCopy(original))
        assertEquals(
            listOf("− star: true", "+ star: false", "+ > [!comment] Kim · 9 Dec", "+ > Yum"),
            ConflictCopies.differences(store(), found.single()),
        )
    }

    @Test
    fun `keeping either side leaves one note`() {
        val keepHere = store()
        ConflictCopies.resolve(keepHere, ConflictCopies.find(keepHere).single(), keepCopy = false)
        assertNull(keepHere.readText(copy))
        assertTrue(keepHere.readText(original)!!.contains("star: true"))

        val keepThere = store()
        ConflictCopies.resolve(keepThere, ConflictCopies.find(keepThere).single(), keepCopy = true)
        assertNull(keepThere.readText(copy))
        assertTrue(keepThere.readText(original)!!.contains("[!comment] Kim"))
        assertEquals(emptyList(), ConflictCopies.find(keepThere))
    }

    @Test
    fun `readers skip conflict copies`() {
        val store = InMemorySpaceStore()
        store.writeText("collections/best-food.md", "---\ntype: collection\ntitle: Food\n---\n# Food\n")
        store.writeText("collections/best-food.sync-conflict-20261209-183412-ABCDEFG.md", "---\ntype: collection\ntitle: Food\n---\n# Food\n")
        assertEquals(listOf("best-food"), Collections(store).list().map { it.fileName })
    }
}
