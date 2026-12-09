package app.dream2gether.core.backup

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupReminderTest {
    private val today = LocalDate(2026, 12, 9)

    @Test
    fun `waits for a few nights before the first nudge`() {
        assertFalse(BackupReminder.due(null, null, nights = 4, today = today))
        assertTrue(BackupReminder.due(null, null, nights = 5, today = today))
    }

    @Test
    fun `nudges a month after the last backup`() {
        assertFalse(BackupReminder.due(LocalDate(2026, 11, 10), null, 40, today))
        assertTrue(BackupReminder.due(LocalDate(2026, 11, 9), null, 40, today))
    }

    @Test
    fun `later means a week of quiet`() {
        val until = BackupReminder.snoozeUntil(today)
        assertEquals(LocalDate(2026, 12, 16), until)
        assertFalse(BackupReminder.due(null, until, 40, LocalDate(2026, 12, 15)))
        assertTrue(BackupReminder.due(null, until, 40, LocalDate(2026, 12, 16)))
    }

    @Test
    fun labels() {
        assertEquals("No backup yet", BackupReminder.label(null, today))
        assertEquals("Last backup: today", BackupReminder.label(today, today))
        assertEquals("Last backup: yesterday", BackupReminder.label(LocalDate(2026, 12, 8), today))
        assertEquals("Last backup: 33 days ago (6 Nov)", BackupReminder.label(LocalDate(2026, 11, 6), today))
    }
}
