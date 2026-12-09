package app.dream2gether.cli

import app.dream2gether.core.eval.CaseScore
import app.dream2gether.core.eval.EvalCase
import app.dream2gether.core.eval.EvalRunner
import app.dream2gether.core.extract.ExtractionPrompt
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.io.path.appendText
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.DurationUnit

class Eval(private val openModel: ModelOpener) : CliktCommand(name = "eval") {
    override fun help(context: Context) =
        "Score a local model on the pretend chats in eval/cases (B-012: pick the best model for your Mac and phone)."

    private val cases by option("--cases", help = "Folder with the eval cases").path().default(Path.of("eval/cases"))
    private val save by option("--save", help = "Append the result to eval/RESULTS.md").flag()
    private val results by option("--results", help = "Results file for --save").path().default(Path.of("eval/RESULTS.md"))
    private val verbose by option("--verbose", "-v", help = "Show what the model found in each case").flag()
    private val llm by LlmOptions()

    override fun run() {
        if (!cases.isDirectory()) throw UsageError("No eval cases at $cases. Run this from the repo folder, or pass --cases.")
        val loaded = cases.listDirectoryEntries().filter { it.extension == "json" }.sortedBy { it.fileName.toString() }.map { file ->
            val chat = file.resolveSibling(file.nameWithoutExtension + ".txt")
            if (!chat.exists()) throw UsageError("$file has no chat file next to it")
            val case = runCatching { EvalCase.parse(file.readText()) }.getOrElse { throw UsageError("$file: ${it.message}") }
            Triple(file.nameWithoutExtension, case, chat.readText())
        }
        if (loaded.isEmpty()) throw UsageError("No cases in $cases")
        if (!llm.configured && openModel === openLlamaServer) {
            throw UsageError("Pick a model to score: --hf ggml-org/gemma-3-12b-it-GGUF, --model or --llm-url (or D2G_LLM_HF).")
        }

        val ids = loaded.associate { (id, case, _) -> case to id }
        val model = LazyModel(llm.label()) { openModel(llm) { echo(it) } }
        val report = try {
            EvalRunner(model).run(loaded.map { it.second to it.third }) { run ->
                echo(line(ids.getValue(run.case), run.score, run.took))
                if (verbose) {
                    run.result.moments.forEach { m -> echo("      found: ${m.emoji} ${m.title} (${m.date ?: "?"}, ${m.who}, ${m.categories.joinToString { it.key }})") }
                    run.result.dreams.forEach { echo("      dream: ${it.text}") }
                }
                run.score.notes.forEach { echo("      · $it") }
            }
        } catch (e: Exception) {
            throw if (e is CliktError) e else CliktError(e.message ?: e.toString(), e)
        } finally {
            model.close()
        }

        echo("Score ${report.score.roundToInt()}/100 · ${report.model} · ${ExtractionPrompt.VERSION} · ${seconds(report.took)}")
        if (save) {
            appendResults(report, ids)
            echo("Saved to $results")
        }
    }

    private fun line(id: String, s: CaseScore, took: Duration) =
        "%-24s %s moments · %s details · %s dreams · %s · %s · %d".format(
            id.take(24), "${s.matched}/${s.expected}", "${s.attrsRight}/${s.attrsChecked}",
            "${s.dreamsFound}/${s.dreamsExpected}", if (s.clean) "clean" else "junk", seconds(took), s.score.roundToInt(),
        )

    private fun appendResults(report: EvalRunner.Report, ids: Map<EvalCase, String>) {
        if (!results.exists()) {
            results.parent?.let(Files::createDirectories)
            results.writeText("# Eval results\n\nWritten by `d2g eval --save`, one section per run, oldest first.\n")
        }
        val now = ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        val b = StringBuilder("\n## $now UTC · ${report.model} · ${ExtractionPrompt.VERSION} · ${report.score.roundToInt()}/100\n\n")
        b.append("| Case | Moments | Details | Dreams | Clean | Time | Score |\n|---|---|---|---|---|---|---|\n")
        report.runs.forEach { r ->
            val s = r.score
            b.append("| ${ids.getValue(r.case)} | ${s.matched}/${s.expected} | ${s.attrsRight}/${s.attrsChecked} | ")
                .append("${s.dreamsFound}/${s.dreamsExpected} | ${if (s.clean) "✓" else "✗"} | ${seconds(r.took)} | ${s.score.roundToInt()} |\n")
        }
        b.append("\nTotal time ${seconds(report.took)}.\n")
        results.appendText(b.toString())
    }

    private fun seconds(d: Duration) = "%.1f s".format(d.toDouble(DurationUnit.SECONDS))
}
