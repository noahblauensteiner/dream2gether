package app.dream2gether.core.recap

import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.shortDay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

@Serializable
data class RecapOutput(val title: String = "", val emoji: String = "", val journal: String = "")

/** Prompt v1 for a month page's title and journal. Only public moments go in. */
object RecapPrompt {
    const val VERSION = "recap@1"

    fun system(): String = """
        You write the monthly page of a couple's journal of favourite moments. Answer with JSON only.

        - title: "<Month>: " followed by two or three of the month's highlights, playful, at most 60
          characters. Example: "October: Chestnuts, Storms & a Very Brave Spider".
        - emoji: one emoji for the whole month.
        - journal: 120 to 200 words in two or three short paragraphs, in "we" voice, past tense.
          Warm and a little playful, like a friend retelling it. Mention several moments by what
          happened. Only facts from the moments below; never invent anything. No headings, no lists.
    """.trimIndent()

    fun user(space: Space, stats: MonthStats): String = buildString {
        append("Month: ").append(stats.period.name).append(' ').append(stats.period.year).append('\n')
        append("Couple: ").append(space.members.joinToString(" & ") { it.name }).append('\n')
        append("Moments:\n")
        stats.moments.forEach { m ->
            append("- ").append(shortDay(MonthStats.dayOf(m))).append(' ').append(m.emoji).append(' ').append(m.title)
            if (m.categories.isNotEmpty()) append(" [").append(m.categories.joinToString(", ") { it.key }).append(']')
            if (m.star) append(" (starred)")
            if (m.firstTime) append(" (first time)")
            append(": ").append(m.story.replace('\n', ' '))
            m.quote?.let { append(" Quote: \"").append(it).append('"') }
            append('\n')
        }
    }

    val schema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("title") { put("type", "string") }
            putJsonObject("emoji") { put("type", "string") }
            putJsonObject("journal") { put("type", "string") }
        }
        put("required", JsonArray(listOf("title", "emoji", "journal").map(::JsonPrimitive)))
        put("additionalProperties", false)
    }
}
