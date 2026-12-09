package app.dream2gether.cli

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.process.NightProcessor
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.groups.OptionGroup
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.io.path.deleteIfExists
import kotlin.io.path.extension
import kotlin.io.path.getLastModifiedTime
import kotlin.math.roundToInt

class WhisperOptions : OptionGroup("Speech-to-text") {
    val model by option("--whisper-model", envvar = "D2G_WHISPER_MODEL", help = "whisper.cpp model file, e.g. ~/d2g-models/ggml-large-v3-turbo.bin").path()
    val binary by option("--whisper-cli", envvar = "D2G_WHISPER_CLI", help = "whisper-cli binary").default("whisper-cli")
}

/** Opens speech-to-text from the options. Tests swap this for a fake. */
typealias SttOpener = (WhisperOptions) -> SpeechToText

val openWhisper: SttOpener = { o ->
    val model = o.model ?: throw UsageError(
        "Pick a whisper model with --whisper-model (or D2G_WHISPER_MODEL). Download one once, e.g.\n" +
            "  curl -L -o ~/d2g-models/ggml-large-v3-turbo.bin " +
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-large-v3-turbo.bin",
    )
    if (!Files.isRegularFile(model)) throw UsageError("No whisper model at $model")
    WhisperCli(o.binary, model)
}

class ProcessAudio(
    private val openModel: ModelOpener,
    private val openStt: SttOpener,
    private val audioTools: AudioTools,
) : CliktCommand(name = "process") {
    override fun help(context: Context) =
        "Turn a recording (voice memo: m4a, mp3, wav, …) into a night with its audio, transcript and moments."

    private val file by argument("FILE").path(mustExist = true, canBeDir = false)
    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val by by option("--by", help = "Member id of who's recording, e.g. noah").required()
    private val at by option("--at", help = "When you started talking, \"YYYY-MM-DD HH:MM\" (default: from the file's time)")
    private val question by option("--question", help = "The evening question you answered").default(ProcessTranscript.DEFAULT_QUESTION)
    private val whisper by WhisperOptions()
    private val llm by LlmOptions()

    override fun run() {
        val (store, spaceNote) = NightCommands.openSpace(space)
        val zone = ZoneId.of(spaceNote.timezone)
        val seconds = audioTools.durationSeconds(file)
        // A finished recording's file time is when it ended; the night starts that long before.
        val fileTime = LocalDateTime.ofInstant(file.getLastModifiedTime().toInstant(), zone).minusSeconds(seconds.toLong())
        val (recordedAt, offset) = whenTalked(at, zone, fileTime)
        if (at == null) echo("Talked at ${recordedAt.date} ${"%02d:%02d".format(recordedAt.hour, recordedAt.minute)} (from the file's time; change with --at)")
        NightCommands.precheck(store, spaceNote, by, recordedAt)
        val stt = openStt(whisper)

        val wav = Files.createTempFile("d2g-night", ".wav")
        val transcript = try {
            audioTools.toWhisperWav(file, wav)
            echo("Transcribing ${formatMinutes(seconds)} with ${stt.name}…")
            val hint = (spaceNote.members.map { it.name } + spaceNote.glossaryPeople + spaceNote.glossaryPlaces).joinToString(", ")
            stt.transcribe(wav.toString(), spaceNote.language, hint.ifBlank { null })
        } finally {
            wav.deleteIfExists()
        }
        echo("Heard ${transcript.size} line${if (transcript.size == 1) "" else "s"}.")

        val model = LazyModel(llm.label()) { openModel(llm) { echo(it) } }
        NightCommands.process(
            this, store, model,
            NightProcessor.NightInput(
                recordedBy = by,
                device = "mac",
                recordedAt = recordedAt,
                utcOffset = offset,
                question = question,
                transcript = transcript,
                durationS = seconds.roundToInt(),
                audio = NightProcessor.Audio(file.extension.ifEmpty { "m4a" }, Files.readAllBytes(file)),
                sttModel = stt.name,
            ),
        )
    }

    private fun formatMinutes(seconds: Double): String {
        val m = (seconds / 60).roundToInt()
        return if (m < 1) "${seconds.roundToInt()} s" else "$m min"
    }
}
