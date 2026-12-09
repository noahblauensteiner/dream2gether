package app.dream2gether.core.space

import app.dream2gether.core.model.Collection
import app.dream2gether.core.model.CollectionKind
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.slugify
import app.dream2gether.core.notes.CollectionNote

/**
 * Albums, projects and artworks (B-305): notes in `collections/` that embed moments, one
 * `![[m-…]]` line each, in order. Boards are Obsidian Canvas files next to them; the app lists
 * those and leaves editing them to Obsidian.
 */
class Collections(private val store: SpaceStore) {
    class NoSuchCollection(name: String) : IllegalStateException("No collection $name in this space")

    /** Newest-looking first is no use here: sorted by title, as people find them. */
    fun list(): List<Collection> =
        store.listFiles(SpaceLayout.COLLECTIONS)
            .filter { it.endsWith(".md") && it.count { c -> c == '/' } == 1 && !ConflictCopies.isCopy(it) }
            .mapNotNull { path ->
                val name = path.substringAfterLast('/').removeSuffix(".md")
                store.readText(path)?.let { runCatching { CollectionNote.read(name, it) }.getOrNull() }
            }
            .sortedBy { it.title.lowercase() }

    /** `collections/october-board.canvas` and friends. */
    fun canvases(): List<String> = store.listFiles(SpaceLayout.COLLECTIONS).filter { it.endsWith(".canvas") && !ConflictCopies.isCopy(it) }.sorted()

    fun get(fileName: String): Collection =
        store.readText(SpaceLayout.collection(fileName))?.let { CollectionNote.read(fileName, it) } ?: throw NoSuchCollection(fileName)

    fun containing(id: MomentId): List<Collection> = list().filter { id in it.moments }

    /** A new, empty collection; the file name comes from the title and never overwrites one. */
    fun create(title: String, kind: CollectionKind = CollectionKind.ALBUM): Collection {
        val clean = title.trim().ifEmpty { "Untitled" }
        val base = slugify(clean, maxWords = 6).takeUnless { it == "moment" } ?: "collection"
        var name = base
        var n = 2
        while (store.exists(SpaceLayout.collection(name))) name = "$base-${n++}"
        return save(Collection(fileName = name, kind = kind, title = clean))
    }

    /** Appends the moment at the end, unless it's already in. */
    fun add(fileName: String, id: MomentId): Collection {
        val c = get(fileName)
        return if (id in c.moments) c else save(c.copy(moments = c.moments + id))
    }

    fun remove(fileName: String, id: MomentId): Collection {
        val c = get(fileName)
        return if (id !in c.moments) c else save(c.copy(moments = c.moments - id))
    }

    /** Moves the moment [by] places (−1 = up), stopping at either end. */
    fun move(fileName: String, id: MomentId, by: Int): Collection {
        val c = get(fileName)
        val from = c.moments.indexOf(id)
        if (from < 0) return c
        val to = (from + by).coerceIn(0, c.moments.lastIndex)
        if (to == from) return c
        val order = c.moments.toMutableList().apply { removeAt(from); add(to, id) }
        return save(c.copy(moments = order))
    }

    private fun save(c: Collection): Collection {
        store.writeText(SpaceLayout.collection(c.fileName), CollectionNote.write(c))
        return c
    }
}
