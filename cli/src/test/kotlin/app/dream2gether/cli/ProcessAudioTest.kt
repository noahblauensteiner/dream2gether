package app.dream2gether.cli

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Segment
import com.github.ajalt.clikt.testing.test
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProcessAudioTest {
    private val answer = """{"moments":[{"title":"Pancake on the ceiling","emoji":"🥞","day_ref":"today","day_ref_end":"",
        "approx":false,"who":"noah","categories":["food","silly"],"places":["home"],"people":[],"first_time":false,
        "story":"We made pancakes and one hit the ceiling.","quote":"","photo_hint":"","segments":[1]}],"dreams":[]}"""

    private val fakeModel: ModelOpener = { _, _ ->
        object : LanguageModel {
            override val name = "fake-llm"
            override fun complete(request: LlmRequest) = answer
        }
    }

    private fun fakeStt(segments: List<Segment>): SttOpener = { _ ->
        object : SpeechToText {
            override val name = "fake-whisper"
            override fun transcribe(wavPath: String, language: String, hint: String?): List<Segment> {
                assertEquals("en", language)
                assertContains(hint!!, "Noah")
                return segments
            }
        }
    }

    private val fakeAudio = object : AudioTools {
        override fun durationSeconds(file: Path) = 95.0
        override fun toWhisperWav(input: Path, output: Path) = output.writeBytes(byteArrayOf(1, 2, 3))
        override fun toM4a(input: Path, output: Path) = output.writeBytes(byteArrayOf(4, 5, 6))
        override fun cut(input: Path, fromMs: Long, toMs: Long, output: Path) = output.writeBytes(byteArrayOf(7))
    }

    private val heard = listOf(
        Segment(0, 0, 4_000, "Okay, favourite moment today?"),
        Segment(1, 4_000, 12_000, "The pancake on the ceiling, obviously."),
    )

    private fun space(): Path {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        d2g().test(listOf("init-space", dir.toString(), "--name", "Noah & Kim", "--member", "noah:Noah", "--member", "kim:Kim", "--timezone", "Europe/Vienna"))
        return dir
    }

    private fun memo(): Path = Files.createTempFile("memo", ".M4A").also { it.writeBytes("pretend audio".toByteArray()) }

    @Test
    fun `voice memo becomes a night with its audio and moments`() {
        val dir = space()
        val memo = memo()
        val r = d2g(fakeModel, fakeStt(heard), fakeAudio)
            .test(listOf("process", memo.toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "Transcribing 2 min with fake-whisper")
        assertContains(r.output, "🥞 Pancake on the ceiling")

        val audio = dir.resolve("audio/2026-10/s-2026-10-24-2241-noah.m4a")
        assertTrue(audio.exists())
        assertEquals(memo.readBytes().toList(), audio.readBytes().toList(), "audio is copied as-is")
        val night = dir.resolve("sessions/2026-10/s-2026-10-24-2241-noah.md").readText()
        assertContains(night, "![[s-2026-10-24-2241-noah.m4a]]")
        assertContains(night, "stt_model: fake-whisper")
        assertContains(night, "duration_s: 95")
        assertContains(night, "- [[")
        val moment = Files.list(dir.resolve("moments/2026-10")).use { it.toList() }.single().readText()
        assertContains(moment, "audio_from: \"00:04\"")
        assertContains(moment, "audio_to: \"00:12\"")
    }

    @Test
    fun `silent night keeps the audio and never loads the language model`() {
        val dir = space()
        val explodingModel: ModelOpener = { _, _ -> error("model must not be opened") }
        val r = d2g(explodingModel, fakeStt(emptyList()), fakeAudio)
            .test(listOf("process", memo().toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "No favourite moments")
        assertTrue(dir.resolve("audio/2026-10/s-2026-10-24-2241-noah.m4a").exists())
    }

    @Test
    fun `checks member and duplicate night before transcribing`() {
        val dir = space()
        var transcribed = 0
        val countingStt: SttOpener = { o -> fakeStt(heard)(o).also { transcribed++ } }
        val args = { by: String -> listOf("process", memo().toString(), "--space", dir.toString(), "--by", by, "--at", "2026-10-24 22:41") }
        val unknown = d2g(fakeModel, countingStt, fakeAudio).test(args("alex"))
        assertNotEquals(0, unknown.statusCode)
        assertContains(unknown.output, "isn't in this space")
        assertEquals(0, d2g(fakeModel, countingStt, fakeAudio).test(args("noah")).statusCode)
        val again = d2g(fakeModel, countingStt, fakeAudio).test(args("noah"))
        assertNotEquals(0, again.statusCode)
        assertContains(again.output, "already exists")
        assertEquals(1, transcribed)
    }

    @Test
    fun `asks for a whisper model with a download hint`() {
        val dir = space()
        val r = d2g(fakeModel, openWhisper, fakeAudio)
            .test(listOf("process", memo().toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"), envvars = emptyMap())
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "ggml-large-v3-turbo.bin")
    }

    @Test
    fun `whisper json becomes segments, without non-speech markers`() {
        val json = """{"systeminfo":"x","result":{"language":"en"},"transcription":[
            {"timestamps":{"from":"00:00:00,000","to":"00:00:03,000"},"offsets":{"from":0,"to":3000},"text":" Okay, favourite moment?"},
            {"timestamps":{"from":"00:00:03,000","to":"00:00:05,000"},"offsets":{"from":3000,"to":5000},"text":" [BLANK_AUDIO]"},
            {"timestamps":{"from":"00:00:05,000","to":"00:00:09,500"},"offsets":{"from":5000,"to":9500},"text":" The pancakes."},
            {"timestamps":{"from":"00:00:09,500","to":"00:00:10,000"},"offsets":{"from":9500,"to":10000},"text":"  "}]}"""
        assertEquals(
            listOf(Segment(0, 0, 3_000, "Okay, favourite moment?"), Segment(1, 5_000, 9_500, "The pancakes.")),
            WhisperJson.segments(json),
        )
    }

    @Test
    fun `real ffmpeg reads length and makes a 16 kHz mono wav`() {
        assumeTrue(runCatching { runTool(listOf("ffmpeg", "-version"), "") }.isSuccess, "ffmpeg not installed")
        val dir = Files.createTempDirectory("d2g-ffmpeg")
        val tone = dir.resolve("tone.m4a")
        runTool(listOf("ffmpeg", "-nostdin", "-loglevel", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", "aac", tone.toString()), "")
        val ff = Ffmpeg()
        assertEquals(2.0, ff.durationSeconds(tone), 0.2)
        val wav = dir.resolve("out.wav")
        ff.toWhisperWav(tone, wav)
        val header = wav.readBytes()
        assertEquals("RIFF", header.copyOfRange(0, 4).decodeToString())
        fun le16(at: Int) = (header[at].toInt() and 0xff) or ((header[at + 1].toInt() and 0xff) shl 8)
        fun le32(at: Int) = le16(at) or (le16(at + 2) shl 16)
        assertEquals(1, le16(22), "mono")
        assertEquals(16_000, le32(24), "16 kHz")
        assertFalse(dir.resolve("tone.wav").exists())
    }
}
