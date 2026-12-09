package app.dream2gether.core.questions

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** The opt-in bedtime nudge (B-502): when it rings next, and whether tonight still needs it. */
object BedtimeReminder {
    val DEFAULT: LocalTime = LocalTime(22, 30)
    const val STEP_MINUTES = 15

    /** The next time [at] comes round after [now] (today if it's still ahead, else tomorrow). */
    fun nextAt(now: LocalDateTime, at: LocalTime): LocalDateTime {
        val today = now.date.atTime(at)
        return if (today > now) today else now.date.plus(DatePeriod(days = 1)).atTime(at)
    }

    /** Skip the nudge on an evening this phone already recorded. */
    fun needed(lastRecordedEvening: LocalDate?, evening: LocalDate): Boolean = lastRecordedEvening != evening

    /** [at] moved by [steps] × 15 minutes, round the clock. */
    fun step(at: LocalTime, steps: Int): LocalTime {
        val minutes = Math.floorMod(at.hour * 60 + at.minute + steps * STEP_MINUTES, 24 * 60)
        return LocalTime(minutes / 60, minutes % 60)
    }

    fun label(at: LocalTime) = "%02d:%02d".format(at.hour, at.minute)

    fun parse(text: String?): LocalTime? = text?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
}
