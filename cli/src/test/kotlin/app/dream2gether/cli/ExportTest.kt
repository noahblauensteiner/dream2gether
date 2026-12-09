package app.dream2gether.cli

import com.github.ajalt.clikt.testing.test
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.io.path.copyTo
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ExportTest {
    /** Copies the whole night instead of cutting, so tests run without ffmpeg. */
    private val copyAudio = object : AudioTools {
        override fun durationSeconds(file: Path) = 1.0
        override fun toWhisperWav(input: Path, output: Path) { input.copyTo(output, overwrite = true) }
        override fun toM4a(input: Path, output: Path) { input.copyTo(output, overwrite = true) }
        override fun cut(input: Path, fromMs: Long, toMs: Long, output: Path) { input.copyTo(output, overwrite = true) }
    }

    private fun demo(): Path {
        val dir = Files.createTempDirectory("d2g").resolve("demo")
        d2g().test(listOf("demo", dir.toString()))
        return dir
    }

    @Test
    fun `exports the demo October as a folder and a zip`() {
        val space = demo()
        val out = Files.createTempDirectory("d2g-out")
        val r = d2g(audioTools = copyAudio).test(listOf("export", "2026-10", "--space", space.toString(), "--out", out.toString()))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "12 moments, 0 photos, 12 voice clips")

        val dir = out.resolve("fav-moments-2026-10")
        assertContains(dir.resolve("fav-moments-2026-10.md").readText(), "schema: dream2gether/journal-handover@1")
        assertEquals(12, dir.resolve("audio").listDirectoryEntries().size)
        assertTrue(dir.resolve("audio/2026-10-07-ramen.wav").exists())

        ZipFile(out.resolve("fav-moments-2026-10.zip").toFile()).use { z ->
            val names = z.entries().asSequence().map { it.name }.toList()
            assertTrue("fav-moments-2026-10/fav-moments-2026-10.md" in names, names.toString())
            assertEquals(13, names.size)
        }
    }

    @Test
    fun `leaves the clips out on request`() {
        val out = Files.createTempDirectory("d2g-out")
        val r = d2g(audioTools = copyAudio).test(listOf("export", "2026-10", "--space", demo().toString(), "--out", out.toString(), "--no-clips"))
        assertEquals(0, r.statusCode, r.output)
        assertFalse(out.resolve("fav-moments-2026-10/audio").exists())
    }

    @Test
    fun `won't write into the space`() {
        val space = demo()
        val r = d2g(audioTools = copyAudio).test(listOf("export", "2026-10", "--space", space.toString(), "--out", space.toString()))
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "outside the space")
        assertFalse(space.resolve("fav-moments-2026-10").exists())
    }

    @Test
    fun `replaces only an earlier export`() {
        val space = demo()
        val out = Files.createTempDirectory("d2g-out")
        val args = listOf("export", "2026-10", "--space", space.toString(), "--out", out.toString(), "--no-clips")
        assertEquals(0, d2g(audioTools = copyAudio).test(args).statusCode)
        val again = d2g(audioTools = copyAudio).test(args)
        assertNotEquals(0, again.statusCode)
        assertContains(again.output, "--replace")
        assertEquals(0, d2g(audioTools = copyAudio).test(args + "--replace").statusCode)

        // A folder of the same name that we didn't make is left alone.
        val other = Files.createTempDirectory("d2g-out")
        other.resolve("fav-moments-2026-10").also { Files.createDirectories(it) }.resolve("mine.txt").writeText("keep")
        val r = d2g(audioTools = copyAudio).test(listOf("export", "2026-10", "--space", space.toString(), "--out", other.toString(), "--replace"))
        assertNotEquals(0, r.statusCode)
        assertTrue(other.resolve("fav-moments-2026-10/mine.txt").exists())
    }

    @Test
    fun `real ffmpeg cuts a clip without re-encoding`() {
        assumeTrue(runCatching { runTool(listOf("ffmpeg", "-version"), "") }.isSuccess, "ffmpeg not installed")
        val dir = Files.createTempDirectory("d2g-cut")
        val night = dir.resolve("night.m4a")
        runTool(listOf("ffmpeg", "-nostdin", "-loglevel", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=10", "-c:a", "aac", night.toString()), "")
        val clip = dir.resolve("clip.m4a")
        val ff = Ffmpeg()
        ff.cut(night, 2_000, 5_500, clip)
        assertTrue(clip.fileSize() in 1 until night.fileSize())
        assertEquals(3.5, ff.durationSeconds(clip), 0.1)
    }
}
