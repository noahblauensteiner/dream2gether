package app.dream2gether.core.models

/**
 * Model files the apps run locally. They're big (hundreds of MB to a few GB), so they're copied onto
 * each device once and kept in the app's own storage: never in the shared space, never downloaded
 * by the app itself.
 */
enum class ModelKind {
    /** whisper.cpp `ggml-*.bin`. */
    SPEECH,

    /** Local LLM for picking moments (B-203): `.gguf`, `.litertlm`. */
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
    )

    /** whisper.cpp model files start with the ggml magic `0x67676d6c`, stored little-endian. */
    private val GGML_MAGIC = byteArrayOf(0x6c, 0x6d, 0x67, 0x67)

    class Rejected(message: String) : IllegalArgumentException(message)

    fun known(file: String): KnownModel? = KNOWN.firstOrNull { it.file == file }

    /** Which kind a file is by its name, or null if it isn't a model we can use. */
    fun kindOf(file: String): ModelKind? {
        val name = file.lowercase()
        return when {
            name.startsWith("ggml-") && name.endsWith(".bin") -> ModelKind.SPEECH
            name.endsWith(".gguf") || name.endsWith(".litertlm") -> ModelKind.LANGUAGE
            else -> null
        }
    }

    /**
     * Checks a picked file before it's copied: right name, and for speech models the right header.
     * [head] is the file's first bytes (at least 4).
     */
    fun check(file: String, head: ByteArray): ModelKind {
        val kind = kindOf(file) ?: throw Rejected("$file isn't a model file (expected ggml-….bin for speech)")
        if (kind == ModelKind.SPEECH && !(head.size >= 4 && head.copyOf(4).contentEquals(GGML_MAGIC))) {
            throw Rejected("$file doesn't look like a whisper.cpp model")
        }
        return kind
    }

    /**
     * The speech model to use on a phone with [ramGb] of memory: the biggest known one that fits,
     * else the smallest installed. Unknown files count as fitting (you picked them on purpose).
     */
    fun pickSpeech(installed: List<InstalledModel>, ramGb: Int): InstalledModel? {
        val speech = installed.filter { it.kind == ModelKind.SPEECH }
        if (speech.isEmpty()) return null
        val fits = speech.filter { (it.known?.minRamGb ?: 0) <= ramGb }
        return if (fits.isNotEmpty()) fits.maxBy { it.sizeBytes } else speech.minBy { it.sizeBytes }
    }
}
