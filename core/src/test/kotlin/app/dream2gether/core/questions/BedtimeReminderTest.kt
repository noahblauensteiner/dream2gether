package app.dream2gether.core.questions

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BedtimeReminderTest {
    private val at = LocalTime(22, 30)

    @Test
    fun `rings tonight if still ahead, else tomorrow`() {
        assertEquals(LocalDateTime(2026, 12, 9, 22, 30), BedtimeReminder.nextAt(LocalDateTime(2026, 12, 9, 20, 0), at))
        assertEquals(LocalDateTime(2026, 12, 10, 22, 30), BedtimeReminder.nextAt(LocalDateTime(2026, 12, 9, 22, 30), at))
        assertEquals(LocalDateTime(2027, 1, 1, 22, 30), BedtimeReminder.nextAt(LocalDateTime(2026, 12, 31, 23, 0), at))
    }

    @Test
    fun `skips an evening already recorded`() {
        val evening = LocalDate(2026, 12, 9)
        assertFalse(BedtimeReminder.needed(evening, evening))
        assertTrue(BedtimeReminder.needed(LocalDate(2026, 12, 8), evening))
        assertTrue(BedtimeReminder.needed(null, evening))
    }

    @Test
    fun `steps a quarter hour round the clock`() {
        assertEquals(LocalTime(22, 45), BedtimeReminder.step(at, 1))
        assertEquals(LocalTime(22, 0), BedtimeReminder.step(at, -2))
        assertEquals(LocalTime(0, 15), BedtimeReminder.step(LocalTime(23, 45), 2))
        assertEquals(LocalTime(23, 45), BedtimeReminder.step(LocalTime(0, 0), -1))
    }

    @Test
    fun `labels and parses`() {
        assertEquals("22:30", BedtimeReminder.label(at))
        assertEquals("07:05", BedtimeReminder.label(LocalTime(7, 5)))
        assertEquals(at, BedtimeReminder.parse("22:30"))
        assertNull(BedtimeReminder.parse("late"))
        assertNull(BedtimeReminder.parse(null))
    }
}
