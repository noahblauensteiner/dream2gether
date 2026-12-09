package app.dream2gether.cli

import com.github.ajalt.clikt.testing.test
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class QuestionTest {
    private fun space(vararg specials: String) = Files.createTempDirectory("d2g").resolve("space").also { dir ->
        val r = d2g().test(listOf("init-space", dir.toString(), "--name", "N & K", "--member", "noah:Noah", "--member", "kim:Kim",
            "--timezone", "Europe/Vienna") + specials.flatMap { listOf("--special", it) })
        assertEquals(0, r.statusCode, r.output)
    }

    @Test
    fun `shows an evening's question, special days first`() {
        val dir = space("12-09 Kim's birthday", "06-14 Our anniversary | What was our best moment this year?")
        assertContains(dir.resolve("space.md").readText(), "special_days:\n  - 12-09 Kim's birthday\n")
        val r = d2g().test(listOf("question", "--space", dir.toString(), "--date", "2026-12-09"))
        assertEquals("💬 🎂 Kim's birthday! What was the best part of the day?\n", r.output)
        assertEquals("💬 What was our best moment this year?\n", d2g().test(listOf("question", "--space", dir.toString(), "--date", "2027-06-14")).output)
        assertEquals("💬 What was your moment of the month?\n", d2g().test(listOf("question", "--space", dir.toString(), "--date", "2026-11-30")).output)
    }

    @Test
    fun `lists the coming week`() {
        val r = d2g().test(listOf("question", "--space", space().toString(), "--date", "2026-12-07", "--days", "7"))
        val lines = r.output.trim().lines()
        assertEquals(7, lines.size, r.output)
        assertContains(lines.first(), "2026-12-07 Mon")
        assertContains(lines.last(), "2026-12-13 Sun  What was your favourite moment of the weekend?")
    }

    @Test
    fun `another gives a different one`() {
        val dir = space()
        val a = d2g().test(listOf("question", "--space", dir.toString(), "--date", "2026-12-08")).output
        val b = d2g().test(listOf("question", "--space", dir.toString(), "--date", "2026-12-08", "--another")).output
        assertNotEquals(a, b)
    }

    @Test
    fun `refuses a mistyped special day`() {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        val r = d2g().test(listOf("init-space", dir.toString(), "--name", "X", "--member", "noah:Noah", "--special", "14-06 oops"))
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "MM-DD")
    }
}
