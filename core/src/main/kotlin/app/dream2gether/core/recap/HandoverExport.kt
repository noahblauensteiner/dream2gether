package app.dream2gether.core.recap

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Fingerprint
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.MonthNote
import app.dream2gether.core.notes.MonthPage
import app.dream2gether.core.notes.shortDay
import app.dream2gether.core.space.HearIt
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Renders a month into the journal handover bundle (B-404, docs/journal-handover-format.md):
 * `fav-moments-YYYY-MM.md` plus the photos and voice clips it links to. This is the one thing
 * meant to leave the space, so private moments never get in, and full nights and transcripts
 * stay home. The caller copies the files and cuts the clips (ffmpeg on the Mac, MediaMuxer on
 * the phone) and zips the folder.
 */
class HandoverExport(private val store: SpaceStore, private val now: () -> String) {
    /** A photo to copy from the space into the bundle. */
    data class PhotoCopy(val from: String, val to: String)

    /** A stretch of a night's recording to cut into its own file. */
    data class Clip(val from: String, val fromMs: Long, val toMs: Long, val to: String)

    data class Bundle(val folder: String, val markdownFile: String, val markdown: String, val photos: List<PhotoCopy>, val clips: List<Clip>)

    fun build(period: YearMonthKey, voiceClips: Boolean = true): Bundle {
        val space = SpaceReader.space(store)
        val nights = SpaceReader.nights(store)
        val stats = MonthStats.compute(period, nights, SpaceReader.moments(store))
        val page = store.readText(SpaceLayout.monthNote(period.toString()))?.let { runCatching { MonthNote.read(it) }.getOrNull() }
        val nightById = nights.associateBy { it.id }
        val folder = "fav-moments-$period"

        val photos = mutableListOf<PhotoCopy>()
        val clips = mutableListOf<Clip>()
        val photoLinks = mutableMapOf<Moment, List<String>>()
        val clipLinks = mutableMapOf<Moment, Pair<String, Long>>()
        val used = mutableSetOf<String>()
        for (m in stats.moments) {
            // Two moments on one day with the same slug keep their id suffix to stay apart.
            val base = baseName(m).let { if (used.add(it)) it else "$it-${m.id.value.takeLast(4)}".also(used::add) }
            photoLinks[m] = m.photos.mapIndexedNotNull { i, name ->
                val from = SpaceLayout.photoPath(name) ?: return@mapIndexedNotNull null
                val to = "photos/$base-${i + 1}.${name.substringAfterLast('.', "jpg")}"
                photos += PhotoCopy(from, to)
                to
            }
            if (voiceClips) {
                val night = nightById[m.night] ?: continue
                val audio = night.audioFile ?: continue
                val w = HearIt.window(m, night.durationS * 1000L) ?: continue
                // Same container as the night's recording, so the clip is a plain cut (no re-encode).
                val ext = audio.substringAfterLast('.', "m4a")
                val to = "audio/$base.$ext"
                clips += Clip(SpaceLayout.audio(night.id, ext), w.fromMs, w.toMs, to)
                clipLinks[m] = to to (w.toMs - w.fromMs)
            }
        }

        val md = render(period, space, stats, page, photoLinks, clipLinks, nights.filter { DateRef.eveningOf(it.recordedAt) in period })
        return Bundle(folder, "$folder.md", md, photos, clips)
    }

    private fun render(
        period: YearMonthKey,
        space: Space,
        stats: MonthStats,
        page: MonthPage?,
        photoLinks: Map<Moment, List<String>>,
        clipLinks: Map<Moment, Pair<String, Long>>,
        nights: List<app.dream2gether.core.model.Night>,
    ): String {
        val a = space.members.getOrNull(0)
        val b = space.members.getOrNull(1)
        val title = page?.title?.takeIf { it.isNotBlank() } ?: "${period.name} ${period.year}"
        val emoji = page?.emoji?.takeIf { it.isNotBlank() } ?: "🌙"
        val edited = page != null && page.generatedHash != Fingerprint.of(page.title, page.emoji, page.journal)
        val who = stats.moments.groupingBy {
            when (it.who) { a?.id -> "a"; b?.id -> "b"; else -> "both" }
        }.eachCount()
        val photoCount = photoLinks.values.sumOf { it.size }

        val sb = StringBuilder()
        sb.append("---\n")
        sb.append("schema: dream2gether/journal-handover@1\n")
        sb.append("type: monthly\n")
        sb.append("period: $period\n")
        sb.append("title: ${q(title)}\n")
        sb.append("emoji: $emoji\n")
        sb.append("couple: { a: ${q(a?.name ?: "")}, b: ${q(b?.name ?: "")} }\n")
        sb.append("language: ${space.language}\n")
        sb.append("timezone: ${space.timezone}\n")
        sb.append("generated_at: ${now()}\n")
        sb.append("journal_edited: $edited\n")
        sb.append("stats:\n")
        sb.append("  nights_recorded: ${stats.nightsRecorded}\n")
        sb.append("  moments_in_journal: ${stats.moments.size}\n")
        sb.append("  moments_private: ${stats.privateCount}\n")
        sb.append("  longest_streak_nights: ${stats.longestStreak}\n")
        sb.append("  photos: $photoCount\n")
        sb.append("  voice_clips: ${clipLinks.size}\n")
        sb.append("  categories: {${stats.categories.joinToString(",") { " ${it.first.key}: ${it.second}" }} }\n")
        sb.append("  who: { both: ${who["both"] ?: 0}, a: ${who["a"] ?: 0}, b: ${who["b"] ?: 0} }\n")
        sb.append("  top_people: [${stats.people.take(3).joinToString(", ") { "{ name: ${q(it.first)}, count: ${it.second} }" }}]\n")
        sb.append("  top_places: [${stats.places.take(3).joinToString(", ") { "{ name: ${q(it.first)}, count: ${it.second} }" }}]\n")
        sb.append("  firsts: [${stats.firsts.joinToString(", ") { it.id.value }}]\n")
        sb.append("---\n\n")

        sb.append("# $emoji $title\n\n")
        val couple = listOfNotNull(a?.name, b?.name).joinToString(" & ")
        sb.append("*$couple · ${period.name} ${period.year} · ${plural(stats.moments.size, "favourite moment")} from ${plural(stats.nightsRecorded, "night")}*\n\n")

        sb.append("## Journal\n\n")
        sb.append((page?.journal?.trim()?.takeIf { it.isNotEmpty() } ?: "_No journal yet: run `d2g recap $period` on the Mac._")).append("\n\n")

        if (stats.starred.isNotEmpty()) {
            sb.append("## Highlights\n\n")
            stats.starred.forEachIndexed { i, m ->
                sb.append("${i + 1}. ${m.emoji} **${m.title}**").append(if (i == 0) " (moment of the month)" else "").append('\n')
            }
            sb.append('\n')
        }

        sb.append("## Moments\n\n")
        stats.moments.groupBy { MonthStats.mondayOf(MonthStats.dayOf(it)) }.toSortedMap(compareBy { it.toEpochDays() }).forEach { (monday, ms) ->
            sb.append("### Week ${MonthStats.isoWeek(monday)} · ${weekSpan(monday)}\n\n")
            for (m in ms) moment(sb, m, space, photoLinks[m].orEmpty(), clipLinks[m])
        }

        sb.append("## The month in numbers\n\n")
        val streak = if (stats.longestStreak > 1 && stats.streakFrom != null && stats.streakTo != null)
            ", longest streak **${stats.longestStreak} nights** (${span(stats.streakFrom, stats.streakTo)})" else ""
        sb.append("- 🌙 **${plural(stats.nightsRecorded, "night")}** recorded$streak\n")
        val kept = if (stats.privateCount > 0) " (+${stats.privateCount} kept private)" else ""
        sb.append("- ✨ **${plural(stats.moments.size, "moment")}** in the journal$kept\n")
        if (stats.categories.isNotEmpty()) {
            sb.append("- 🥇 Podium: ${stats.categories.take(3).joinToString(" · ") { "${it.first.emoji} ${it.first.label.lowercase()} (${it.second})" }}\n")
        }
        if (stats.people.isNotEmpty()) sb.append("- 👯 Starring: ${stats.people.take(3).joinToString(", ") { "**${it.first}** (${it.second}×)" }}\n")
        if (stats.firsts.isNotEmpty()) sb.append("- 🆕 Firsts: ${stats.firsts.joinToString(", ") { it.title }}\n")
        sb.append("- 📷 **${plural(photoCount, "photo")}** · 🔊 **${plural(clipLinks.size, "voice clip")}**\n")
        stats.quote?.let { (_, text) -> sb.append("- 💬 Quote of the month: *\"$text\"*\n") }
        sb.append('\n')

        val dreams = nights.sortedBy { it.recordedAt }.flatMap { n -> n.dreams.map { it.text to DateRef.eveningOf(n.recordedAt) } }
            .distinctBy { it.first.lowercase() }
        if (dreams.isNotEmpty()) {
            sb.append("## Dream list\n\n")
            dreams.forEach { (text, on) -> sb.append("- 💭 $text (added ${on.day} ${MONTHS[on.month.ordinal]})\n") }
            sb.append('\n')
        }

        sb.append("## Album plan\n\n```yaml\nalbum:\n")
        sb.append("  title: ${q("Fav moments · ${period.name} ${period.year}")}\n")
        sb.append("  description: ${q(title)}\n")
        val cover = stats.starred.firstNotNullOfOrNull { photoLinks[it]?.firstOrNull() } ?: photoLinks.values.firstNotNullOfOrNull { it.firstOrNull() }
        cover?.let { sb.append("  cover: $it\n") }
        sb.append("  items:\n")
        for (m in stats.moments) {
            val day = MonthStats.dayOf(m)
            val date = if (m.dateEnd != null && m.dateEnd != day) "{ from: $day, to: ${m.dateEnd} }" else "$day"
            val pics = photoLinks[m].orEmpty()
            val want = if (pics.isEmpty()) {
                val hints = m.photoHint?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
                ", want_photo: ${hints.isNotEmpty()}" + if (hints.isNotEmpty()) ", search_hints: [${hints.joinToString(", ") { q(it) }}]" else ""
            } else ""
            sb.append("    - { moment: ${m.id.value}, date: $date, photos: [${pics.joinToString(", ")}]$want }\n")
        }
        sb.append("```\n")
        return sb.toString()
    }

    private fun moment(sb: StringBuilder, m: Moment, space: Space, photos: List<String>, clip: Pair<String, Long>?) {
        sb.append("#### ${m.emoji} ${m.title}\n")
        sb.append("<!-- moment: ${m.id.value} -->\n")
        val whoName = if (m.who == Moment.WHO_BOTH) "both" else space.member(m.who)?.name ?: m.who
        val tags = buildString {
            append(m.categories.joinToString(", ") { it.key }.ifEmpty { "–" })
            if (m.firstTime) append(" · ✨ first time")
            if (m.star) append(" · ⭐")
        }
        sb.append("**When** ${whenText(m)} · **Where** ${m.places.joinToString(", ").ifEmpty { "–" }} · **Who** $whoName · **Tags** $tags\n\n")
        if (m.story.isNotBlank()) sb.append(m.story.trim()).append("\n\n")
        m.quote?.let { sb.append("> \"$it\"\n\n") }
        clip?.let { (file, ms) -> sb.append("🔊 [Hear it (${minSec(ms)})]($file)\n\n") }
        if (photos.isNotEmpty()) {
            photos.forEach { sb.append("![${m.title}]($it)\n") }
            sb.append('\n')
        } else {
            sb.append(m.photoHint?.takeIf { it.isNotBlank() }?.let { "_No photo yet · hint: ${it}_" } ?: "_No photo yet_").append("\n\n")
        }
    }

    private fun whenText(m: Moment): String {
        val d = m.date ?: return "– (told ${shortDay(MonthStats.dayOf(m))})"
        val end = m.dateEnd
        return when {
            end != null && end != d -> "around ${span(d, end)} (approx.)"
            m.dateConfidence == DateConfidence.APPROX -> "around ${shortDay(d)} (approx.)"
            else -> shortDay(d)
        }
    }

    /** `5–11 Oct`, or `28 Sep – 4 Oct` across months. */
    private fun weekSpan(monday: LocalDate) = span(monday, monday.plus(DatePeriod(days = 6)))

    private fun span(from: LocalDate, to: LocalDate) =
        if (from.month == to.month) "${from.day}–${to.day} ${MONTHS[to.month.ordinal]}"
        else "${from.day} ${MONTHS[from.month.ordinal]} – ${to.day} ${MONTHS[to.month.ordinal]}"

    private fun minSec(ms: Long): String {
        val s = (ms + 500) / 1000
        return "${s / 60}:%02d".format(s % 60)
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    /** YAML double-quoted string. */
    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    companion object {
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        /** `{happened_on}-{slug}` (`2026-10-07-ramen`): the bundle's file names. Follows an edited date. */
        fun baseName(m: Moment): String = "${MonthStats.dayOf(m)}-${m.id.value.substring(13).substringBeforeLast('-')}"
    }
}
