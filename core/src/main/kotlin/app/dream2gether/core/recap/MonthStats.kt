package app.dream2gether.core.recap

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.Category
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.Night
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** A calendar month, e.g. `2026-10`. */
data class YearMonthKey(val year: Int, val month: Int) {
    init {
        require(month in 1..12) { "Month must be 1..12: $month" }
    }

    val first: LocalDate get() = LocalDate(year, month, 1)
    val last: LocalDate get() = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
    val name: String get() = Month(month).name.lowercase().replaceFirstChar { it.uppercase() }

    operator fun contains(date: LocalDate) = date.year == year && date.month.ordinal + 1 == month

    override fun toString() = "%04d-%02d".format(year, month)

    companion object {
        fun parse(text: String): YearMonthKey {
            val m = Regex("""(\d{4})-(\d{2})""").matchEntire(text.trim()) ?: throw IllegalArgumentException("Not a month: $text (use YYYY-MM)")
            return YearMonthKey(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }

        fun of(date: LocalDate) = YearMonthKey(date.year, date.month.ordinal + 1)
    }
}

/**
 * Everything the month page shows that's counted rather than written: always computed in code,
 * never by the model. Private moments are left out of everything except [privateCount].
 */
data class MonthStats(
    val period: YearMonthKey,
    val nightsRecorded: Int,
    val longestStreak: Int,
    val streakFrom: LocalDate?,
    val streakTo: LocalDate?,
    /** Public moments of the month, oldest first. */
    val moments: List<Moment>,
    val privateCount: Int,
    val categories: List<Pair<Category, Int>>,
    val people: List<Pair<String, Int>>,
    val places: List<Pair<String, Int>>,
    val firsts: List<Moment>,
    val starred: List<Moment>,
    val photos: Int,
    val quote: Pair<Moment, String>?,
    /** Day of month → emoji of its first moment. */
    val momentDays: Map<Int, String>,
    /** Days of month with a recording. */
    val nightDays: Set<Int>,
) {
    companion object {
        private val HOME = setOf("home", "at home")

        fun compute(period: YearMonthKey, nights: List<Night>, moments: List<Moment>): MonthStats {
            val evenings = nights.map { DateRef.eveningOf(it.recordedAt) }.filter { it in period }.toSortedSet()
            val inMonth = moments.filter { dayOf(it) in period }.sortedWith(compareBy({ dayOf(it) }, { it.id.value }))
            val public = inMonth.filter { !it.private }

            var best = 0
            var bestFrom: LocalDate? = null
            var bestTo: LocalDate? = null
            var runStart: LocalDate? = null
            var prev: LocalDate? = null
            for (d in evenings) {
                runStart = if (prev != null && prev.plus(DatePeriod(days = 1)) == d) runStart else d
                val length = (d.toEpochDays() - runStart!!.toEpochDays()).toInt() + 1
                if (length > best) { best = length; bestFrom = runStart; bestTo = d }
                prev = d
            }

            return MonthStats(
                period = period,
                nightsRecorded = evenings.size,
                longestStreak = best,
                streakFrom = bestFrom,
                streakTo = bestTo,
                moments = public,
                privateCount = inMonth.size - public.size,
                categories = counted(public.flatMap { it.categories }).sortedWith(compareBy({ -it.second }, { it.first.ordinal })),
                people = counted(public.flatMap { it.people }).sortedByDescending { it.second },
                places = counted(public.flatMap { it.places }.filter { it.lowercase() !in HOME }).sortedByDescending { it.second },
                firsts = public.filter { it.firstTime },
                starred = public.filter { it.star },
                photos = public.sumOf { it.photos.size },
                quote = (public.filter { it.star } + public).firstNotNullOfOrNull { m -> m.quote?.let { m to it } },
                momentDays = public.groupBy { dayOf(it).day }.mapValues { (_, ms) -> ms.first().emoji },
                nightDays = evenings.map { it.day }.toSet(),
            )
        }

        /** The moment's own date; for unknown dates, the date in its id (the evening it was told). */
        fun dayOf(m: Moment): LocalDate = m.date ?: LocalDate.parse(m.id.value.substring(2, 12))

        private fun <T> counted(items: List<T>): List<Pair<T, Int>> =
            items.groupingBy { it }.eachCount().map { it.key to it.value }

        /** ISO-8601 week number (weeks start on Monday; week 1 holds the year's first Thursday). */
        fun isoWeek(date: LocalDate): Int {
            val thursday = date.plus(DatePeriod(days = DayOfWeek.THURSDAY.ordinal - date.dayOfWeek.ordinal))
            return (thursday.dayOfYear - 1) / 7 + 1
        }

        fun mondayOf(date: LocalDate): LocalDate = date.minus(DatePeriod(days = date.dayOfWeek.ordinal))
    }
}
