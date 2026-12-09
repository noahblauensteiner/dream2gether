package app.dream2gether.core.space

import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.notes.CollectionNote
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.notes.NightNote

/**
 * Merges two moments that are really one (B-308): [keep] stays and takes in everything of
 * [other], which is deleted. Albums that had [other] now have [keep] (once). The merged moment
 * counts as edited, so re-processing its night leaves it alone.
 */
class MomentMerge(private val store: SpaceStore) {
    class SameMoment : IllegalArgumentException("Pick two different moments to merge")

    fun merge(keep: MomentId, other: MomentId): Moment {
        if (keep == other) throw SameMoment()
        val a = SpaceReader.moment(store, keep) ?: throw MomentEdits.NoSuchMoment(keep)
        val b = SpaceReader.moment(store, other) ?: throw MomentEdits.NoSuchMoment(other)
        val sameNight = a.night == b.night
        val merged = a.copy(
            story = listOf(a.story, b.story).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                .fold("") { acc, s -> if (acc.contains(s)) acc else if (acc.isEmpty()) s else "$acc\n\n$s" },
            quote = a.quote ?: b.quote,
            date = a.date ?: b.date,
            dateEnd = a.dateEnd ?: b.dateEnd,
            categories = (a.categories + b.categories).distinct(),
            places = (a.places + b.places).distinct(),
            people = (a.people + b.people).distinct(),
            firstTime = a.firstTime || b.firstTime,
            star = a.star || b.star,
            private = a.private || b.private,
            audioFromMs = if (sameNight) listOfNotNull(a.audioFromMs, b.audioFromMs).minOrNull() else a.audioFromMs,
            audioToMs = if (sameNight) listOfNotNull(a.audioToMs, b.audioToMs).maxOrNull() else a.audioToMs,
            photos = (a.photos + b.photos).distinct(),
            comments = a.comments + b.comments.filter { it !in a.comments },
            merged = (a.merged + b.title + b.merged).distinct(),
        )
        store.writeText(SpaceLayout.momentNote(keep), MomentNote.write(merged))

        // Its night loses the other's line; the kept one's label and place stay right.
        for (nightId in setOf(a.night, b.night)) {
            val night = SpaceReader.night(store, nightId) ?: continue
            val links = night.moments.filter { it.id != other }.map {
                if (it.id == keep) it.copy(label = "${merged.emoji} ${merged.title}", atMs = merged.audioFromMs ?: it.atMs) else it
            }
            if (links == night.moments) continue
            val name = runCatching { SpaceReader.space(store) }.getOrNull()?.member(night.recordedBy)?.name ?: night.recordedBy
            store.writeText(SpaceLayout.nightNote(nightId), NightNote.write(night.copy(moments = links), name))
        }

        for (path in store.listFiles(SpaceLayout.COLLECTIONS).filter { it.endsWith(".md") && !ConflictCopies.isCopy(it) }) {
            val text = store.readText(path) ?: continue
            val c = runCatching { CollectionNote.read(path.substringAfterLast('/').removeSuffix(".md"), text) }.getOrNull() ?: continue
            if (other !in c.moments) continue
            store.writeText(path, CollectionNote.write(c.copy(moments = c.moments.map { if (it == other) keep else it }.distinct())))
        }

        store.delete(SpaceLayout.momentNote(other))
        return merged
    }
}
