package app.dream2gether.core.space

/**
 * Where a space's files live, addressed by paths relative to the space root (`moments/2026-10/x.md`).
 * The CLI uses plain files; Android will use its folder-picker storage.
 */
interface SpaceStore {
    fun exists(path: String): Boolean
    fun readText(path: String): String?
    fun readBytes(path: String): ByteArray?
    fun writeText(path: String, text: String)
    fun writeBytes(path: String, bytes: ByteArray)
    fun ensureDir(path: String)
    fun delete(path: String)

    /** Files (not folders) under [dir], recursively, as space-relative paths. */
    fun listFiles(dir: String): List<String>

    /** Like [listFiles], without going into folders [skipDir] says no to (it gets their space-relative path). */
    fun listFiles(dir: String, skipDir: (String) -> Boolean): List<String> =
        listFiles(dir).filterNot { path ->
            val parts = path.split('/')
            (1 until parts.size).any { skipDir(parts.take(it).joinToString("/")) }
        }
}

/** For tests and previews. */
class InMemorySpaceStore : SpaceStore {
    val files = linkedMapOf<String, ByteArray>()
    val dirs = linkedSetOf<String>()

    override fun exists(path: String) = path in files || path in dirs
    override fun readText(path: String) = files[path]?.decodeToString()
    override fun readBytes(path: String) = files[path]?.copyOf()
    override fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())
    override fun writeBytes(path: String, bytes: ByteArray) { files[path] = bytes }
    override fun ensureDir(path: String) { dirs += path }
    override fun delete(path: String) { files.remove(path) }
    override fun listFiles(dir: String) = files.keys.filter { dir.isEmpty() || it.startsWith("$dir/") }.sorted()
}
