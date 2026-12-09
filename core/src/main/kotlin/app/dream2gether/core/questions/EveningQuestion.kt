package app.dream2gether.core.questions

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * A day of the year that gets its own question (B-501), stored in `space.md` as
 * `special_days: ["06-14 Our anniversary", "03-02 Kim's birthday | What made you feel celebrated?"]`.
 * Text after `|` is your own question for that day.
 */
data class SpecialDay(val month: Int, val day: Int, val label: String, val question: String? = null) {
    init {
        require(month in 1..12 && day in 1..DAYS[month - 1]) { "Not a day of the year: $month-$day" }
        require(label.isNotBlank()) { "A special day needs a name" }
    }

    fun matches(date: LocalDate) = date.month.ordinal + 1 == month && date.day == day

    /** As it's stored: `06-14 Our anniversary` (plus ` | question`). */
    override fun toString() = "%02d-%02d %s".format(month, day, label) + (question?.let { " | $it" } ?: "")

    companion object {
        /** Longest each month gets (29 Feb counts: it comes round every four years). */
        private val DAYS = listOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

        private val FORM = Regex("""^(\d{1,2})-(\d{1,2})\s+([^|]+?)\s*(?:\|\s*(.+?)\s*)?$""")

        /** `06-14 Our anniversary`, or null when it isn't one. */
        fun parse(text: String): SpecialDay? {
            val m = FORM.matchEntire(text.trim()) ?: return null
            val (month, day, label, question) = m.destructured
            return runCatching { SpecialDay(month.toInt(), day.toInt(), label.trim(), question.ifBlank { null }) }.getOrNull()
        }
    }
}

/**
 * Tonight's question (docs/concept.md#evening-questions). It depends only on the evening's date
 * and the space's special days, so both phones (and the Mac) ask the same thing on the same night.
 */
object EveningQuestion {
    enum class Kind { DEFAULT, BANK, SUNDAY, MONTH_END, SPECIAL }

    data class Question(val text: String, val kind: Kind, val label: String? = null)

    const val DEFAULT = "What was your favourite moment today?"
    const val SUNDAY = "What was your favourite moment of the weekend?"
    const val MONTH_END = "What was your moment of the month?"

    /** Every [BANK_EVERY]th night asks something from the bank, so it doesn't get stale. */
    const val BANK_EVERY = 4

    val BANK = listOf(
        "What made you laugh today?",
        "What's a small thing I did today that you liked?",
        "What was the best thing you ate today?",
        "Which moment from today would you replay?",
        "What surprised you today?",
        "What are you proud of today?",
        "A smell, sound or taste from today you want to remember?",
        "Where did you feel most like yourself today?",
        "What's something we should do again?",
        "What are you looking forward to this week?",
        "What was the coziest moment of the week?",
        "Who made your day better today?",
        "What did you learn today?",
        "What would today's title be if it were a movie?",
        "Which moment today felt like \"us\"?",
    )

    /** A fixed shuffle, so the bank cycles through every question before one comes back. */
    private val ORDER = listOf(3, 11, 0, 7, 14, 5, 9, 1, 12, 6, 2, 10, 13, 4, 8)

    fun forEvening(evening: LocalDate, specials: List<SpecialDay> = emptyList()): Question {
        specials.firstOrNull { it.matches(evening) }?.let { s -> return Question(s.question ?: specialQuestion(s.label), Kind.SPECIAL, s.label) }
        if (evening.plus(DatePeriod(days = 1)).month != evening.month) return Question(MONTH_END, Kind.MONTH_END)
        if (evening.dayOfWeek == DayOfWeek.SUNDAY) return Question(SUNDAY, Kind.SUNDAY)
        val n = evening.toEpochDays()
        if (Math.floorMod(n, BANK_EVERY.toLong()) == 0L) {
            val turn = Math.floorDiv(n, BANK_EVERY.toLong())
            return Question(BANK[ORDER[Math.floorMod(turn, ORDER.size.toLong()).toInt()]], Kind.BANK)
        }
        return Question(DEFAULT, Kind.DEFAULT)
    }

    /** "Another one": the next bank question after [current], round and round. */
    fun another(current: String): String {
        val i = ORDER.indexOfFirst { BANK[it] == current }
        return BANK[ORDER[if (i < 0) 0 else (i + 1) % ORDER.size]]
    }

    private fun specialQuestion(label: String): String =
        if (label.contains("birthday", ignoreCase = true)) "🎂 $label! What was the best part of the day?"
        else "🎉 $label! Favourite memory of us from this past year?"
}
