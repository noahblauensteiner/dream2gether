package app.dream2gether.core.space

import app.dream2gether.core.model.NightStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NightListTest {
    @Test
    fun `rows are newest first with names, times and moments`() {
        val store = InMemorySpaceStore()
        DemoSpace.create(store)
        val rows = NightList.build(store)
        assertEquals(12, rows.size)
        assertEquals("Sat 31 Oct", rows.first().day)
        assertEquals("Thu 1 Oct", rows.last().day)
        val ramen = rows.single { it.id.value == "s-2026-10-07-2250-sam" }
        assertEquals("22:50", ramen.time)
        assertEquals("Sam", ramen.recordedBy)
        assertEquals(NightStatus.EXTRACTED, ramen.status)
        assertEquals(listOf("🍜 Ramen from scratch"), ramen.moments)
        assertEquals(3, ramen.lines)
        assertEquals("audio/2026-10/s-2026-10-07-2250-sam.wav", ramen.audioPath)
        assertTrue(store.exists(ramen.audioPath!!))
    }

    @Test
    fun `empty space, and typed nights have no audio`() {
        val store = InMemorySpaceStore()
        assertEquals(emptyList(), NightList.build(store))
        DemoSpace.create(store)
        val text = store.readText("sessions/2026-10/s-2026-10-07-2250-sam.md")!!
        store.writeText("sessions/2026-10/s-2026-10-07-2250-sam.md", text.replace(Regex("audio: .*\\n"), "audio:\n").replace(Regex("!\\[\\[s-[^]]+wav]]\\n"), ""))
        assertNull(NightList.build(store).single { it.id.value == "s-2026-10-07-2250-sam" }.audioPath)
    }
}
