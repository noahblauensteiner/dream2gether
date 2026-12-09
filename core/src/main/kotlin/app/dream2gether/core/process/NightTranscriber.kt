package app.dream2gether.core.process

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Night
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.model.Processing
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore

/** The text whisper gets as a hint: your names and the glossary, so it spells them your way. */
object TranscriptionHint {
    fun of(space: Space): String? =
        (space.members.map { it.name } + space.glossaryPeople + space.glossaryPlaces).joinToString(", ").ifBlank { null }
}

/**
 * Writes a night's transcript into its note. The audio is decoded to whisper's input by the
 * platform first (ffmpeg on the Mac, MediaCodec on the phone); this part is the same everywhere.
 */
class NightTranscriber(
    private val store: SpaceStore,
    private val stt: SpeechToText,
    private val now: () -> String,
) {
    class NoSuchNight(id: NightId) : IllegalStateException("No night $id in this space")
    class NoAudio(id: NightId) : IllegalStateException("$id has no recording to transcribe")

    /** [wavPath] is the night's recording as a 16 kHz mono WAV. */
    fun transcribe(id: NightId, wavPath: String): Night {
        val space = SpaceReader.space(store)
        val night = SpaceReader.night(store, id) ?: throw NoSuchNight(id)
        if (night.audioFile == null) throw NoAudio(id)
        val segments = stt.transcribe(wavPath, space.language, TranscriptionHint.of(space))
        val updated = night.copy(
            transcript = segments,
            // A night that already has moments keeps them and its status; picking moments again is reprocess.
            status = if (night.status == NightStatus.RECORDED || night.status == NightStatus.FAILED) NightStatus.TRANSCRIBED else night.status,
            error = null,
            processing = Processing(stt.name, night.processing?.llmModel, night.processing?.promptVersion, now()),
        )
        val recorder = space.member(night.recordedBy)?.name ?: night.recordedBy
        store.writeText(SpaceLayout.nightNote(id), NightNote.write(updated, recorder))
        return updated
    }
}
