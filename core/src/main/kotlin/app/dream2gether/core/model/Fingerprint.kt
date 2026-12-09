package app.dream2gether.core.model

/**
 * Short fingerprint (FNV-1a, 8 hex chars) of generated text. Stored next to what the model wrote;
 * when it no longer matches, a person edited the text and it must be left alone.
 */
object Fingerprint {
    fun of(vararg parts: Any?): String {
        val canonical = parts.joinToString("\u0000") { it?.toString().orEmpty() }
        var hash = 0x811c9dc5.toInt()
        for (b in canonical.encodeToByteArray()) {
            hash = hash xor (b.toInt() and 0xff)
            hash *= 0x01000193
        }
        return hash.toUInt().toString(16).padStart(8, '0')
    }
}
