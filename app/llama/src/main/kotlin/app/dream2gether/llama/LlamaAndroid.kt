package app.dream2gether.llama

import app.dream2gether.core.llm.ContextBudget
import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import java.io.File

/** The JNI functions in `src/main/cpp/d2g_llama.cpp`. */
internal object LlamaNative {
    init {
        System.loadLibrary("d2g_llama")
    }

    @JvmStatic external fun nativeLoad(path: String, contextTokens: Int, threads: Int): Long
    @JvmStatic external fun nativeFree(handle: Long)
    @JvmStatic external fun nativeComplete(
        handle: Long, system: String, user: String, schema: String?, maxTokens: Int, temperature: Float,
    ): ByteArray
}

/**
 * llama.cpp on the phone's CPU, behind core's [LanguageModel]: the same extraction code the Mac
 * uses through llama-server. Loads the model on first use, with just the context that request
 * needs ([ContextBudget]), and again bigger if a later one needs more; [close] frees it.
 */
class LlamaAndroid(
    private val model: File,
    private val maxContext: Int = ContextBudget.MAX,
    private val threads: Int = DEFAULT_THREADS,
) : LanguageModel, AutoCloseable {
    override val name: String = model.name.removeSuffix(".gguf")
    private var handle = 0L
    private var loadedContext = 0

    @Synchronized
    override fun complete(request: LlmRequest): String {
        val needed = ContextBudget.tokensFor(request, maxContext)
        if (handle != 0L && loadedContext < needed) close()
        if (handle == 0L) {
            handle = LlamaNative.nativeLoad(model.absolutePath, needed, threads)
            check(handle != 0L) { "Can't load the language model ${model.name}" }
            loadedContext = needed
        }
        return LlamaNative.nativeComplete(
            handle, request.system, request.user, request.jsonSchema?.toString(), request.maxTokens, request.temperature.toFloat(),
        ).decodeToString()
    }

    @Synchronized
    override fun close() {
        if (handle != 0L) LlamaNative.nativeFree(handle)
        handle = 0L
        loadedContext = 0
    }

    private companion object {
        const val DEFAULT_THREADS = 4
    }
}
