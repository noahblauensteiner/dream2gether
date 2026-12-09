package app.dream2gether.cli

import com.github.ajalt.clikt.testing.test
import java.nio.file.Files
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CliTest {
    @Test
    fun `init-space creates a vault`() {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        val r = d2g().test(listOf("init-space", dir.toString(), "--name", "Noah & Kim", "--member", "noah:Noah", "--member", "kim:Kim", "--timezone", "Europe/Vienna"))
        assertEquals(0, r.statusCode, r.output)
        assertContains(dir.resolve("space.md").readText(), "member_names:\n  - Noah\n  - Kim")
        assertTrue(dir.resolve("Moments.base").exists())
    }

    @Test
    fun `init-space refuses an existing space and bad member ids`() {
        val dir = Files.createTempDirectory("d2g")
        val args = listOf("init-space", dir.toString(), "--name", "X", "--member", "noah:Noah")
        assertEquals(0, d2g().test(args).statusCode)
        val again = d2g().test(args)
        assertNotEquals(0, again.statusCode)
        assertContains(again.output, "already a space")
        val bad = d2g().test(listOf("init-space", Files.createTempDirectory("d2g").toString(), "--name", "X", "--member", "Noah Smith"))
        assertNotEquals(0, bad.statusCode)
    }

    @Test
    fun `demo fills an empty folder and refuses a non-empty one`() {
        val dir = Files.createTempDirectory("d2g").resolve("demo")
        assertEquals(0, d2g().test(listOf("demo", dir.toString())).statusCode)
        assertTrue(dir.resolve("moments/2026-10/m-2026-10-07-ramen-n9qe.md").exists())
        assertTrue(dir.resolve("audio/2026-10/s-2026-10-07-2250-sam.wav").exists())
        assertNotEquals(0, d2g().test(listOf("demo", dir.toString())).statusCode)
    }

    @Test
    fun `file store can't escape the space`() {
        val store = FileSpaceStore(Files.createTempDirectory("d2g"))
        val e = runCatching { store.writeText("../evil.md", "x") }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException)
    }
}

class ProcessTranscriptTest {
    private val answer = """{"moments":[{"title":"Ramen from scratch","emoji":"🍜","day_ref":"weekday:wednesday",
        "day_ref_end":"","approx":false,"who":"noah","categories":["food","cozy"],"places":["home"],"people":[],
        "first_time":true,"story":"We made ramen for six hours.","quote":"","photo_hint":"","segments":[1]}],
        "dreams":[{"text":"Learn to make pho","segments":[2]}]}"""

    private val fake: ModelOpener = { _, _ ->
        object : app.dream2gether.core.llm.LanguageModel {
            override val name = "fake"
            override fun complete(request: app.dream2gether.core.llm.LlmRequest) = answer
        }
    }

    @Test
    fun `typed chat becomes a night and moments`() {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        d2g().test(listOf("init-space", dir.toString(), "--name", "Noah & Kim", "--member", "noah:Noah", "--member", "kim:Kim", "--timezone", "Europe/Vienna"))
        val chat = Files.createTempFile("chat", ".txt")
        Files.writeString(chat, "Kim: Favourite moment?\nNoah: The ramen on Wednesday!\nKim: We should learn pho.\n")

        val r = d2g(fake).test(listOf("process-transcript", chat.toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "🍜 Ramen from scratch  (Wed 21 Oct)")
        assertContains(r.output, "💭 Learn to make pho")
        val night = dir.resolve("sessions/2026-10/s-2026-10-24-2241-noah.md").readText()
        assertContains(night, "recorded_at: 2026-10-24T22:41:00+02:00")
        assertContains(night, "llm_model: fake")
        val moments = Files.list(dir.resolve("moments/2026-10")).use { it.toList() }
        assertEquals(1, moments.size)
        assertContains(moments[0].readText(), "date: 2026-10-21")

        val again = d2g(fake).test(listOf("process-transcript", chat.toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"))
        assertNotEquals(0, again.statusCode)
        assertContains(again.output, "already exists")
    }

    @Test
    fun `explains how to pick a model`() {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        d2g().test(listOf("init-space", dir.toString(), "--name", "N", "--member", "noah:Noah"))
        val chat = Files.createTempFile("chat", ".txt")
        Files.writeString(chat, "Noah: hi\n")
        val r = d2g().test(listOf("process-transcript", chat.toString(), "--space", dir.toString(), "--by", "noah"), envvars = emptyMap())
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "--hf ggml-org/gemma-3-12b-it-GGUF")
    }
}

class RecapCommandTest {
    @Test
    fun `recap on the demo keeps its words without a model`() {
        val dir = Files.createTempDirectory("d2g").resolve("demo")
        d2g().test(listOf("demo", dir.toString()))
        val r = d2g().test(listOf("recap", "2026-10", "--space", dir.toString(), "--no-ai"))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "🎃 October: Chestnuts, Storms & a Very Brave Spider")
        assertContains(r.output, "Numbers refreshed")
        assertContains(dir.resolve("months/2026-10.md").readText(), "October started with wet leaves")
    }

    @Test
    fun `recap asks for a model or --no-ai`() {
        val dir = Files.createTempDirectory("d2g").resolve("demo")
        d2g().test(listOf("demo", dir.toString()))
        val r = d2g().test(listOf("recap", "2026-10", "--space", dir.toString()), envvars = emptyMap())
        assertNotEquals(0, r.statusCode)
        assertContains(r.output, "--no-ai")
        val bad = d2g().test(listOf("recap", "October", "--space", dir.toString(), "--no-ai"))
        assertContains(bad.output, "YYYY-MM")
    }
}

class ReprocessCommandTest {
    private fun model(answer: String): ModelOpener = { _, _ ->
        object : app.dream2gether.core.llm.LanguageModel {
            override val name = "fake"
            override fun complete(request: app.dream2gether.core.llm.LlmRequest) = answer
        }
    }

    private fun one(title: String) = """{"moments":[{"title":"$title","emoji":"🍜","day_ref":"today","day_ref_end":"",
        "approx":false,"who":"both","categories":["food"],"places":[],"people":[],"first_time":false,
        "story":"$title.","quote":"","photo_hint":"","segments":[1]}],"dreams":[]}"""

    @Test
    fun `re-processes a typed night by id or path`() {
        val dir = Files.createTempDirectory("d2g").resolve("space")
        d2g().test(listOf("init-space", dir.toString(), "--name", "N", "--member", "noah:Noah"))
        val chat = Files.createTempFile("chat", ".txt")
        Files.writeString(chat, "Noah: Favourite?\nNoah: Ramen!\n")
        d2g(model(one("Ramen"))).test(listOf("process-transcript", chat.toString(), "--space", dir.toString(), "--by", "noah", "--at", "2026-10-24 22:41"))

        val r = d2g(model(one("Pancakes"))).test(listOf("reprocess", "sessions/2026-10/s-2026-10-24-2241-noah.md", "--space", dir.toString()))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "✨ new: 🍜 Pancakes")
        assertContains(r.output, "🗑️ removed: m-2026-10-24-ramen-")

        val typed = d2g(model(one("X"))).test(listOf("reprocess", "s-2026-10-24-2241-noah", "--space", dir.toString(), "--retranscribe"))
        assertNotEquals(0, typed.statusCode)
        assertContains(typed.output, "no audio")
        val bad = d2g(model(one("X"))).test(listOf("reprocess", "yesterday", "--space", dir.toString()))
        assertContains(bad.output, "isn't a night id")
    }
}

class EvalCommandTest {
    private val nothing: ModelOpener = { _, _ ->
        object : app.dream2gether.core.llm.LanguageModel {
            override val name = "shy-model"
            override fun complete(request: app.dream2gether.core.llm.LlmRequest) = """{"moments":[],"dreams":[]}"""
        }
    }

    @Test
    fun `scores a model on the eval set and saves the result`() {
        val results = Files.createTempDirectory("d2g").resolve("RESULTS.md")
        val r = d2g(nothing).test(listOf("eval", "--cases", "../eval/cases", "--save", "--results", results.toString()))
        assertEquals(0, r.statusCode, r.output)
        assertContains(r.output, "05-quiet-night")
        assertContains(r.output, "0/1 moments")
        assertContains(r.output, "· missed: grandma")
        assertContains(r.output, "Score ")
        val text = results.readText()
        assertContains(text, "# Eval results")
        assertContains(text, "· shy-model · extract@1 ·")
        assertContains(text, "| 05-quiet-night | 0/0 | 0/0 | 0/0 | ✓ |")
    }

    @Test
    fun `needs a model and a cases folder`() {
        assertContains(d2g().test(listOf("eval", "--cases", "../eval/cases"), envvars = emptyMap()).output, "Pick a model")
        assertContains(d2g(nothing).test(listOf("eval", "--cases", "/nope")).output, "No eval cases")
    }
}
