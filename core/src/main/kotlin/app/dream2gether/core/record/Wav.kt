package app.dream2gether.core.record

/** Reading the 16-bit WAV files we make for whisper (16 kHz mono). */
object Wav {
    class NotSupported(message: String) : IllegalArgumentException(message)

    /** Samples as floats in -1..1, the form whisper.cpp takes. Checks it's 16 kHz mono 16-bit PCM. */
    fun readMono16k(bytes: ByteArray): FloatArray {
        if (bytes.size < 12 || ascii(bytes, 0) != "RIFF" || ascii(bytes, 8) != "WAVE") throw NotSupported("Not a WAV file")
        var at = 12
        var format: IntArray? = null
        while (at + 8 <= bytes.size) {
            val id = ascii(bytes, at)
            val size = int32(bytes, at + 4)
            val body = at + 8
            when (id) {
                "fmt " -> format = intArrayOf(int16(bytes, body), int16(bytes, body + 2), int32(bytes, body + 4), int16(bytes, body + 14))
                "data" -> {
                    val (audioFormat, channels, rate, bits) = format?.toList() ?: throw NotSupported("WAV without a format chunk")
                    if (audioFormat != 1 || channels != 1 || rate != 16_000 || bits != 16) {
                        throw NotSupported("Need 16 kHz mono 16-bit PCM, got format $audioFormat, $channels ch, $rate Hz, $bits bit")
                    }
                    val end = minOf(bytes.size, body + size)
                    val n = (end - body) / 2
                    return FloatArray(n) { i -> int16(bytes, body + 2 * i).toShort() / 32768f }
                }
            }
            at = body + size + (size and 1)
        }
        throw NotSupported("WAV without data")
    }

    private fun ascii(b: ByteArray, at: Int) = String(CharArray(4) { (b[at + it].toInt() and 0xff).toChar() })
    private fun int16(b: ByteArray, at: Int) = (b[at].toInt() and 0xff) or ((b[at + 1].toInt() and 0xff) shl 8)
    private fun int32(b: ByteArray, at: Int) = int16(b, at) or (int16(b, at + 2) shl 16)
}
