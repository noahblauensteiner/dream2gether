package app.dream2gether.core.backup

import app.dream2gether.core.space.SpaceStore
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encrypted full backup (B-405, `dream2gether-backup-YYYY-MM-DD.d2g`): the whole space folder
 * as a zip, sealed with a passphrase. The copy that survives losing every device.
 *
 * Format (all integers big-endian):
 * - Header, [HEADER_BYTES] bytes, authenticated with every chunk: magic `D2GBAK` + `\u0001\n`,
 *   key derivation id (1 = PBKDF2-HMAC-SHA256), iterations, 16-byte salt, 7-byte nonce prefix,
 *   chunk size.
 * - Chunks: a flag byte (1 on the last chunk), the ciphertext length, then AES-256-GCM of up to
 *   one chunk of the zip. The nonce is the prefix + the chunk number + the flag, so chunks can't
 *   be reordered, dropped or cut off without the backup refusing to open.
 *
 * Nothing about the space (names, dates, file list) is readable without the passphrase.
 */
object Backup {
    class NotABackup : IllegalArgumentException("This isn't a dream2gether backup")
    class WrongPassphrase : IllegalArgumentException("Wrong passphrase, or the backup is damaged")
    class Damaged(why: String) : IllegalStateException("The backup is damaged: $why")

    data class Summary(val files: Int, val bytes: Long)

    const val ITERATIONS = 600_000
    const val MIN_PASSPHRASE = 8
    const val CHUNK = 1 shl 20
    const val HEADER_BYTES = 8 + 1 + 4 + 16 + 7 + 4

    private val MAGIC = "D2GBAK\u0001\n".encodeToByteArray()
    private const val KDF_PBKDF2_SHA256: Byte = 1
    private const val TAG_BITS = 128

    /** Syncthing's own folders: its marker and old versions. Everything else in the space goes in. */
    fun skipped(dir: String): Boolean = dir == ".stversions" || dir == ".stfolder"

    fun fileName(date: kotlinx.datetime.LocalDate) = "dream2gether-backup-$date.d2g"

    /** Seals the whole space into [out]. [out] is closed afterwards. */
    fun write(
        store: SpaceStore,
        out: OutputStream,
        passphrase: CharArray,
        random: SecureRandom = SecureRandom(),
        iterations: Int = ITERATIONS,
        chunk: Int = CHUNK,
        progress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Summary {
        require(passphrase.size >= MIN_PASSPHRASE) { "Use a passphrase of at least $MIN_PASSPHRASE characters" }
        val salt = ByteArray(16).also(random::nextBytes)
        val prefix = ByteArray(7).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_BYTES).put(MAGIC).put(KDF_PBKDF2_SHA256).putInt(iterations)
            .put(salt).put(prefix).putInt(chunk).array()
        out.write(header)
        val files = store.listFiles("", ::skipped)
        var bytes = 0L
        ZipOutputStream(Sealer(out, key(passphrase, salt, iterations), prefix, header, chunk)).use { z ->
            files.forEachIndexed { i, path ->
                val data = store.readBytes(path) ?: return@forEachIndexed
                z.putNextEntry(ZipEntry(path))
                z.write(data)
                z.closeEntry()
                bytes += data.size
                progress(i + 1, files.size)
            }
        }
        return Summary(files.size, bytes)
    }

    /** Opens [input] and writes every file into [into], which should be an empty folder. */
    fun restore(
        input: InputStream,
        passphrase: CharArray,
        into: SpaceStore,
        progress: (files: Int) -> Unit = {},
    ): Summary {
        val data = DataInputStream(input)
        val header = ByteArray(HEADER_BYTES)
        try {
            data.readFully(header)
        } catch (e: EOFException) {
            throw NotABackup()
        }
        if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw NotABackup()
        val h = ByteBuffer.wrap(header, MAGIC.size, HEADER_BYTES - MAGIC.size)
        if (h.get() != KDF_PBKDF2_SHA256) throw NotABackup()
        val iterations = h.int
        val salt = ByteArray(16).also { h.get(it) }
        val prefix = ByteArray(7).also { h.get(it) }
        val chunk = h.int
        if (iterations !in 1..100_000_000 || chunk !in 1..(64 shl 20)) throw NotABackup()

        var files = 0
        var bytes = 0L
        val opener = Opener(data, key(passphrase, salt, iterations), prefix, header, chunk)
        ZipInputStream(opener).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (e.isDirectory) continue
                val path = safePath(e.name)
                val buf = ByteArrayOutputStream()
                z.copyTo(buf)
                into.writeBytes(path, buf.toByteArray())
                files++
                bytes += buf.size()
                progress(files)
            }
            // The zip ends before the last chunk does: read on, so a cut-off or padded file still fails.
            val rest = ByteArray(8192)
            while (opener.read(rest, 0, rest.size) >= 0) Unit
        }
        return Summary(files, bytes)
    }

    /** Zip entry names come from the file: never let one climb out of the folder. */
    private fun safePath(name: String): String {
        val parts = name.replace('\\', '/').split('/')
        if (name.startsWith("/") || parts.any { it == ".." || it.isEmpty() } || name.contains(':')) {
            throw Damaged("bad file name $name")
        }
        return parts.joinToString("/")
    }

    private fun key(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun nonce(prefix: ByteArray, counter: Int, last: Boolean): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(counter).put(if (last) 1 else 0).array()

    /** Buffers one chunk; a full chunk is only sealed once more data comes, so the last one is always marked. */
    private class Sealer(
        private val out: OutputStream,
        private val key: SecretKey,
        private val prefix: ByteArray,
        private val aad: ByteArray,
        chunk: Int,
    ) : OutputStream() {
        private val buf = ByteArray(chunk)
        private var n = 0
        private var counter = 0
        private var closed = false

        override fun write(b: Int) {
            if (n == buf.size) seal(last = false)
            buf[n++] = b.toByte()
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off
            var left = len
            while (left > 0) {
                if (n == buf.size) seal(last = false)
                val k = minOf(left, buf.size - n)
                System.arraycopy(b, o, buf, n, k)
                n += k; o += k; left -= k
            }
        }

        private fun seal(last: Boolean) {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, counter++, last)))
            c.updateAAD(aad)
            val sealed = c.doFinal(buf, 0, n)
            out.write(if (last) 1 else 0)
            out.write(ByteBuffer.allocate(4).putInt(sealed.size).array())
            out.write(sealed)
            n = 0
        }

        override fun close() {
            if (closed) return
            closed = true
            seal(last = true)
            out.close()
        }
    }

    private class Opener(
        private val input: DataInputStream,
        private val key: SecretKey,
        private val prefix: ByteArray,
        private val aad: ByteArray,
        private val chunk: Int,
    ) : InputStream() {
        private var cur = ByteArray(0)
        private var pos = 0
        private var counter = 0
        private var done = false

        private fun next(): Boolean {
            if (done) return false
            val flag = input.read()
            if (flag < 0) throw Damaged("it ends too early")
            if (flag > 1) throw Damaged("bad chunk")
            val len = try { input.readInt() } catch (e: EOFException) { throw Damaged("it ends too early") }
            if (len < TAG_BITS / 8 || len > chunk + TAG_BITS / 8) throw Damaged("bad chunk length")
            val sealed = ByteArray(len)
            try { input.readFully(sealed) } catch (e: EOFException) { throw Damaged("it ends too early") }
            val last = flag == 1
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, counter, last)))
            c.updateAAD(aad)
            cur = try {
                c.doFinal(sealed)
            } catch (e: AEADBadTagException) {
                if (counter == 0) throw WrongPassphrase() else throw Damaged("chunk ${counter + 1} doesn't check out")
            }
            counter++
            pos = 0
            if (last) {
                done = true
                if (input.read() >= 0) throw Damaged("extra data after the end")
            }
            return true
        }

        override fun read(): Int {
            while (pos == cur.size) if (!next()) return -1
            return cur[pos++].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (pos == cur.size) if (!next()) return -1
            val k = minOf(len, cur.size - pos)
            System.arraycopy(cur, pos, b, off, k)
            pos += k
            return k
        }
    }
}
