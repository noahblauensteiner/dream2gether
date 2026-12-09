package app.dream2gether.core.recap

import app.dream2gether.core.notes.MonthPage
import app.dream2gether.core.notes.shortDay

/**
 * "October Wrapped" (B-403): the month as a few tap-through pages, from the same numbers and
 * journal as the month note. Fun, not a report: pages with nothing to show are left out, and
 * private moments were never counted.
 */
object WrappedStory {
    data class Page(val emoji: String, val headline: String, val lines: List<String> = emptyList())

    /** [page] is the month note's words, if `d2g recap` (or the phone) wrote one. */
    fun pages(stats: MonthStats, page: MonthPage?): List<Page> {
        val month = stats.period.name
        val n = stats.moments.size
        val out = mutableListOf<Page>()
        out += Page(
            page?.emoji ?: "🌙",
            page?.title?.takeIf { it.isNotBlank() } ?: "$month Wrapped",
            listOf("${plural(n, "favourite moment")} · ${plural(stats.nightsRecorded, "night")} of talking"),
        )
        if (stats.nightsRecorded > 0) {
            val streak = if (stats.longestStreak > 1 && stats.streakFrom != null && stats.streakTo != null) {
                "Longest streak: ${stats.longestStreak} nights in a row (${shortDay(stats.streakFrom)} – ${shortDay(stats.streakTo)})"
            } else null
            out += Page("🗓️", "You talked ${plural(stats.nightsRecorded, "night")} in $month", listOfNotNull(streak))
        }
        if (stats.categories.isNotEmpty()) {
            val medals = listOf("🥇", "🥈", "🥉")
            out += Page("🏆", "What $month was about", stats.categories.take(3).mapIndexed { i, (c, count) -> "${medals[i]} ${c.emoji} ${c.label} · $count" })
        }
        if (stats.firsts.isNotEmpty()) out += Page("✨", "First times", stats.firsts.take(5).map { "${it.emoji} ${it.title}" })
        val cast = stats.people.take(3).map { (who, c) -> "👤 $who · ${plural(c, "moment")}" } +
            stats.places.take(3).map { (where, c) -> "📍 $where · ${plural(c, "moment")}" }
        if (cast.isNotEmpty()) out += Page("🎭", "The cast and the places", cast)
        if (stats.starred.isNotEmpty()) out += Page("⭐", "Your favourites", stats.starred.take(5).map { "${it.emoji} ${it.title}" })
        stats.quote?.let { (m, q) -> out += Page("💬", "“$q”", listOf("— ${m.emoji} ${m.title}")) }
        page?.journal?.trim()?.takeIf { it.isNotEmpty() }?.let { out += Page("📖", "The journal", it.split(Regex("\n\\s*\n")).map(String::trim)) }
        if (stats.photos > 0) out += Page("📷", plural(stats.photos, "photo"), listOf("All in the moments, and in Obsidian."))
        out += Page("🌙", "See you next month", listOf(if (n == 0) "Press the button tonight and tell each other one favourite thing." else "Keep telling each other the good bits."))
        return out
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
