package app.dream2gether.android

import app.dream2gether.core.llm.SpeechToText
import app.dream2gether.core.model.Segment
import app.dream2gether.core.record.Wav
import java.io.File

/** The JNI functions in `src/main/cpp/d2g_whisper.c`. */
internal object WhisperNative {
    init {
        System.loadLibrary("d2g_whisper")
    }

    @JvmStatic external fun nativeInit(modelPath: String): Long
    @JvmStatic external fun nativeFree(ctx: Long)
    @JvmStatic external fun nativeTranscribe(ctx: Long, samples: FloatArray, language: String, prompt: String?, threads: Int): Int
    @JvmStatic external fun nativeSegmentCount(ctx: Long): Int
    @JvmStatic external fun nativeSegmentStartMs(ctx: Long, i: Int): Long
    @JvmStatic external fun nativeSegmentEndMs(ctx: Long, i: Int): Long
    @JvmStatic external fun nativeSegmentText(ctx: Long, i: Int): ByteArray
}

/** whisper.cpp on the phone's CPU. Loads the model for each night, so nothing stays in memory all day. */
class WhisperAndroid(private val model: File, private val threads: Int = DEFAULT_THREADS) : SpeechToText {
    override val name: String = model.name.removeSuffix(".bin")

    override fun transcribe(wavPath: String, language: String, hint: String?): List<Segment> {
        val samples = Wav.readMono16k(File(wavPath).readBytes())
        val ctx = WhisperNative.nativeInit(model.absolutePath)
        check(ctx != 0L) { "Can't load the speech model ${model.name}" }
        try {
            val rc = WhisperNative.nativeTranscribe(ctx, samples, language, hint, threads)
            check(rc == 0) { "Transcription failed ($rc)" }
            return (0 until WhisperNative.nativeSegmentCount(ctx))
                .map { i ->
                    Triple(
                        WhisperNative.nativeSegmentStartMs(ctx, i),
                        WhisperNative.nativeSegmentEndMs(ctx, i),
                        WhisperNative.nativeSegmentText(ctx, i).decodeToString().trim(),
                    )
                }
                .filter { (_, _, text) -> text.isNotEmpty() && !NON_SPEECH.matches(text) }
                .mapIndexed { i, (from, to, text) -> Segment(i, from, to, text) }
        } finally {
            WhisperNative.nativeFree(ctx)
        }
    }

    private companion object {
        /** A few cores, not all: this runs overnight on a charging phone and shouldn't cook it. */
        const val DEFAULT_THREADS = 4
        val NON_SPEECH = Regex("""^\s*[\[(][^\])]*[\])]\s*$""")
    }
}
