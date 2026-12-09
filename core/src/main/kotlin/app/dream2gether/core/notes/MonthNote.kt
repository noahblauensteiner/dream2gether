package app.dream2gether.core.notes

import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.NoteExtras
import app.dream2gether.core.model.Space
import app.dream2gether.core.recap.MonthStats
import app.dream2gether.core.recap.YearMonthKey
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** The words on a month page: the parts people may edit and the model may write. */
data class MonthPage(
    val period: YearMonthKey,
    val title: String,
    val emoji: String,
    val journal: String,
    /** Fingerprint of title, emoji and journal as generated; differs once someone edits them. */
    val generatedHash: String?,
    val llmModel: String? = null,
    val promptVersion: String? = null,
    val generatedAt: String? = null,
    val extras: NoteExtras = NoteExtras.NONE,
)

/**
 * Reads and writes month notes (`months/YYYY-MM.md`): the recap page in Obsidian. The numbers and
 * moment lists are regenerated on every run; only [MonthPage]'s words are read back.
 */
object MonthNote {
    const val SCHEMA = "dream2gether/month@1"
    private const val JOURNAL = "Journal"
    private val GENERATED_SECTIONS = setOf(JOURNAL, "Highlights", "Calendar", "The month in numbers", "Moments")
    private val KNOWN = setOf(
        "type", "schema", "period", "title", "emoji", "nights_recorded", "moments", "moments_private",
        "longest_streak_nights", "firsts", "photos", "top_categories", "generated_hash", "generated_at",
        "llm_model", "prompt_version", "tags",
    )
    private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun write(page: MonthPage, stats: MonthStats, space: Space): String {
        val fm = FrontMatterWriter()
            .string("type", "month")
            .string("schema", SCHEMA)
            .string("period", page.period.toString())
            .string("title", page.title)
            .string("emoji", page.emoji)
            .raw("nights_recorded", stats.nightsRecorded)
            .raw("moments", stats.moments.size)
            .raw("moments_private", stats.privateCount)
            .raw("longest_streak_nights", stats.longestStreak)
            .raw("firsts", stats.firsts.size)
            .raw("photos", stats.photos)
            .list("top_categories", stats.categories.take(3).map { it.first.key })
            .string("generated_hash", page.generatedHash)
            .raw("generated_at", page.generatedAt)
            .string("llm_model", page.llmModel)
            .string("prompt_version", page.promptVersion)
            .list("tags", listOf("month"))
        page.extras.properties.forEach { (k, v) -> fm.value(k, v) }

        val b = StringBuilder()
        val names = space.members.joinToString(" & ") { it.name }
        b.append("# ").append(page.emoji).append(' ').append(page.title).append("\n\n")
        b.append('*').append(names).append(" · ").append(page.period.name).append(' ').append(page.period.year)
            .append(" · ").append(plural(stats.moments.size, "favourite moment"))
            .append(" from ").append(plural(stats.nightsRecorded, "night")).append("*\n")

        b.append("\n## ").append(JOURNAL).append("\n\n").append(page.journal.trim()).append('\n')

        if (stats.starred.isNotEmpty()) {
            b.append("\n## Highlights\n\n")
            stats.starred.forEachIndexed { i, m -> b.append(i + 1).append(". ").append(link(m)).append(" · ").append(shortDay(MonthStats.dayOf(m))).append('\n') }
        }

        b.append("\n## Calendar\n\n").append(calendar(stats))
        b.append("\n## The month in numbers\n\n").append(numbers(stats))

        if (stats.moments.isNotEmpty()) {
            b.append("\n## Moments\n")
            stats.moments.groupBy { MonthStats.mondayOf(MonthStats.dayOf(it)) }.toSortedMap().forEach { (monday, ms) ->
                b.append("\n### Week ").append(MonthStats.isoWeek(monday)).append(" · ").append(weekSpan(monday)).append("\n\n")
                ms.forEach { b.append("![[").append(it.id.value).append("]]\n") }
            }
        }
        b.appendSections(page.extras.sections)
        return NoteFile.render(fm.build(), b.toString())
    }

    fun read(text: String): MonthPage {
        val note = NoteFile.parse(text)
        val fm = note.frontMatter
        val (_, sections) = splitSections(note.body)
        return MonthPage(
            period = YearMonthKey.parse(requireNotNull(fm.string("period")) { "Month note without period" }),
            title = fm.string("title").orEmpty(),
            emoji = fm.string("emoji").orEmpty(),
            journal = sections.firstOrNull { it.heading == JOURNAL }?.content?.trim().orEmpty(),
            generatedHash = fm.string("generated_hash"),
            llmModel = fm.string("llm_model"),
            promptVersion = fm.string("prompt_version"),
            generatedAt = fm.string("generated_at"),
            extras = NoteExtras(properties = fm.extras(KNOWN), sections = sections.filter { it.heading !in GENERATED_SECTIONS }),
        )
    }

    /** Monday-first grid; each day shows its first moment's emoji, or 🌙 if only a night was recorded. */
    private fun calendar(s: MonthStats): String {
        val b = StringBuilder("| ").append(WEEKDAYS.joinToString(" | ")).append(" |\n")
        b.append("|").append(":-:|".repeat(7)).append('\n')
        val first = s.period.first
        val cells = MutableList(first.dayOfWeek.ordinal) { "" }
        for (day in 1..s.period.last.day) {
            cells += when {
                day in s.momentDays -> "$day ${s.momentDays[day]}"
                day in s.nightDays -> "$day 🌙"
                else -> "$day"
            }
        }
        while (cells.size % 7 != 0) cells += ""
        cells.chunked(7).forEach { week -> b.append("| ").append(week.joinToString(" | ")).append(" |\n") }
        return b.toString()
    }

    private fun numbers(s: MonthStats): String {
        val b = StringBuilder()
        b.append("- 🌙 **").append(plural(s.nightsRecorded, "night")).append("** recorded")
        if (s.longestStreak > 1) {
            b.append(" · longest streak **").append(s.longestStreak).append(" nights** (")
                .append(span(s.streakFrom!!, s.streakTo!!)).append(')')
        }
        b.append('\n')
        b.append("- ✨ **").append(plural(s.moments.size, "moment")).append("**")
        if (s.privateCount > 0) b.append(" (+").append(s.privateCount).append(" kept private)")
        b.append('\n')
        if (s.categories.isNotEmpty()) {
            b.append("- 🥇 Podium: ").append(s.categories.take(3).joinToString(" · ") { (c, n) -> "${c.emoji} ${c.label} ($n)" }).append('\n')
        }
        top(s.people)?.let { b.append("- 👯 Starring: ").append(it).append('\n') }
        top(s.places)?.let { b.append("- 📍 Your spot: ").append(it).append('\n') }
        if (s.firsts.isNotEmpty()) b.append("- 🆕 Firsts: ").append(s.firsts.joinToString(", ") { it.title }).append('\n')
        if (s.photos > 0) b.append("- 📷 **").append(plural(s.photos, "photo")).append("**\n")
        s.quote?.let { (m, q) -> b.append("- 💬 Quote of the month: *\"").append(q).append("\"* (").append(m.title).append(")\n") }
        return b.toString()
    }

    /** The most mentioned name(s), only when someone or somewhere came up more than once. */
    private fun top(counts: List<Pair<String, Int>>): String? {
        val best = counts.firstOrNull()?.second ?: return null
        if (best < 2) return null
        return counts.filter { it.second == best }.take(2).joinToString(" & ") { "**${it.first}**" } + " (${best}×)"
    }

    private fun link(m: Moment) = "${m.emoji} [[${m.id.value}|${m.title}]]"

    private fun weekSpan(monday: LocalDate) = span(monday, monday.plus(DatePeriod(days = 6)))

    /** `14–18 Oct`, or `28 Sep – 4 Oct` across months. */
    private fun span(from: LocalDate, to: LocalDate): String {
        val fromMonth = shortDay(from).substringAfterLast(' ')
        val toMonth = shortDay(to).substringAfterLast(' ')
        return if (fromMonth == toMonth) "${from.day}–${to.day} $toMonth" else "${from.day} $fromMonth – ${to.day} $toMonth"
    }

    private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

}
