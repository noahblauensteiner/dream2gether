package app.dream2gether.core.models

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ModelsTest {
    private val ggml = byteArrayOf(0x6c, 0x6d, 0x67, 0x67, 1, 2)

    @Test
    fun `kinds by file name`() {
        assertEquals(ModelKind.SPEECH, Models.kindOf("ggml-small.en.bin"))
        assertEquals(ModelKind.SPEECH, Models.kindOf("GGML-Custom.BIN"))
        assertEquals(ModelKind.LANGUAGE, Models.kindOf("gemma-3-4b-it-Q4_K_M.gguf"))
        assertNull(Models.kindOf("holiday.jpg"))
        assertNull(Models.kindOf("small.en.bin"))
    }

    @Test
    fun `checks the whisper header before copying`() {
        assertEquals(ModelKind.SPEECH, Models.check("ggml-base.en.bin", ggml))
        assertContains(assertFailsWith<Models.Rejected> { Models.check("ggml-base.en.bin", "GGUF".encodeToByteArray()) }.message!!, "doesn't look like")
        assertContains(assertFailsWith<Models.Rejected> { Models.check("notes.txt", ggml) }.message!!, "isn't a model file")
        assertFailsWith<Models.Rejected> { Models.check("ggml-base.en.bin", byteArrayOf(1)) }
    }

    @Test
    fun `checks the gguf header for language models`() {
        assertEquals(ModelKind.LANGUAGE, Models.check("gemma-3-1b-it-Q4_K_M.gguf", "GGUF\u0003\u0000".encodeToByteArray()))
        assertContains(assertFailsWith<Models.Rejected> { Models.check("gemma.gguf", ggml) }.message!!, "llama.cpp model")
        assertNull(Models.kindOf("gemma.litertlm"))
    }

    @Test
    fun `picks the biggest language model the phone can take`() {
        val small = InstalledModel("gemma-3-1b-it-Q4_K_M.gguf", ModelKind.LANGUAGE, 806_000_000)
        val big = InstalledModel("gemma-3-4b-it-Q4_K_M.gguf", ModelKind.LANGUAGE, 2_490_000_000)
        val speech = InstalledModel("ggml-base.en.bin", ModelKind.SPEECH, 142_000_000)
        assertEquals(big, Models.pickLanguage(listOf(small, big, speech), ramGb = 12))
        assertEquals(small, Models.pickLanguage(listOf(small, big, speech), ramGb = 6))
        assertEquals(small, Models.pickLanguage(listOf(small, big), ramGb = 3), "nothing fits: smallest")
        assertNull(Models.pickLanguage(listOf(speech), ramGb = 12))
    }

    @Test
    fun `picks the biggest speech model the phone can take`() {
        val base = InstalledModel("ggml-base.en.bin", ModelKind.SPEECH, 142_000_000)
        val small = InstalledModel("ggml-small.en.bin", ModelKind.SPEECH, 466_000_000)
        val turbo = InstalledModel("ggml-large-v3-turbo-q5_0.bin", ModelKind.SPEECH, 547_000_000)
        val llm = InstalledModel("gemma.gguf", ModelKind.LANGUAGE, 2_000_000_000)
        val all = listOf(base, small, turbo, llm)
        assertEquals(turbo, Models.pickSpeech(all, ramGb = 12))
        assertEquals(small, Models.pickSpeech(all, ramGb = 6))
        assertEquals(base, Models.pickSpeech(all, ramGb = 4))
        assertEquals(base, Models.pickSpeech(all, ramGb = 2), "nothing fits: smallest")
        assertNull(Models.pickSpeech(listOf(llm), ramGb = 12))
        val custom = InstalledModel("ggml-mine.bin", ModelKind.SPEECH, 900_000_000)
        assertEquals(custom, Models.pickSpeech(listOf(base, custom), ramGb = 4), "unknown files count as fitting")
    }
}
