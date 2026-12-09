package app.dream2gether.core.space

import app.dream2gether.core.model.Moment
import app.dream2gether.core.notes.formatClock

/** The stretch of the night's recording where a moment was talked about (B-303). */
object HearIt {
    /** Start a little early, so you hear the lead-in, and stop a moment after. */
    const val LEAD_MS = 1_500L
    const val TAIL_MS = 1_000L

    /** Without an end, play this much. */
    const val DEFAULT_MS = 30_000L

    data class Window(val fromMs: Long, val toMs: Long) {
        /** `01:02–01:40` */
        val label: String get() = "${formatClock(fromMs)}–${formatClock(toMs)}"
    }

    /** Null when the moment has no place in a recording. [durationMs] clamps the end, if known. */
    fun window(moment: Moment, durationMs: Long?): Window? {
        val from = moment.audioFromMs ?: return null
        val to = moment.audioToMs?.takeIf { it > from } ?: (from + DEFAULT_MS)
        val start = (from - LEAD_MS).coerceAtLeast(0)
        val end = (to + TAIL_MS).let { if (durationMs != null && durationMs > start) it.coerceAtMost(durationMs) else it }
        return Window(start, end)
    }
}
