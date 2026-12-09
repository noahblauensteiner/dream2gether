package app.dream2gether.core.space

import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.Night
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.CollectionNote
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.notes.SpaceNote
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Reading what's already in a space. Notes that don't parse are skipped, never fatal. */
object SpaceReader {
    class NotASpace : IllegalStateException("No space.md here. Create one with `d2g init-space`.")

    fun space(store: SpaceStore): Space =
        SpaceNote.read(store.readText(SpaceLayout.SPACE_NOTE) ?: throw NotASpace())

    fun nights(store: SpaceStore): List<Night> =
        store.listFiles(SpaceLayout.NIGHTS).filter { it.endsWith(".md") && !ConflictCopies.isCopy(it) }
            .mapNotNull { path -> store.readText(path)?.let { runCatching { NightNote.read(it) }.getOrNull() } }

    fun night(store: SpaceStore, id: NightId): Night? =
        store.readText(SpaceLayout.nightNote(id))?.let(NightNote::read)

    fun moment(store: SpaceStore, id: MomentId): Moment? =
        store.readText(SpaceLayout.momentNote(id))?.let { runCatching { MomentNote.read(it) }.getOrNull() }

    /** Ids of moments that some album, project or artwork embeds. */
    fun collectedMomentIds(store: SpaceStore): Set<MomentId> =
        store.listFiles(SpaceLayout.COLLECTIONS).filter { it.endsWith(".md") && !ConflictCopies.isCopy(it) }
            .flatMap { path ->
                val text = store.readText(path) ?: return@flatMap emptyList()
                runCatching { CollectionNote.read(path.substringAfterLast('/').removeSuffix(".md"), text).moments }.getOrDefault(emptyList())
            }.toSet()

    fun moments(store: SpaceStore): List<Moment> =
        store.listFiles(SpaceLayout.MOMENTS).filter { it.endsWith(".md") && !ConflictCopies.isCopy(it) }
            .mapNotNull { path -> store.readText(path)?.let { runCatching { MomentNote.read(it) }.getOrNull() } }

    /** Moments dated within [days] before [evening], newest first: context for spotting repeats. */
    fun recentMoments(store: SpaceStore, evening: LocalDate, days: Int = 30): List<Moment> {
        val from = evening.minus(DatePeriod(days = days))
        return moments(store).filter { m -> m.date != null && m.date in from..evening }.sortedByDescending { it.date }
    }
}
