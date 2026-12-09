package app.dream2gether.core.space

import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LastNightTest {
    private fun row(id: String, evening: LocalDate, status: NightStatus, moments: List<String> = emptyList()) =
        NightRow(NightId(id), "day", "23:00", 5, "Noah", status, moments, 10, null, evening = evening)

    private val dec9 = LocalDate(2026, 12, 9)

    @Test
    fun `in the morning it's last night, with every recording of that evening`() {
        val nights = listOf(
            row("s-2026-12-09-2300-noah", dec9, NightStatus.EXTRACTED, listOf("🍜 Ramen from scratch")),
            row("s-2026-12-10-0040-kim", dec9, NightStatus.EXTRACTED, listOf("🏞️ Frosty walk", "😂 The goat")),
            row("s-2026-12-08-2300-noah", LocalDate(2026, 12, 8), NightStatus.EXTRACTED, listOf("🎬 Old film")),
        )
        val card = LastNight.of(nights, LocalDateTime(2026, 12, 10, 7, 30))!!
        assertEquals("Last night · Wed 9 Dec", card.title)
        assertEquals(listOf("🍜 Ramen from scratch", "🏞️ Frosty walk", "😂 The goat"), card.moments)
        assertNull(card.note)
        assertEquals("🌙 Last night: 3 favourite moments", card.headline)
    }

    @Test
    fun `after midnight it's still tonight`() {
        val nights = listOf(row("s-2026-12-09-2300-noah", dec9, NightStatus.RECORDED))
        val card = LastNight.of(nights, LocalDateTime(2026, 12, 10, 1, 15))!!
        assertEquals("Tonight · Wed 9 Dec", card.title)
        assertEquals(LastNight.STILL_PROCESSING, card.note)
    }

    @Test
    fun `failures and empty nights say so`() {
        val morning = LocalDateTime(2026, 12, 10, 8, 0)
        assertEquals(LastNight.FAILED, LastNight.of(listOf(row("s-2026-12-09-2300-noah", dec9, NightStatus.FAILED), row("s-2026-12-09-2340-kim", dec9, NightStatus.TRANSCRIBED)), morning)!!.note)
        assertEquals(LastNight.NO_MOMENTS, LastNight.of(listOf(row("s-2026-12-09-2300-noah", dec9, NightStatus.EXTRACTED)), morning)!!.note)
    }

    @Test
    fun `no card for older nights or an empty space`() {
        assertNull(LastNight.of(listOf(row("s-2026-12-09-2300-noah", dec9, NightStatus.EXTRACTED, listOf("🍜 Ramen"))), LocalDateTime(2026, 12, 11, 8, 0)))
        assertNull(LastNight.of(emptyList(), LocalDateTime(2026, 12, 11, 8, 0)))
    }
}
