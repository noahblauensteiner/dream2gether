package app.dream2gether.core.space

import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.notes.shortDay

/**
 * What goes on a moment's share card (B-307): the same words for the picture and the text that
 * travels with it. Private moments are never shared; comments and the transcript stay home.
 */
object ShareCard {
    data class Card(val emoji: String, val title: String, val date: String?, val story: String, val quote: String?)

    class PrivateMoment : IllegalStateException("This moment is private (🙈): it stays in the space")

    /** Story without Obsidian marks: `==this==` → `this`. */
    fun of(m: Moment): Card {
        if (m.private) throw PrivateMoment()
        val date = m.date?.let { d ->
            val day = shortDay(d) + " " + d.year
            if (m.dateConfidence == DateConfidence.APPROX) "around $day" else day
        }
        return Card(m.emoji, m.title, date, plain(m.story), m.quote?.let(::plain))
    }

    /** Plain text, for messengers that only take text. */
    fun text(card: Card): String = buildString {
        append(card.emoji).append(' ').append(card.title).append('\n')
        card.date?.let { append(it).append('\n') }
        if (card.story.isNotBlank()) append('\n').append(card.story).append('\n')
        card.quote?.let { append('\n').append("“").append(it).append("”").append('\n') }
    }.trimEnd()

    private fun plain(s: String) = s.replace("==", "").trim()
}
