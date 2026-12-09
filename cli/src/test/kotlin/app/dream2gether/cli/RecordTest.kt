package app.dream2gether.cli

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Segment
import com.github.ajalt.clikt.testing.test
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RecordTest {
    /** [talkSeconds] of a loud tone, then digital silence for ever (or tone for ever). */
    private class FakeMic(private val talkSeconds: Int, private val talkForever: Boolean = false) : Microphone {
        var opened = 0
        override fun open(): MicStream {
            opened++
            return object : MicStream {
                override val sampleRate = 16_000
                private var pos = 0L
                override fun read(buffer: ShortArray): Int {
                    for (i in buffer.indices) {
                        val loud = talkForever || pos < talkSeconds * 16_000L
                        buffer[i] = if (loud) (sin(2 * PI * 300 * pos / 16_000) * 8_000).toInt().toShort() else 0
                        pos++
                    }
                    return buffer.size
                }
                override fun close() = Unit
            }
        }
    }

    private val answer = """{"moments":[{"title":"Pancake on the ceiling","emoji":"🥞","day_ref":"today","day_ref_end":"",
        "approx":false,"who":"noah","categories":["silly"],"places":[],"people":[],"first_time":false,
        "story":"A pancake hit the ceiling.","quote":"","photo_hint":"","segments":[0]}],"dreams":[]}"""

    private val fakeModel: ModelOpener = { _, _ ->
        object : LanguageModel {
            override val name = "fake-llm"
            override fun complete(request: LlmRequest) = answer
        }
    }
    private val fakeStt: SttOpener = { _ ->
        object : SpeechToText {
            override val name = "fake-whisper"
            override fun transcribe(wavPath: String, language: String, hint: String?) =
                listOf(Segment(0, 0, 3_000, "The pancake on the ceiling."))
        }
    }

    /** Copies instead of converting, so tests run without ffmpeg. */
    private val copyAudio = object : AudioTools {
        override fun durationSeconds(file: Path) = 1.0
        override fun toWhisperWav(input: Path, output: Path) { input.copyTo(output, overwrite = true) }
        override fun toM4a(input: Path, output: Path) { input.copyTo(output, overwrite = true) }
        override fun cut(input: Path, fromMs: Long, toMs: Long, output: Path) { input.copyTo(output, overwrite = true) }
    }

    private fun space(): Path {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        d2g().test(listOf("init-space", dir.toString(), "--name", "N & K", "--member", "noah:Noah", "--member", "kim:Kim"))
        return dir
    }

    private fun record(dir: Path, mic: Microphone, keys: KeyInput = KeyInput { null }, model: ModelOpener = fakeModel, vararg extra: String) =
        d2g(model, fakeStt, copyAudio, mic) { keys }.test(
            listOf("record", "--space", dir.toString(), "--by", "noah", "--silence-minutes", "0.05", "--max-minutes", "1") + extra,
        )

    @Test
    fun `records until quiet, then saves the night with its audio`() {
        val dir = space()
        val r = record(dir, FakeMic(talkSeconds = 2))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "Stopped after 0.1 min of quiet")
        assertContains(r.output, "🥞 Pancake on the ceiling")
        val audio = dir.resolve("audio").toFile().walk().single { it.isFile }.toPath()
        // 2 s talking + 3 s quiet at 16 kHz, 16-bit, plus the 44-byte header.
        assertEquals(44 + 5 * 16_000 * 2L, audio.fileSize())
        assertTrue(dir.resolve(Record.RECORDINGS).listDirectoryEntries().isEmpty(), "waiting room is cleaned up")
        val night = dir.resolve("sessions").toFile().walk().single { it.isFile }.readText()
        assertContains(night, "duration_s: 5")
    }

    @Test
    fun `x throws the recording away`() {
        val dir = space()
        var polls = 0
        val r = record(dir, FakeMic(talkSeconds = 60), KeyInput { if (++polls == 5) "x" else null })
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "Thrown away")
        assertTrue(dir.resolve(Record.RECORDINGS).listDirectoryEntries().isEmpty())
        assertTrue(!dir.resolve("sessions").toFile().walk().any { it.isFile })
    }

    @Test
    fun `Enter stops, and the hard cap stops even non-stop talking`() {
        val dir = space()
        var polls = 0
        assertContains(record(dir, FakeMic(talkSeconds = 60), KeyInput { if (++polls == 10) "" else null }).output, "⏹️ Stopped.")
        val other = space()
        val r = d2g(fakeModel, fakeStt, copyAudio, FakeMic(0, talkForever = true)) { KeyInput { null } }
            .test(listOf("record", "--space", other.toString(), "--by", "noah", "--max-minutes", "0.05"))
        assertContains(r.output, "Stopped at the 0.1 min cap")
    }

    @Test
    fun `a failed processing step keeps the recording and says how to retry`() {
        val dir = space()
        val broken: ModelOpener = { _, _ -> error("model crashed") }
        val r = record(dir, FakeMic(talkSeconds = 2), model = broken)
        assertNotEquals(0, r.statusCode)
        val kept = dir.resolve(Record.RECORDINGS).listDirectoryEntries()
        assertEquals(1, kept.size)
        assertTrue(kept[0].fileName.toString().endsWith(".m4a"))
        assertContains(r.stderr, "Your recording is safe at")
        assertContains(r.stderr, "d2g process")
    }

    @Test
    fun `fails before recording when no whisper model is set`() {
        val dir = space()
        val mic = FakeMic(2)
        val r = d2g(fakeModel, openWhisper, copyAudio, mic) { KeyInput { null } }
            .test(listOf("record", "--space", dir.toString(), "--by", "noah"), envvars = emptyMap())
        assertNotEquals(0, r.statusCode)
        assertEquals(0, mic.opened)
    }

    @Test
    fun `wav writer fills in sizes and ffmpeg can read the result`() {
        val path = Files.createTempFile("d2g", ".wav")
        WavWriter(path, 16_000).use { it.write(ShortArray(1_600) { 1_000 }, 1_600) }
        val b = path.readBytes()
        assertEquals(44 + 3_200, b.size)
        fun le32(at: Int) = (0..3).sumOf { (b[at + it].toInt() and 0xff) shl (8 * it) }
        assertEquals(36 + 3_200, le32(4))
        assertEquals(3_200, le32(40))
        assumeTrue(runCatching { runTool(listOf("ffprobe", "-version"), "") }.isSuccess, "ffprobe not installed")
        assertEquals(0.1, Ffmpeg().durationSeconds(path), 0.01)
    }
}
