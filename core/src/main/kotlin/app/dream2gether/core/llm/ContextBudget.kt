package app.dream2gether.core.llm

/**
 * How much context a local model needs for a request: the prompt, counted on the safe side
 * (≈3 characters a token; English runs nearer 4), plus room for the answer. Short nights then
 * load a small context and leave the phone's memory alone; a 30-minute night still fits.
 */
object ContextBudget {
    const val STEP = 2_048
    const val MIN = 4_096
    const val MAX = 16_384

    /** Chat template, special tokens. */
    private const val OVERHEAD = 64

    /** Tokens to load the model with: a multiple of [STEP], between [MIN] and [max]. */
    fun tokensFor(request: LlmRequest, max: Int = MAX): Int {
        val prompt = (request.system.length + request.user.length + 2) / 3
        val needed = prompt + request.maxTokens + OVERHEAD
        val rounded = (needed + STEP - 1) / STEP * STEP
        return rounded.coerceIn(MIN, max.coerceAtLeast(MIN))
    }
}
