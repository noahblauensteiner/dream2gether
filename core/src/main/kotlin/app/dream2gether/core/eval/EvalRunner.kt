package app.dream2gether.core.eval

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.extract.MomentExtractor
import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.model.NightId
import app.dream2gether.core.process.TypedChat
import kotlinx.datetime.LocalDateTime
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.TimeSource

/** Runs the extraction on every eval case with one model, the same way `process-transcript` does. */
class EvalRunner(private val llm: LanguageModel) {
    data class CaseRun(val case: EvalCase, val result: MomentExtractor.Result, val score: CaseScore, val took: Duration)

    data class Report(val model: String, val runs: List<CaseRun>) {
        val score: Double get() = if (runs.isEmpty()) 0.0 else runs.sumOf { it.score.score } / runs.size
        val took: Duration get() = runs.fold(Duration.ZERO) { acc, r -> acc + r.took }
    }

    /** [cases] pairs each case with its chat text. */
    fun run(cases: List<Pair<EvalCase, String>>, onCase: (CaseRun) -> Unit = {}): Report {
        val runs = cases.map { (case, chat) ->
            val at = LocalDateTime.parse(case.at.trim().replace(' ', 'T'))
            val start = TimeSource.Monotonic.markNow()
            val result = MomentExtractor(llm, Random(SEED)).extract(
                MomentExtractor.Input(
                    space = case.space(),
                    nightId = NightId.of(at, case.by),
                    evening = DateRef.eveningOf(at),
                    question = case.question,
                    transcript = TypedChat.parse(chat),
                    hasAudio = false,
                ),
            )
            CaseRun(case, result, EvalScorer.score(case, result), start.elapsedNow()).also(onCase)
        }
        return Report(llm.name, runs)
    }

    private companion object {
        const val SEED = 2_026
    }
}
