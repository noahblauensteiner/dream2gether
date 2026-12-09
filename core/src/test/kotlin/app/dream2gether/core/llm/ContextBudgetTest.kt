package app.dream2gether.core.llm

import kotlin.test.Test
import kotlin.test.assertEquals

class ContextBudgetTest {
    private fun request(chatChars: Int, maxTokens: Int = 2048) =
        LlmRequest(system = "s".repeat(1_500), user = "u".repeat(chatChars), maxTokens = maxTokens)

    @Test
    fun `a short night gets the smallest context`() {
        assertEquals(ContextBudget.MIN, ContextBudget.tokensFor(request(chatChars = 3_000)))
    }

    @Test
    fun `a long night gets room for the whole chat and the answer`() {
        // 30 000 + 1 500 chars ≈ 10 500 tokens, + 2 048 answer + 64 → 12 612 → 14 336
        assertEquals(14_336, ContextBudget.tokensFor(request(chatChars = 30_000)))
    }

    @Test
    fun `never more than the cap`() {
        assertEquals(ContextBudget.MAX, ContextBudget.tokensFor(request(chatChars = 200_000)))
        assertEquals(8_192, ContextBudget.tokensFor(request(chatChars = 200_000), max = 8_192))
        assertEquals(ContextBudget.MIN, ContextBudget.tokensFor(request(chatChars = 10), max = 1_000))
    }
}
