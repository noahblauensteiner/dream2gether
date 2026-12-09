package app.dream2gether.cli

import app.dream2gether.core.recap.MonthRecap
import app.dream2gether.core.recap.YearMonthKey
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId

class Recap(private val openModel: ModelOpener) : CliktCommand(name = "recap") {
    override fun help(context: Context) =
        "Write the month page (months/YYYY-MM.md): numbers, calendar, highlights and a journal written by the local model."

    private val month by argument("MONTH", help = "YYYY-MM (default: this month)").optional()
    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val noAi by option("--no-ai", help = "Only refresh the numbers; keep the words as they are").flag()
    private val rewrite by option("--rewrite", help = "Let the model rewrite the title and journal even if you edited them").flag()
    private val llm by LlmOptions()

    override fun run() {
        val (store, spaceNote) = NightCommands.openSpace(space)
        val period = try {
            month?.let(YearMonthKey::parse) ?: LocalDate.now(ZoneId.of(spaceNote.timezone)).let { YearMonthKey(it.year, it.monthValue) }
        } catch (e: IllegalArgumentException) {
            throw UsageError(e.message ?: "Bad month")
        }
        if (!noAi && !llm.configured && openModel === openLlamaServer) {
            throw UsageError("Pick a model (--hf, --model, --llm-url or D2G_LLM_HF), or use --no-ai to only refresh the numbers.")
        }

        val model = if (noAi) null else LazyModel(llm.label()) { openModel(llm) { echo(it) } }
        val result = try {
            MonthRecap(store, ::nowIso).run(period, model, rewrite)
        } catch (e: Exception) {
            throw CliktError(e.message ?: e.toString(), e)
        } finally {
            model?.close()
        }

        echo("🗓️ ${result.page.emoji} ${result.page.title}: ${result.path}")
        echo("   ${result.stats.moments.size} moments from ${result.stats.nightsRecorded} nights")
        echo(
            when (result.outcome) {
                MonthRecap.Outcome.WROTE -> "   ✍️ Journal written by ${result.page.llmModel}."
                MonthRecap.Outcome.KEPT_EDITS -> "   ✋ You edited the journal, so it stays. Use --rewrite to replace it."
                MonthRecap.Outcome.NUMBERS_ONLY -> "   🔢 Numbers refreshed; words unchanged."
            },
        )
    }
}
