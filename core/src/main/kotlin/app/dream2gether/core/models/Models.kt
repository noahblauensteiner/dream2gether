package app.dream2gether.core.models

/**
 * Model files the apps run locally. They're big (hundreds of MB to a few GB), so they're copied onto
 * each device once and kept in the app's own storage: never in the shared space, never downloaded
 * by the app itself.
 */
enum class ModelKind {
    /** whisper.cpp `ggml-*.bin`. */
    SPEECH,

    /** Local LLM for picking moments: llama.cpp `.gguf`. */
    LANGUAGE,
}

/** A model we know, with roughly how much phone it needs. Sizes are approximate. */
data class KnownModel(val file: String, val kind: ModelKind, val label: String, val sizeMb: Int, val minRamGb: Int)

data class InstalledModel(val file: String, val kind: ModelKind, val sizeBytes: Long) {
    val known: KnownModel? get() = Models.known(file)
}

object Models {
    val KNOWN = listOf(
        KnownModel("ggml-base.en.bin", ModelKind.SPEECH, "Whisper base (English)", 142, 3),
        KnownModel("ggml-base.en-q5_1.bin", ModelKind.SPEECH, "Whisper base (English, compact)", 57, 3),
        KnownModel("ggml-small.en-q5_1.bin", ModelKind.SPEECH, "Whisper small (English, compact)", 182, 4),
        KnownModel("ggml-small.en.bin", ModelKind.SPEECH, "Whisper small (English)", 466, 6),
        KnownModel("ggml-large-v3-turbo-q5_0.bin", ModelKind.SPEECH, "Whisper large v3 turbo (compact)", 547, 8),
        KnownModel("gemma-3-1b-it-Q4_K_M.gguf", ModelKind.LANGUAGE, "Gemma 3 1B", 806, 4),
        KnownModel("gemma-3-4b-it-Q4_K_M.gguf", ModelKind.LANGUAGE, "Gemma 3 4B", 2_490, 8),
    )

    /** whisper.cpp model files start with the ggml magic `0x67676d6c`, stored little-endian. */
    private val GGML_MAGIC = byteArrayOf(0x6c, 0x6d, 0x67, 0x67)

    /** llama.cpp model files start with `GGUF`. */
    private val GGUF_MAGIC = "GGUF".encodeToByteArray()

    class Rejected(message: String) : IllegalArgumentException(message)

    fun known(file: String): KnownModel? = KNOWN.firstOrNull { it.file == file }

    /** Which kind a file is by its name, or null if it isn't a model we can use. */
    fun kindOf(file: String): ModelKind? {
        val name = file.lowercase()
        return when {
            name.startsWith("ggml-") && name.endsWith(".bin") -> ModelKind.SPEECH
            name.endsWith(".gguf") -> ModelKind.LANGUAGE
            else -> null
        }
    }

    /**
     * Checks a picked file before it's copied: right name and right header.
     * [head] is the file's first bytes (at least 4).
     */
    fun check(file: String, head: ByteArray): ModelKind {
        val kind = kindOf(file)
            ?: throw Rejected("$file isn't a model file (expected ggml-….bin for speech, ….gguf for picking moments)")
        val (magic, engine) = when (kind) {
            ModelKind.SPEECH -> GGML_MAGIC to "whisper.cpp"
            ModelKind.LANGUAGE -> GGUF_MAGIC to "llama.cpp"
        }
        if (!(head.size >= 4 && head.copyOf(4).contentEquals(magic))) throw Rejected("$file doesn't look like a $engine model")
        return kind
    }

    /**
     * The model of [kind] to use on a phone with [ramGb] of memory: the biggest known one that fits,
     * else the smallest installed. Unknown files count as fitting (you picked them on purpose).
     */
    fun pick(installed: List<InstalledModel>, kind: ModelKind, ramGb: Int): InstalledModel? {
        val candidates = installed.filter { it.kind == kind }
        if (candidates.isEmpty()) return null
        val fits = candidates.filter { (it.known?.minRamGb ?: 0) <= ramGb }
        return if (fits.isNotEmpty()) fits.maxBy { it.sizeBytes } else candidates.minBy { it.sizeBytes }
    }

    fun pickSpeech(installed: List<InstalledModel>, ramGb: Int) = pick(installed, ModelKind.SPEECH, ramGb)

    fun pickLanguage(installed: List<InstalledModel>, ramGb: Int) = pick(installed, ModelKind.LANGUAGE, ramGb)
}
