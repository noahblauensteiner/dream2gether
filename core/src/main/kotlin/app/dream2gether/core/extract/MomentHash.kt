package app.dream2gether.core.extract

import app.dream2gether.core.model.Fingerprint
import app.dream2gether.core.model.Moment

/**
 * Fingerprint of the fields the model wrote. Stored as `generated_hash` when a moment is created;
 * if a later hash differs, someone edited the moment and re-processing must leave it alone.
 */
object MomentHash {
    fun of(m: Moment): String = Fingerprint.of(
        m.title, m.emoji, m.date, m.dateEnd, m.dateConfidence.key, m.who,
        m.categories.joinToString(",") { it.key }, m.places.joinToString(","), m.people.joinToString(","),
        m.firstTime, m.story, m.quote, m.photoHint,
    )
}
