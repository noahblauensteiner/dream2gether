package app.dream2gether.core.space

/**
 * One file or folder in a document tree. Android's folder picker (Storage Access Framework) gives
 * the app a tree like this instead of plain paths; [TreeSpaceStore] turns it back into a [SpaceStore].
 */
interface DocNode {
    val name: String
    val isDirectory: Boolean

    fun child(name: String): DocNode?
    fun children(): List<DocNode>
    fun createDirectory(name: String): DocNode
    fun createFile(name: String): DocNode
    fun readBytes(): ByteArray

    /** Replaces the file's whole content. */
    fun writeBytes(bytes: ByteArray)
    fun delete()
}

/** A space on top of a document tree, addressed by space-relative paths like `moments/2026-10/x.md`. */
class TreeSpaceStore(private val root: DocNode) : SpaceStore {
    private fun parts(path: String): List<String> {
        val parts = path.split('/').filter { it.isNotEmpty() && it != "." }
        require(parts.none { it == ".." }) { "Path leaves the space: $path" }
        return parts
    }

    private fun find(path: String): DocNode? = parts(path).fold(root as DocNode?) { node, name -> node?.child(name) }

    private fun folder(parts: List<String>): DocNode = parts.fold(root) { node, name ->
        val existing = node.child(name)
        when {
            existing == null -> node.createDirectory(name)
            existing.isDirectory -> existing
            else -> throw IllegalStateException("${existing.name} is a file, not a folder")
        }
    }

    override fun exists(path: String) = find(path) != null

    override fun readText(path: String): String? = readBytes(path)?.decodeToString()

    override fun readBytes(path: String): ByteArray? = find(path)?.takeIf { !it.isDirectory }?.readBytes()

    override fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())

    override fun writeBytes(path: String, bytes: ByteArray) {
        val p = parts(path)
        require(p.isNotEmpty()) { "Empty path" }
        val dir = folder(p.dropLast(1))
        val file = dir.child(p.last()) ?: dir.createFile(p.last())
        check(!file.isDirectory) { "$path is a folder" }
        file.writeBytes(bytes)
    }

    override fun ensureDir(path: String) {
        folder(parts(path))
    }

    override fun delete(path: String) {
        find(path)?.takeIf { !it.isDirectory }?.delete()
    }

    override fun listFiles(dir: String): List<String> = listFiles(dir) { false }

    /** Skipped folders aren't even opened: walking a big `.stversions` through the folder picker is slow. */
    override fun listFiles(dir: String, skipDir: (String) -> Boolean): List<String> {
        val start = find(dir) ?: return emptyList()
        if (!start.isDirectory) return emptyList()
        val prefix = parts(dir).joinToString("/")
        val out = mutableListOf<String>()
        fun walk(node: DocNode, at: String) {
            for (c in node.children()) {
                val path = if (at.isEmpty()) c.name else "$at/${c.name}"
                if (c.isDirectory) { if (!skipDir(path)) walk(c, path) } else out += path
            }
        }
        walk(start, prefix)
        return out.sorted()
    }
}
