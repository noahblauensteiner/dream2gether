package app.dream2gether.cli

import com.github.ajalt.clikt.testing.test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BackupCommandsTest {
    /** Answers each prompt with the next of [answers]. */
    private fun secrets(vararg answers: String): Secrets {
        val left = ArrayDeque(answers.toList())
        return Secrets { left.removeFirstOrNull()?.toCharArray() }
    }

    private fun demo(): Path = Files.createTempDirectory("d2g").resolve("demo").also { d2g().test(listOf("demo", it.toString())) }

    private fun files(root: Path): Map<String, ByteArray> = Files.walk(root).use { s ->
        s.filter { Files.isRegularFile(it) }.toList().associate { root.relativize(it).toString() to it.readBytes() }
    }

    @Test
    fun `backup then restore gives the same space`() {
        val space = demo()
        val out = Files.createTempDirectory("d2g-usb")
        val b = d2g(secrets = secrets("chestnut-storm", "chestnut-storm")).test(listOf("backup", "--space", space.toString(), "--out", out.toString()))
        assertEquals(0, b.statusCode, b.output)
        val file = out.listDirectoryEntries().single()
        assertTrue(file.name.matches(Regex("dream2gether-backup-\\d{4}-\\d{2}-\\d{2}\\.d2g")), file.name)

        val again = d2g(secrets = secrets("chestnut-storm", "chestnut-storm")).test(listOf("backup", "--space", space.toString(), "--out", out.toString()))
        assertEquals(0, again.statusCode, again.output)
        assertEquals(2, out.listDirectoryEntries().size) // same day: -2, nothing overwritten

        val into = Files.createTempDirectory("d2g-new").resolve("space")
        val r = d2g(secrets = secrets("chestnut-storm")).test(listOf("restore", file.toString(), into.toString()))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "Open it in Obsidian")
        val before = files(space)
        val after = files(into)
        assertEquals(before.keys, after.keys)
        before.forEach { (k, v) -> assertContentEquals(v, after[k], k) }
    }

    @Test
    fun `wrong passphrase writes nothing`() {
        val space = demo()
        val out = Files.createTempDirectory("d2g-usb")
        d2g(secrets = secrets("chestnut-storm", "chestnut-storm")).test(listOf("backup", "--space", space.toString(), "--out", out.toString()))
        val into = Files.createTempDirectory("d2g-new").resolve("space")
        val r = d2g(secrets = secrets("pumpkin-spider")).test(listOf("restore", out.listDirectoryEntries().single().toString(), into.toString()))
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "Wrong passphrase")
        assertTrue(into.listDirectoryEntries().isEmpty())
    }

    @Test
    fun `passphrase rules`() {
        val space = demo()
        val out = Files.createTempDirectory("d2g-usb")
        val args = listOf("backup", "--space", space.toString(), "--out", out.toString())
        assertContains(d2g(secrets = secrets("short")).test(args).output, "at least 8")
        assertContains(d2g(secrets = secrets("chestnut-storm", "chestnut-stork")).test(args).output, "differ")
        assertContains(d2g(secrets = secrets()).test(args).output, "terminal")
        assertTrue(out.listDirectoryEntries().isEmpty())
    }

    @Test
    fun `backup stays out of the space and restore needs an empty folder`() {
        val space = demo()
        val inside = d2g(secrets = secrets("chestnut-storm", "chestnut-storm")).test(listOf("backup", "--space", space.toString(), "--out", space.resolve("backups").toString()))
        assertNotEquals(0, inside.statusCode)
        assertContains(inside.output, "outside the space")
        assertTrue(!space.resolve("backups").exists())

        val out = Files.createTempDirectory("d2g-usb")
        d2g(secrets = secrets("chestnut-storm", "chestnut-storm")).test(listOf("backup", "--space", space.toString(), "--out", out.toString()))
        val busy = Files.createTempDirectory("d2g-busy").also { it.resolve("mine.txt").writeText("keep") }
        val r = d2g(secrets = secrets("chestnut-storm")).test(listOf("restore", out.listDirectoryEntries().single().toString(), busy.toString()))
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "isn't empty")
    }

    @Test
    fun `restore refuses a file that isn't a backup`() {
        val f = Files.createTempFile("d2g", ".d2g").also { it.writeText("hello") }
        val into = Files.createTempDirectory("d2g-new").resolve("space")
        val r = d2g(secrets = secrets("chestnut-storm")).test(listOf("restore", f.toString(), into.toString()))
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "isn't a dream2gether backup")
    }
}
