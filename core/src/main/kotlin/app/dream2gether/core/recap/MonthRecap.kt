package app.dream2gether.core.recap

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import app.dream2gether.core.model.Fingerprint
import app.dream2gether.core.model.NoteExtras
import app.dream2gether.core.notes.MonthNote
import app.dream2gether.core.notes.MonthPage
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore
import kotlinx.serialization.json.Json

/**
 * Writes or refreshes a month page. The numbers always update; the words (title, emoji, journal)
 * are written by the model only when nobody has edited them, or when asked to with `rewrite`.
 */
class MonthRecap(private val store: SpaceStore, private val now: () -> String) {
    class RecapFailed(message: String) : RuntimeException(message)

    enum class Outcome {
        /** The model wrote new words. */
        WROTE,

        /** Someone edited the words, so they were kept and only the numbers were refreshed. */
        KEPT_EDITS,

        /** No model was used: numbers refreshed, existing (or placeholder) words kept. */
        NUMBERS_ONLY,
    }

    data class Result(val path: String, val stats: MonthStats, val page: MonthPage, val outcome: Outcome)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun run(period: YearMonthKey, llm: LanguageModel?, rewrite: Boolean = false): Result {
        val space = SpaceReader.space(store)
        val stats = MonthStats.compute(period, SpaceReader.nights(store), SpaceReader.moments(store))
        val path = SpaceLayout.monthNote(period.toString())
        val existing = store.readText(path)?.let { text ->
            runCatching { MonthNote.read(text) }.getOrElse { throw RecapFailed("Can't read $path: ${it.message}. Fix or move it first.") }
        }
        val edited = existing != null && existing.generatedHash != Fingerprint.of(existing.title, existing.emoji, existing.journal)

        val (page, outcome) = when {
            existing != null && edited && !rewrite -> existing to Outcome.KEPT_EDITS
            llm == null || stats.moments.isEmpty() -> (existing ?: placeholder(period, stats)) to Outcome.NUMBERS_ONLY
            else -> {
                val words = write(llm, RecapPrompt.user(space, stats), period)
                MonthPage(
                    period = period,
                    title = words.title,
                    emoji = words.emoji,
                    journal = words.journal,
                    generatedHash = Fingerprint.of(words.title, words.emoji, words.journal),
                    llmModel = llm.name,
                    promptVersion = RecapPrompt.VERSION,
                    generatedAt = now(),
                    extras = existing?.extras ?: NoteExtras.NONE,
                ) to Outcome.WROTE
            }
        }
        store.writeText(path, MonthNote.write(page, stats, space))
        return Result(path, stats, page, outcome)
    }

    private fun write(llm: LanguageModel, user: String, period: YearMonthKey): RecapOutput {
        val request = LlmRequest(RecapPrompt.system(), user, RecapPrompt.schema, maxTokens = 1024, temperature = 0.6)
        var last = ""
        repeat(2) {
            last = llm.complete(request)
            parse(last)?.let { return clean(it, period) }
        }
        throw RecapFailed("The model didn't return valid JSON. It said: ${last.take(300)}")
    }

    private fun parse(raw: String): RecapOutput? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { json.decodeFromString<RecapOutput>(raw.substring(start, end + 1)) }.getOrNull()
    }

    /** Keeps the model's words inside the page's structure: a short title, one emoji, no headings. */
    private fun clean(o: RecapOutput, period: YearMonthKey): RecapOutput {
        val title = o.title.trim().replace('\n', ' ').take(MAX_TITLE).ifEmpty { "${period.name} ${period.year}" }
        val emoji = o.emoji.trim().substringBefore(' ').takeIf { it.isNotEmpty() && it.length <= 8 && it.none(Char::isLetterOrDigit) } ?: "🌙"
        // A "## …" line would end the Journal section when the page is read back.
        val journal = o.journal.lines().joinToString("\n") { line ->
            if (line.trimStart().startsWith("#")) line.trimStart().trimStart('#').trimStart() else line
        }.trim()
        return RecapOutput(title, emoji, journal.ifEmpty { placeholderJournal(period) })
    }

    private fun placeholder(period: YearMonthKey, stats: MonthStats): MonthPage {
        val journal = if (stats.moments.isEmpty()) "_No moments this month yet._" else placeholderJournal(period)
        val title = "${period.name} ${period.year}"
        return MonthPage(period, title, "🌙", journal, Fingerprint.of(title, "🌙", journal))
    }

    private fun placeholderJournal(period: YearMonthKey) =
        "_Write your ${period.name} story here, or run `d2g recap $period` with a model and it writes one for you._"

    private companion object {
        const val MAX_TITLE = 80
    }
}
