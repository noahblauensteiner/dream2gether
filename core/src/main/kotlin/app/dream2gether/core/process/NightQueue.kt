package app.dream2gether.core.process

import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.space.NightRow
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore

/**
 * What a device still has to do to its nights, oldest first. Only the device that recorded a night
 * processes it on its own, so two phones never work on (and write) the same night.
 *
 * Failed nights wait for a person (Transcribe / Pick moments), so one broken recording can't
 * eat the battery every night.
 */
object NightQueue {
    enum class Step { TRANSCRIBE, PICK }

    data class Todo(val id: NightId, val step: Step)

    /** [nights] as [app.dream2gether.core.space.NightList] builds them; [me] is a member id. */
    fun pending(nights: List<NightRow>, me: String, device: String, hasSpeech: Boolean, hasLanguage: Boolean): List<Todo> =
        nights
            .filter { it.memberId == me && it.device == device }
            .sortedBy { it.id.value }
            .mapNotNull { n ->
                when {
                    n.status == NightStatus.RECORDED && n.audioPath != null && hasSpeech -> Todo(n.id, Step.TRANSCRIBE)
                    n.status == NightStatus.TRANSCRIBED && hasLanguage -> Todo(n.id, Step.PICK)
                    else -> null
                }
            }

    /** Writes `status: failed` and the reason into the night note, so Obsidian shows it too. */
    fun markFailed(store: SpaceStore, id: NightId, error: String) {
        val night = SpaceReader.night(store, id) ?: return
        val space = SpaceReader.space(store)
        val failed = night.copy(status = NightStatus.FAILED, error = error.lines().first().take(MAX_ERROR))
        store.writeText(SpaceLayout.nightNote(id), NightNote.write(failed, space.member(night.recordedBy)?.name ?: night.recordedBy))
    }

    private const val MAX_ERROR = 200
}
