package app.dream2gether.core.backup

import app.dream2gether.core.space.DemoSpace
import app.dream2gether.core.space.InMemorySpaceStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupTest {
    private val pass = "chestnut-storm-42".toCharArray()

    private fun demo() = InMemorySpaceStore().also {
        DemoSpace.create(it)
        it.writeBytes(".obsidian/app.json", "{}".encodeToByteArray())
        it.writeBytes(".stversions/moments/old.md", "old".encodeToByteArray())
        it.writeBytes(".stfolder/marker", ByteArray(0))
    }

    /** Few iterations and small chunks: fast, and many chunk boundaries. */
    private fun backup(store: InMemorySpaceStore, chunk: Int = 4096): ByteArray {
        val out = ByteArrayOutputStream()
        Backup.write(store, out, pass.copyOf(), SecureRandom(), iterations = 1_000, chunk = chunk)
        return out.toByteArray()
    }

    private fun restore(bytes: ByteArray, passphrase: CharArray = pass.copyOf()) =
        InMemorySpaceStore().also { Backup.restore(ByteArrayInputStream(bytes), passphrase, it) }

    @Test
    fun `the whole space comes back byte for byte`() {
        val store = demo()
        val back = restore(backup(store))
        val expected = store.files.keys.filterNot { it.startsWith(".stversions/") || it.startsWith(".stfolder/") }
        assertEquals(expected.sorted(), back.files.keys.sorted())
        expected.forEach { assertContentEquals(store.files[it], back.files[it], it) }
        assertTrue(".obsidian/app.json" in back.files)
    }

    @Test
    fun `nothing readable without the passphrase`() {
        val bytes = backup(demo())
        val text = bytes.decodeToString()
        listOf("Alex", "Sam", "ramen", "space.md", "moments/").forEach { assertFalse(it in text, it) }
        assertEquals("D2GBAK", bytes.copyOfRange(0, 6).decodeToString())
    }

    @Test
    fun `wrong passphrase is told apart from a damaged file`() {
        val bytes = backup(demo())
        assertFailsWith<Backup.WrongPassphrase> { restore(bytes, "not-the-one".toCharArray()) }

        val flipped = bytes.copyOf().also { it[it.size - 40] = (it[it.size - 40] + 1).toByte() }
        assertFailsWith<Backup.Damaged> { restore(flipped) }
    }

    @Test
    fun `a cut-off or padded backup refuses to open`() {
        val bytes = backup(demo())
        assertFailsWith<Backup.Damaged> { restore(bytes.copyOf(bytes.size - 5)) }
        // Cut exactly before the last chunk, so every chunk that's there is genuine.
        val lastChunkAt = run {
            var at = Backup.HEADER_BYTES
            var last = at
            while (at < bytes.size) {
                last = at
                val len = java.nio.ByteBuffer.wrap(bytes, at + 1, 4).int
                at += 5 + len
            }
            last
        }
        assertFailsWith<Backup.Damaged> { restore(bytes.copyOf(lastChunkAt)) }
        assertFailsWith<Backup.Damaged> { restore(bytes + byteArrayOf(0)) }
    }

    @Test
    fun `header tampering is caught`() {
        val bytes = backup(demo())
        // Changing the chunk size in the header breaks every chunk's check.
        val t = bytes.copyOf().also { it[Backup.HEADER_BYTES - 1] = (it[Backup.HEADER_BYTES - 1] + 1).toByte() }
        assertFailsWith<IllegalArgumentException> { restore(t) }
    }

    @Test
    fun `not a backup at all`() {
        assertFailsWith<Backup.NotABackup> { restore("hello".encodeToByteArray()) }
        assertFailsWith<Backup.NotABackup> { restore(ByteArray(100)) }
    }

    @Test
    fun `short passphrases are refused`() {
        assertFailsWith<IllegalArgumentException> {
            Backup.write(demo(), ByteArrayOutputStream(), "short".toCharArray(), iterations = 1_000)
        }
    }

    @Test
    fun `an empty space still makes a valid backup`() {
        val back = restore(backup(InMemorySpaceStore(), chunk = 16))
        assertTrue(back.files.isEmpty())
    }

    @Test
    fun `big files span many chunks`() {
        val store = InMemorySpaceStore()
        val audio = ByteArray(200_000).also { SecureRandom().nextBytes(it) }
        store.writeBytes("audio/2026-10/s-2026-10-07-2250-sam.m4a", audio)
        assertContentEquals(audio, restore(backup(store, chunk = 1000)).files["audio/2026-10/s-2026-10-07-2250-sam.m4a"])
    }

    @Test
    fun `file name has the date`() {
        assertEquals("dream2gether-backup-2026-12-09.d2g", Backup.fileName(kotlinx.datetime.LocalDate(2026, 12, 9)))
    }
}
