package app.dream2gether.core.process

import app.dream2gether.core.model.Night
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.notes.formatOffsetDateTime
import app.dream2gether.core.notes.parseOffsetDateTime
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A finished recording that isn't in the space yet: it waits next to its audio file (as JSON) until
 * [RecordedNight.save] has put both into the space. If the phone dies or the folder is gone, the
 * app tries again later, so a recording is never lost.
 */
@Serializable
data class PendingRecording(
    @SerialName("recorded_by") val recordedBy: String,
    val device: String,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("duration_s") val durationS: Int,
    val question: String?,
    /** Audio file name without folder, e.g. `s-2026-12-09-2241-noah.m4a`. */
    val audio: String,
) {
    val id: NightId get() = NightId(audio.substringBeforeLast('.'))

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

        fun fromJson(text: String): PendingRecording = json.decodeFromString(serializer(), text)

        fun of(recordedBy: String, device: String, at: LocalDateTime, offset: UtcOffset, durationS: Int, question: String?, extension: String) =
            PendingRecording(
                recordedBy = recordedBy,
                device = device,
                recordedAt = formatOffsetDateTime(at, offset),
                durationS = durationS,
                question = question,
                audio = "${NightId.of(at, recordedBy)}.$extension",
            )
    }
}

/** Puts a just-recorded night into the space: the audio plus a bare night note, not processed yet. */
object RecordedNight {
    class Exists(path: String) : IllegalStateException("This night already exists: $path")

    fun save(store: SpaceStore, pending: PendingRecording, audioBytes: ByteArray): Night {
        val space = SpaceReader.space(store)
        val member = requireNotNull(space.member(pending.recordedBy)) {
            "${pending.recordedBy} isn't in this space (members: ${space.members.joinToString { it.id }})"
        }
        val (at, offset) = parseOffsetDateTime(pending.recordedAt)
        val id = NightId.of(at, member.id)
        val nightPath = SpaceLayout.nightNote(id)
        if (store.exists(nightPath)) throw Exists(nightPath)

        val extension = pending.audio.substringAfterLast('.', "m4a").lowercase()
        store.writeBytes(SpaceLayout.audio(id, extension), audioBytes)
        val night = Night(
            id = id,
            recordedBy = member.id,
            device = pending.device,
            recordedAt = at,
            utcOffset = offset,
            durationS = pending.durationS,
            language = space.language,
            question = pending.question,
            audioFile = "$id.$extension",
            status = NightStatus.RECORDED,
        )
        store.writeText(nightPath, NightNote.write(night, member.name))
        return night
    }
}
