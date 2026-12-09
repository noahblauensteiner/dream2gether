package app.dream2gether.core.process

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.extract.ExtractionPrompt
import app.dream2gether.core.extract.MomentExtractor
import app.dream2gether.core.extract.MomentHash
import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.MomentLink
import app.dream2gether.core.model.Night
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.model.Processing
import app.dream2gether.core.model.Segment
import app.dream2gether.core.model.slugify
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.notes.NightNote
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore
import kotlin.random.Random

/**
 * Runs extraction again on a night that's already in the space: after a better model, a new
 * prompt, or a fresh transcript. People's work is never lost:
 *
 * - **Edited** moments (`generated_hash` no longer matches) stay exactly as they are, and a new
 *   moment about the same thing is dropped in their favour.
 * - **Untouched** moments are replaced. When a new moment is about the same thing, it keeps the
 *   old id, so albums still link to it, and keeps its ⭐, 🙈, photos and comments.
 * - An untouched moment the model no longer finds is removed, unless someone starred, commented,
 *   added a photo or put it in a collection: then it stays.
 */
class NightReprocessor(
    private val store: SpaceStore,
    private val llm: LanguageModel,
    private val now: () -> String,
    private val random: Random = Random.Default,
) {
    class NoSuchNight(id: NightId) : IllegalStateException("No night $id in this space")

    data class Result(
        val night: Night,
        val kept: List<Moment>,
        val refreshed: List<Moment>,
        val added: List<Moment>,
        val removed: List<MomentId>,
    )

    /** [transcript] replaces the night's transcript (after re-transcribing); null keeps it. */
    fun reprocess(id: NightId, transcript: List<Segment>? = null, sttModel: String? = null): Result {
        val space = SpaceReader.space(store)
        val night = SpaceReader.night(store, id) ?: throw NoSuchNight(id)
        val segments = transcript ?: night.transcript
        val old = night.moments.mapNotNull { SpaceReader.moment(store, it.id) }
        val (edited, untouched) = old.partition { it.generatedHash == null || MomentHash.of(it) != it.generatedHash }

        val evening = DateRef.eveningOf(night.recordedAt)
        val ownIds = old.map { it.id }.toSet()
        val found = MomentExtractor(llm, random).extract(
            MomentExtractor.Input(
                space = space,
                nightId = id,
                evening = evening,
                question = night.question,
                transcript = segments,
                recent = SpaceReader.recentMoments(store, evening).filter { it.id !in ownIds },
                hasAudio = night.audioFile != null,
            ),
        )

        val available = untouched.toMutableList()
        val refreshed = mutableListOf<Moment>()
        val added = mutableListOf<Moment>()
        for (fresh in found.moments) {
            if (edited.any { sameThing(it, fresh) }) continue
            val match = available.firstOrNull { sameThing(it, fresh) }
            if (match == null) { added += fresh; continue }
            available -= match
            refreshed += fresh.copy(
                id = match.id,
                star = match.star,
                private = match.private,
                photos = match.photos,
                comments = match.comments,
                extras = match.extras,
            )
        }
        val collected = SpaceReader.collectedMomentIds(store)
        val (stillLoved, gone) = available.partition { m ->
            m.star || m.private || m.comments.isNotEmpty() || m.photos.isNotEmpty() || m.id in collected
        }

        gone.forEach { store.delete(SpaceLayout.momentNote(it.id)) }
        (refreshed + added).forEach { store.writeText(SpaceLayout.momentNote(it.id), MomentNote.write(it)) }

        val kept = edited + stillLoved
        val all = (kept + refreshed + added).sortedBy { it.audioFromMs ?: Long.MAX_VALUE }
        val updated = night.copy(
            status = NightStatus.EXTRACTED,
            error = null,
            transcript = segments,
            processing = Processing(
                sttModel ?: night.processing?.sttModel ?: "unknown",
                llm.name,
                ExtractionPrompt.VERSION,
                now(),
            ),
            moments = all.map { MomentLink(it.id, "${it.emoji} ${it.title}", it.audioFromMs) },
            dreams = found.dreams,
        )
        val recorder = space.member(night.recordedBy)?.name ?: night.recordedBy
        store.writeText(SpaceLayout.nightNote(id), NightNote.write(updated, recorder))
        return Result(updated, kept, refreshed, added, gone.map { it.id })
    }

    /** Same title (or one merged into the other), or overlapping stretches of the recording. */
    private fun sameThing(a: Moment, b: Moment): Boolean {
        val titles = { m: Moment -> (m.merged + m.title).map(::slugify).toSet() }
        if (titles(a).intersect(titles(b)).isNotEmpty()) return true
        val (af, at) = a.audioFromMs to a.audioToMs
        val (bf, bt) = b.audioFromMs to b.audioToMs
        return af != null && at != null && bf != null && bt != null && af < bt && bf < at
    }
}
