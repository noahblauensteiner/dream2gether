package app.dream2gether.cli

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.NightId
import app.dream2gether.core.questions.EveningQuestion
import app.dream2gether.core.record.AutoStop
import app.dream2gether.core.record.Levels
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.double
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path
import java.time.ZoneId
import kotlin.io.path.absolute
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.fileSize
import kotlin.math.roundToLong

/**
 * Records a bedtime chat from the Mac's microphone, then processes it like `d2g process`.
 * The recording is never lost: it waits in the space's hidden `.d2g/recordings/` folder until
 * processing succeeds, and stays there (with a retry command) if it doesn't.
 */
class Record(
    private val openModel: ModelOpener,
    private val openStt: SttOpener,
    private val audioTools: AudioTools,
    private val microphone: Microphone,
    private val keys: () -> KeyInput,
) : CliktCommand(name = "record") {
    override fun help(context: Context) =
        "Record tonight's chat with the Mac's microphone. Stops on Enter, after a few quiet minutes, or at the cap."

    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val by by option("--by", help = "Member id of who's recording, e.g. noah").required()
    private val question by option("--question", help = "The evening question (default: tonight's, as the phones ask it)")
    private val maxMinutes by option("--max-minutes", help = "Hard cap").double().default(30.0)
    private val silenceMinutes by option("--silence-minutes", help = "Stop after this long without talking").double().default(3.0)
    private val whisper by WhisperOptions()
    private val llm by LlmOptions()

    override fun run() {
        val (store, spaceNote) = NightCommands.openSpace(space)
        val zone = ZoneId.of(spaceNote.timezone)
        val (recordedAt, offset) = whenTalked(null, zone)
        NightCommands.precheck(store, spaceNote, by, recordedAt)
        val question = question ?: EveningQuestion.forEvening(DateRef.eveningOf(recordedAt), spaceNote.specials).text
        // Fail before anyone talks, not after: both models must be set up.
        openStt(whisper)
        if (!llm.configured && openModel === openLlamaServer) {
            throw UsageError("Pick a model first: --hf ggml-org/gemma-3-12b-it-GGUF, --model or --llm-url (or set D2G_LLM_HF).")
        }

        val folder = space.absolute().normalize().resolve(RECORDINGS).createDirectories()
        val id = NightId.of(recordedAt, by)
        val wav = folder.resolve("$id.wav")
        asked = question
        val result = try {
            capture(wav)
        } catch (e: Exception) {
            throw CliktError("Can't record: ${e.message ?: e}", e)
        }
        if (result == null) {
            wav.deleteIfExists()
            echo("🗑️ Thrown away. Nothing saved.")
            return
        }

        val m4a = folder.resolve("$id.m4a")
        audioTools.toM4a(wav, m4a)
        wav.deleteIfExists()
        echo("💾 Saved ${"%.1f".format(m4a.fileSize() / 1_000_000.0)} MB.")
        try {
            AudioNight(this, openModel, openStt, audioTools).process(
                store, spaceNote,
                AudioNight.Recording(m4a, result.seconds, by, recordedAt, offset, question, device = "mac"),
                whisper, llm,
            )
        } catch (e: Exception) {
            val at = "%s %02d:%02d".format(recordedAt.date, recordedAt.hour, recordedAt.minute)
            echo("Your recording is safe at $m4a", err = true)
            echo("Try again with: d2g process \"$m4a\" --space \"$space\" --by $by --at \"$at\"", err = true)
            throw e
        }
        m4a.deleteIfExists()
    }

    private class Captured(val seconds: Double)

    /** Records until Enter, auto-stop or the cap. Returns null when thrown away with `x`. */
    private var asked = ""

    private fun capture(wav: Path): Captured? {
        val stop = AutoStop(
            maxMs = (maxMinutes * 60_000).roundToLong(),
            silenceMs = (silenceMinutes * 60_000).roundToLong(),
        )
        val input = keys()
        microphone.open().use { mic ->
            val writer = WavWriter(wav, mic.sampleRate)
            // Ctrl+C still leaves a playable WAV behind.
            val hook = Thread { writer.close() }
            Runtime.getRuntime().addShutdownHook(hook)
            try {
                echo("💬 $asked")
                echo("● Recording. Enter = stop · x + Enter = throw away · stops by itself after ${fmt(silenceMinutes)} min of quiet.")
                val frame = ShortArray(mic.sampleRate / FRAMES_PER_SECOND)
                var heardAnything = false
                var warned = false
                var samples = 0L
                while (true) {
                    val n = mic.read(frame)
                    if (n <= 0) { echo("Microphone stopped."); break }
                    writer.write(frame, n)
                    samples += n
                    val db = Levels.rmsDb(frame, n)
                    if (db > Levels.FLOOR_DB) heardAnything = true
                    val decision = stop.feed(db, n * 1000L / mic.sampleRate)
                    if (!heardAnything && !warned && stop.elapsedMs >= SILENT_MIC_WARN_MS) {
                        warned = true
                        echo("⚠️ Hearing nothing at all. Is the microphone allowed? System Settings → Privacy & Security → Microphone.")
                    }
                    when (input.poll()?.trim()?.lowercase()) {
                        "x" -> return null
                        null -> Unit
                        else -> { echo("⏹️ Stopped."); break }
                    }
                    if (decision == AutoStop.Decision.STOP_SILENCE) { echo("⏹️ Stopped after ${fmt(silenceMinutes)} min of quiet."); break }
                    if (decision == AutoStop.Decision.STOP_MAX) { echo("⏹️ Stopped at the ${fmt(maxMinutes)} min cap."); break }
                }
                return Captured(samples.toDouble() / mic.sampleRate)
            } finally {
                writer.close()
                runCatching { Runtime.getRuntime().removeShutdownHook(hook) }
            }
        }
    }

    private fun fmt(minutes: Double) = if (minutes == minutes.toLong().toDouble()) "${minutes.toLong()}" else "%.1f".format(minutes)

    companion object {
        /** Inside the space, hidden from Obsidian: recordings waiting to be processed. */
        const val RECORDINGS = ".d2g/recordings"
        private const val FRAMES_PER_SECOND = 10
        private const val SILENT_MIC_WARN_MS = 5_000L
    }
}

