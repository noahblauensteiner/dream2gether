package app.dream2gether.llama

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
 * uses through llama-server. Loads the model on first use; [close] frees it.
 */
class LlamaAndroid(
    private val model: File,
    private val contextTokens: Int = DEFAULT_CONTEXT,
    private val threads: Int = DEFAULT_THREADS,
) : LanguageModel, AutoCloseable {
    override val name: String = model.name.removeSuffix(".gguf")
    private var handle = 0L

    @Synchronized
    override fun complete(request: LlmRequest): String {
        if (handle == 0L) {
            handle = LlamaNative.nativeLoad(model.absolutePath, contextTokens, threads)
            check(handle != 0L) { "Can't load the language model ${model.name}" }
        }
        return LlamaNative.nativeComplete(
            handle, request.system, request.user, request.jsonSchema?.toString(), request.maxTokens, request.temperature.toFloat(),
        ).decodeToString()
    }

    @Synchronized
    override fun close() {
        if (handle != 0L) LlamaNative.nativeFree(handle)
        handle = 0L
    }

    private companion object {
        const val DEFAULT_CONTEXT = 8_192
        const val DEFAULT_THREADS = 4
    }
}
