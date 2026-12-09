package app.dream2gether.cli

import app.dream2gether.core.model.Space
import app.dream2gether.core.process.NightProcessor
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists
import kotlin.io.path.extension
import kotlin.math.roundToInt

/** One recording → transcript → moments, shared by `d2g process` and `d2g record`. */
internal class AudioNight(
    private val cmd: CliktCommand,
    private val openModel: ModelOpener,
    private val openStt: SttOpener,
    private val audioTools: AudioTools,
) {
    data class Recording(
        val file: Path,
        val seconds: Double,
        val by: String,
        val recordedAt: LocalDateTime,
        val offset: UtcOffset,
        val question: String,
        val device: String,
    )

    fun process(store: FileSpaceStore, space: Space, r: Recording, whisper: WhisperOptions, llm: LlmOptions) {
        try {
            transcribeAndExtract(store, space, r, whisper, llm)
        } catch (e: CliktError) {
            throw e
        } catch (e: Exception) {
            throw CliktError(e.message ?: e.toString(), e)
        }
    }

    private fun transcribeAndExtract(store: FileSpaceStore, space: Space, r: Recording, whisper: WhisperOptions, llm: LlmOptions) {
        val stt = openStt(whisper)
        val wav = Files.createTempFile("d2g-night", ".wav")
        val transcript = try {
            audioTools.toWhisperWav(r.file, wav)
            cmd.echo("Transcribing ${minutes(r.seconds)} with ${stt.name}…")
            val hint = (space.members.map { it.name } + space.glossaryPeople + space.glossaryPlaces).joinToString(", ")
            stt.transcribe(wav.toString(), space.language, hint.ifBlank { null })
        } finally {
            wav.deleteIfExists()
        }
        cmd.echo("Heard ${transcript.size} line${if (transcript.size == 1) "" else "s"}.")

        val model = LazyModel(llm.label()) { openModel(llm) { cmd.echo(it) } }
        NightCommands.process(
            cmd, store, model,
            NightProcessor.NightInput(
                recordedBy = r.by,
                device = r.device,
                recordedAt = r.recordedAt,
                utcOffset = r.offset,
                question = r.question,
                transcript = transcript,
                durationS = r.seconds.roundToInt(),
                audio = NightProcessor.Audio(r.file.extension.ifEmpty { "m4a" }, Files.readAllBytes(r.file)),
                sttModel = stt.name,
            ),
        )
    }

    private fun minutes(seconds: Double): String {
        val m = (seconds / 60).roundToInt()
        return if (m < 1) "${seconds.roundToInt()} s" else "$m min"
    }
}
