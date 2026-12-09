package app.dream2gether.core.backup

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * The gentle monthly nudge to make an encrypted backup (B-405b). Per device: it only knows about
 * backups made here, so the card also has "Already did" for one made on the Mac.
 */
object BackupReminder {
    const val EVERY_DAYS = 30
    const val SNOOZE_DAYS = 7

    /** A brand-new space has nothing worth backing up yet: wait for a few nights. */
    const val FIRST_AFTER_NIGHTS = 5

    fun due(last: LocalDate?, snoozedUntil: LocalDate?, nights: Int, today: LocalDate): Boolean {
        if (snoozedUntil != null && today < snoozedUntil) return false
        return if (last == null) nights >= FIRST_AFTER_NIGHTS else daysSince(last, today) >= EVERY_DAYS
    }

    fun snoozeUntil(today: LocalDate): LocalDate = today.plus(DatePeriod(days = SNOOZE_DAYS))

    /** "Last backup: 34 days ago (6 Nov)". */
    fun label(last: LocalDate?, today: LocalDate): String {
        if (last == null) return "No backup yet"
        return when (val d = daysSince(last, today)) {
            0 -> "Last backup: today"
            1 -> "Last backup: yesterday"
            else -> "Last backup: $d days ago (${last.day} ${MONTHS[last.month.ordinal]})"
        }
    }

    private fun daysSince(last: LocalDate, today: LocalDate) = (today.toEpochDays() - last.toEpochDays()).toInt().coerceAtLeast(0)

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
}
