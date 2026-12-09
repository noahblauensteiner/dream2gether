package app.dream2gether.core.space

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.notes.shortDay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus

/**
 * The morning card: what came out of last night. Several recordings on one evening count as one
 * night. Built from the nights list, so it's always what the files say.
 */
data class LastNight(
    val evening: LocalDate,
    /** `Last night · Wed 9 Dec`, or `Tonight · …` while it's still that evening. */
    val title: String,
    val moments: List<String>,
    /** What's still going on, if anything: processing, a failure, or no moments at all. */
    val note: String?,
    val nights: List<NightId>,
) {
    /** Notification heading: `🌙 Last night: 3 favourite moments`. */
    val headline: String
        get() = "🌙 ${title.substringBefore(" ·")}: " +
            if (moments.size == 1) "1 favourite moment" else "${moments.size} favourite moments"

    companion object {
        const val STILL_PROCESSING = "Still processing: leave the phone on the charger, or tap Process now."
        const val FAILED = "⚠️ Something went wrong with a recording: see the night below."
        const val NO_MOMENTS = "No favourite moments picked out this time. Still a nice chat 💬"

        /** The newest evening, if it was last night or is tonight; else null (no stale cards). */
        fun of(nights: List<NightRow>, now: LocalDateTime): LastNight? {
            val today = DateRef.eveningOf(now)
            val evening = nights.mapNotNull { it.evening }.maxOrNull() ?: return null
            if (evening < today.minus(DatePeriod(days = 1))) return null
            val those = nights.filter { it.evening == evening }.sortedBy { it.id.value }
            val moments = those.flatMap { it.moments }
            val statuses = those.map { it.status }.toSet()
            val note = when {
                NightStatus.FAILED in statuses -> FAILED
                NightStatus.RECORDED in statuses || NightStatus.TRANSCRIBED in statuses -> STILL_PROCESSING
                moments.isEmpty() -> NO_MOMENTS
                else -> null
            }
            val word = if (evening == today) "Tonight" else "Last night"
            return LastNight(evening, "$word · ${shortDay(evening)}", moments, note, those.map { it.id })
        }
    }
}
