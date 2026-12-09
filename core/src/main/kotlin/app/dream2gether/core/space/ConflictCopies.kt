package app.dream2gether.core.space

/**
 * When both phones change the same note before they sync, Syncthing keeps the newer change in
 * place and saves the other as `name.sync-conflict-20261209-183412-ABCDEFG.md` next to it
 * (B-306). The readers skip those copies, so nothing shows up twice; this finds them and lets
 * someone pick which version to keep. Only notes: recordings and photos are written once.
 */
object ConflictCopies {
    private val MARK = Regex("""\.sync-conflict-(\d{8})-(\d{6})-([A-Z0-9]+)(?=\.[^./]+$|$)""")

    data class Conflict(
        /** The note in place (Syncthing keeps the newer change here). */
        val original: String,
        /** The other version. */
        val copy: String,
        /** `9 Dec 18:34`, when the other version was saved. */
        val savedAt: String,
        /** Syncthing's short id of the device it came from. */
        val device: String,
    )

    fun isCopy(path: String): Boolean = MARK.containsMatchIn(path.substringAfterLast('/'))

    /** Looks in the note folders only: walking audio and photos through Android's folder access is slow. */
    fun find(store: SpaceStore): List<Conflict> =
        NOTE_FOLDERS.flatMap(store::listFiles).filter { it.endsWith(".md") && isCopy(it) }.mapNotNull { copy ->
            val dir = copy.substringBeforeLast('/', "")
            val name = copy.substringAfterLast('/')
            val m = MARK.find(name) ?: return@mapNotNull null
            val originalName = name.removeRange(m.range)
            val original = if (dir.isEmpty()) originalName else "$dir/$originalName"
            val (date, time, device) = m.destructured
            val month = MONTHS.getOrElse(date.substring(4, 6).toInt() - 1) { "?" }
            Conflict(original, copy, "${date.substring(6, 8).toInt()} $month ${time.substring(0, 2)}:${time.substring(2, 4)}", device)
        }

    /** Lines only in the note in place (`−`) and only in the copy (`+`), at most [max]. */
    fun differences(store: SpaceStore, c: Conflict, max: Int = 8): List<String> {
        val here = store.readText(c.original).orEmpty().lines()
        val there = store.readText(c.copy).orEmpty().lines()
        val gone = here.filter { it.isNotBlank() && it !in there }.map { "− $it" }
        val added = there.filter { it.isNotBlank() && it !in here }.map { "+ $it" }
        return (gone + added).take(max)
    }

    /** Keeps one version in place and deletes the copy. */
    fun resolve(store: SpaceStore, c: Conflict, keepCopy: Boolean) {
        if (keepCopy) {
            val text = store.readText(c.copy) ?: return
            store.writeText(c.original, text)
        }
        store.delete(c.copy)
    }

    private val NOTE_FOLDERS = listOf(SpaceLayout.NIGHTS, SpaceLayout.MOMENTS, SpaceLayout.COLLECTIONS, SpaceLayout.MONTHS)

    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
}
