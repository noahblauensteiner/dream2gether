package app.dream2gether.core.space

import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.MomentLink
import app.dream2gether.core.notes.MomentNote
import app.dream2gether.core.notes.NightNote
import kotlinx.datetime.LocalDate

/**
 * Changes people make to a moment in the app (B-302). Everything goes straight into the moment
 * note, same as editing it in Obsidian. `generated_hash` is left alone, so a changed title or
 * story counts as "edited" and re-processing keeps it; ⭐, 🙈 and comments aren't model fields,
 * so they never make a moment count as edited.
 */
class MomentEdits(private val store: SpaceStore) {
    class NoSuchMoment(id: MomentId) : IllegalStateException("No moment $id in this space")

    fun load(id: MomentId): Moment = SpaceReader.moment(store, id) ?: throw NoSuchMoment(id)

    /** Title, emoji and story as typed; blank titles keep the old one. */
    fun edit(id: MomentId, title: String, emoji: String, story: String): Moment {
        val m = load(id)
        return save(m.copy(title = title.trim().ifEmpty { m.title }, emoji = emoji.trim().ifEmpty { m.emoji }, story = story.trim()))
    }

    fun setStar(id: MomentId, star: Boolean): Moment = save(load(id).copy(star = star))

    fun setPrivate(id: MomentId, private: Boolean): Moment = save(load(id).copy(private = private))

    /** [author] is a display name; [on] the day it's written, shown as `8 Oct`. */
    fun comment(id: MomentId, author: String, text: String, on: LocalDate): Moment {
        val m = load(id)
        if (text.isBlank()) return m
        val date = "${on.day} ${MONTHS[on.month.ordinal]}"
        return save(m.copy(comments = m.comments + Comment(author.trim(), date, text.trim())))
    }

    /** Writes the moment and keeps its night note's list label (`🍜 Ramen from scratch`) in step. */
    private fun save(m: Moment): Moment {
        store.writeText(SpaceLayout.momentNote(m.id), MomentNote.write(m))
        val night = SpaceReader.night(store, m.night) ?: return m
        val label = "${m.emoji} ${m.title}"
        if (night.moments.none { it.id == m.id && it.label != label }) return m
        val updated = night.copy(moments = night.moments.map { if (it.id == m.id) MomentLink(it.id, label, it.atMs) else it })
        val space = runCatching { SpaceReader.space(store) }.getOrNull()
        store.writeText(SpaceLayout.nightNote(night.id), NightNote.write(updated, space?.member(night.recordedBy)?.name ?: night.recordedBy))
        return m
    }

    private companion object {
        val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }
}

/** `==text==` highlights, as in Obsidian. */
object Highlight {
    data class Result(val text: String, val selectionStart: Int, val selectionEnd: Int)

    /**
     * Highlights the selected text, or removes the highlight if the selection is (or sits inside
     * the `==` of) one already. An empty selection is left as it is.
     */
    fun toggle(text: String, start: Int, end: Int): Result {
        val s = minOf(start, end).coerceIn(0, text.length)
        val e = maxOf(start, end).coerceIn(0, text.length)
        if (s == e) return Result(text, s, e)
        val selected = text.substring(s, e)
        if (selected.length >= 4 && selected.startsWith(MARK) && selected.endsWith(MARK)) {
            val inner = selected.substring(2, selected.length - 2)
            return Result(text.substring(0, s) + inner + text.substring(e), s, s + inner.length)
        }
        if (s >= 2 && text.startsWith(MARK, s - 2) && text.startsWith(MARK, e)) {
            return Result(text.substring(0, s - 2) + selected + text.substring(e + 2), s - 2, e - 2)
        }
        return Result(text.substring(0, s) + MARK + selected + MARK + text.substring(e), s + 2, e + 2)
    }

    private const val MARK = "=="
}
