package app.dream2gether.cli

import java.io.RandomAccessFile
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

/** Where recordings come from. The real one is the Mac's microphone; tests use a fake. */
interface Microphone {
    /** Opens 16-bit mono capture. Returns the stream and the sample rate actually used. */
    fun open(): MicStream
}

interface MicStream : AutoCloseable {
    val sampleRate: Int

    /** Fills [buffer] (blocking until it's full) and returns how many samples were read; 0 at the end. */
    fun read(buffer: ShortArray): Int
}

/**
 * The default input device via Java Sound (CoreAudio on macOS). The first time, macOS asks whether
 * the terminal app may use the microphone.
 */
object JavaSoundMic : Microphone {
    private val RATES = listOf(48_000, 44_100, 16_000)

    override fun open(): MicStream {
        for (rate in RATES) {
            val format = AudioFormat(rate.toFloat(), 16, 1, true, false)
            val info = DataLine.Info(TargetDataLine::class.java, format)
            if (!AudioSystem.isLineSupported(info)) continue
            val line = AudioSystem.getLine(info) as TargetDataLine
            line.open(format)
            line.start()
            return LineStream(line, rate)
        }
        error("No microphone found. Plug one in, or check System Settings → Sound → Input.")
    }

    private class LineStream(private val line: TargetDataLine, override val sampleRate: Int) : MicStream {
        private var bytes = ByteArray(0)

        override fun read(buffer: ShortArray): Int {
            val need = buffer.size * 2
            if (bytes.size < need) bytes = ByteArray(need)
            var got = 0
            while (got < need) {
                val r = line.read(bytes, got, need - got)
                if (r <= 0) break
                got += r
            }
            for (i in 0 until got / 2) {
                buffer[i] = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
            }
            return got / 2
        }

        override fun close() {
            line.stop()
            line.close()
        }
    }
}

/** Streams 16-bit mono samples into a WAV file; the header's sizes are filled in on [close]. */
class WavWriter(path: Path, private val sampleRate: Int) : AutoCloseable {
    private val file = RandomAccessFile(path.toFile(), "rw")
    private var dataBytes = 0L
    private var closed = false
    private var bytes = ByteArray(0)

    init {
        file.setLength(0)
        file.write(header(0))
    }

    @Synchronized
    fun write(samples: ShortArray, count: Int) {
        if (bytes.size < count * 2) bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val s = samples[i].toInt()
            bytes[2 * i] = s.toByte()
            bytes[2 * i + 1] = (s shr 8).toByte()
        }
        file.write(bytes, 0, count * 2)
        dataBytes += count * 2
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        file.seek(0)
        file.write(header(dataBytes))
        file.close()
    }

    private fun header(data: Long): ByteArray {
        val out = ByteArray(HEADER_BYTES)
        fun ascii(at: Int, s: String) = s.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
        fun int32(at: Int, v: Long) = (0..3).forEach { out[at + it] = (v shr (8 * it)).toByte() }
        fun int16(at: Int, v: Int) = (0..1).forEach { out[at + it] = (v shr (8 * it)).toByte() }
        ascii(0, "RIFF"); int32(4, 36 + data); ascii(8, "WAVE")
        ascii(12, "fmt "); int32(16, 16); int16(20, 1); int16(22, 1)
        int32(24, sampleRate.toLong()); int32(28, sampleRate * 2L); int16(32, 2); int16(34, 16)
        ascii(36, "data"); int32(40, data)
        return out
    }

    private companion object {
        const val HEADER_BYTES = 44
    }
}

/** Lines typed while recording (Enter stops, `x` + Enter throws away), without blocking. */
fun interface KeyInput {
    /** A finished line if one was typed since the last call, else null. */
    fun poll(): String?
}

/** Reads stdin on a background thread so the recording loop never waits for the keyboard. */
class StdinKeys : KeyInput {
    private val lines = LinkedBlockingQueue<String>()

    init {
        Thread {
            val reader = System.`in`.bufferedReader()
            while (true) lines.put(reader.readLine() ?: break)
        }.apply { isDaemon = true; name = "d2g-keys" }.start()
    }

    override fun poll(): String? = lines.poll()
}
