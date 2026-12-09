package app.dream2gether.core.space

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.notes.shortDay
import kotlinx.datetime.LocalDate

/** One line in the app's list of nights. */
data class NightRow(
    val id: NightId,
    /** `Wed 7 Oct`. */
    val day: String,
    /** `22:50`. */
    val time: String,
    val minutes: Int,
    val recordedBy: String,
    val status: NightStatus,
    /** `🍜 Ramen from scratch`, as linked from the night note. */
    val moments: List<String>,
    /** Transcript lines so far. */
    val lines: Int,
    /** Space-relative path of the recording, if it has one. */
    val audioPath: String?,
    /** Member id of who recorded it ([recordedBy] is the display name). */
    val memberId: String = recordedBy,
    /** Which device recorded it: that one processes it. */
    val device: String = "",
    /** Why processing failed, when [status] is FAILED. */
    val error: String? = null,
    /** The evening it belongs to (a chat after midnight counts for the day before). */
    val evening: LocalDate? = null,
    /** Ids of [moments], same order. */
    val momentIds: List<MomentId> = emptyList(),
)

/**
 * Builds the list of nights from the files, newest first. This is the phone's "index": cheap to
 * rebuild from the space at any time, so it's never stored.
 */
object NightList {
    fun build(store: SpaceStore): List<NightRow> {
        val space = runCatching { SpaceReader.space(store) }.getOrNull()
        return SpaceReader.nights(store)
            .sortedByDescending { it.recordedAt }
            .map { n ->
                NightRow(
                    id = n.id,
                    day = shortDay(n.recordedAt.date),
                    time = "%02d:%02d".format(n.recordedAt.hour, n.recordedAt.minute),
                    minutes = maxOf(1, (n.durationS + 30) / 60),
                    recordedBy = space?.member(n.recordedBy)?.name ?: n.recordedBy,
                    status = n.status,
                    moments = n.moments.map { it.label },
                    lines = n.transcript.size,
                    audioPath = n.audioFile?.let { SpaceLayout.audio(n.id, it.substringAfterLast('.')) },
                    memberId = n.recordedBy,
                    device = n.device,
                    error = n.error,
                    evening = DateRef.eveningOf(n.recordedAt),
                    momentIds = n.moments.map { it.id },
                )
            }
    }
}
