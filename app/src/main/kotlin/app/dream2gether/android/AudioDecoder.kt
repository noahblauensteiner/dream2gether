package app.dream2gether.android

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.dream2gether.core.record.Pcm
import app.dream2gether.core.record.Resampler
import app.dream2gether.core.record.Wav
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder

/** Turns a night's recording (the recorder's `.m4a`, or anything Android can play) into whisper's input. */
object AudioDecoder {
    private const val TIMEOUT_US = 10_000L

    /** Decodes [input] to a 16 kHz mono 16-bit WAV at [output], streaming, so long nights fit in memory. */
    fun toWhisperWav(context: Context, input: Uri, output: File) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, input, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio in this recording")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                decode(extractor, codec, format, output)
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    private fun decode(extractor: MediaExtractor, codec: MediaCodec, format: MediaFormat, output: File) {
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var resampler = Resampler(format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
        RandomAccessFile(output, "rw").use { file ->
            file.setLength(0)
            file.write(Wav.header(Resampler.WHISPER_RATE, 0))
            var dataBytes = 0L
            var bytes = ByteArray(0)
            val sink: (FloatArray, Int) -> Unit = { samples, n ->
                if (bytes.size < n * 2) bytes = ByteArray(n * 2)
                Pcm.toLe16(samples, n, bytes)
                file.write(bytes, 0, n * 2)
                dataBytes += n * 2
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (i >= 0) {
                        val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // The decoder's real output format: comes before its first samples.
                    val actual = codec.outputFormat
                    channels = actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    resampler = Resampler(actual.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                } else if (o >= 0) {
                    if (info.size > 0) {
                        val buf = codec.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }
                        val shorts = ShortArray(info.size / 2)
                        buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                        val mono = Pcm.toMono(shorts, shorts.size, channels)
                        resampler.push(mono, mono.size, sink)
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
            resampler.finish(sink)
            file.seek(0)
            file.write(Wav.header(Resampler.WHISPER_RATE, dataBytes))
        }
    }
}
