package app.dream2gether.cli

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Segment
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText

/** whisper.cpp's `whisper-cli`, run once per recording. Uses the Mac's GPU (Metal) by default. */
class WhisperCli(private val binary: String, private val model: Path) : SpeechToText {
    override val name: String = model.fileName.toString().removeSuffix(".bin")

    override fun transcribe(wavPath: String, language: String, hint: String?): List<Segment> {
        val base = Files.createTempFile("d2g-whisper", "")
        val json = Path.of("$base.json")
        try {
            val cmd = mutableListOf(binary, "-m", model.toString(), "-f", wavPath, "-l", language, "-oj", "-of", base.toString(), "-np")
            if (!hint.isNullOrBlank()) cmd += listOf("--prompt", hint)
            runTool(cmd, "Install it with `brew install whisper-cpp`.")
            return WhisperJson.segments(json.readText())
        } finally {
            base.deleteIfExists()
            json.deleteIfExists()
        }
    }
}

/** Reads whisper-cli's `-oj` output: `transcription[].offsets.from/to` (ms) and `text`. */
object WhisperJson {
    private val NON_SPEECH = Regex("""^\s*[\[(][^\])]*[\])]\s*$""")

    fun segments(json: String): List<Segment> =
        Json.parseToJsonElement(json).jsonObject["transcription"]!!.jsonArray
            .map { it.jsonObject }
            .map { s ->
                val offsets = s["offsets"]!!.jsonObject
                Triple(offsets["from"]!!.jsonPrimitive.long, offsets["to"]!!.jsonPrimitive.long, s["text"]!!.jsonPrimitive.content.trim())
            }
            .filter { (_, _, text) -> text.isNotEmpty() && !NON_SPEECH.matches(text) }
            .mapIndexed { i, (from, to, text) -> Segment(i, from, to, text) }
}

/** ffmpeg/ffprobe: reading any recording format and preparing it for whisper. */
interface AudioTools {
    fun durationSeconds(file: Path): Double

    /** 16 kHz mono 16-bit WAV, loudness-normalised (bedtime voices are quiet). */
    fun toWhisperWav(input: Path, output: Path)

    /** AAC in `.m4a`, mono, ~64 kbps: plays anywhere, ~0.5 MB a minute. */
    fun toM4a(input: Path, output: Path)

    /** Copies `fromMs..toMs` of [input] into [output] in the same format, without re-encoding. */
    fun cut(input: Path, fromMs: Long, toMs: Long, output: Path)
}

class Ffmpeg(private val ffmpeg: String = "ffmpeg", private val ffprobe: String = "ffprobe") : AudioTools {
    override fun durationSeconds(file: Path): Double {
        val out = runTool(
            listOf(ffprobe, "-v", "error", "-show_entries", "format=duration", "-of", "default=noprint_wrappers=1:nokey=1", file.toString()),
            INSTALL,
        )
        return out.trim().lines().first().toDoubleOrNull() ?: error("ffprobe couldn't read the length of $file")
    }

    override fun toWhisperWav(input: Path, output: Path) {
        runTool(
            listOf(ffmpeg, "-nostdin", "-y", "-loglevel", "error", "-i", input.toString(), "-ac", "1", "-ar", "16000",
                "-af", "loudnorm=I=-20:TP=-2:LRA=11", "-c:a", "pcm_s16le", output.toString()),
            INSTALL,
        )
    }

    override fun toM4a(input: Path, output: Path) {
        runTool(
            listOf(ffmpeg, "-nostdin", "-y", "-loglevel", "error", "-i", input.toString(), "-ac", "1",
                "-c:a", "aac", "-b:a", "64k", output.toString()),
            INSTALL,
        )
    }

    override fun cut(input: Path, fromMs: Long, toMs: Long, output: Path) {
        runTool(
            listOf(ffmpeg, "-nostdin", "-y", "-loglevel", "error", "-ss", seconds(fromMs), "-to", seconds(toMs),
                "-i", input.toString(), "-map_metadata", "-1", "-c", "copy", output.toString()),
            INSTALL,
        )
    }

    private fun seconds(ms: Long) = "%d.%03d".format(ms / 1000, ms % 1000)

    private companion object {
        const val INSTALL = "Install it with `brew install ffmpeg`."
    }
}

/** Runs a tool and returns its stdout; a missing tool or a non-zero exit becomes a readable error. */
internal fun runTool(cmd: List<String>, installHint: String): String {
    val process = try {
        ProcessBuilder(cmd).redirectErrorStream(true).start()
    } catch (e: java.io.IOException) {
        throw IllegalStateException("Can't run `${cmd.first()}`. $installHint", e)
    }
    val out = process.inputStream.bufferedReader().readText()
    val code = process.waitFor()
    check(code == 0) { "`${cmd.first()}` failed (exit $code):\n${out.takeLast(1500)}" }
    return out
}
