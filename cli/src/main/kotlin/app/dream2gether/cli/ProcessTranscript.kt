package app.dream2gether.cli

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.process.NightProcessor
import app.dream2gether.core.process.TypedChat
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.groups.OptionGroup
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Path
import java.time.ZoneId
import kotlin.io.path.readText

/** Which local model to use. Every command that extracts moments shares these. */
class LlmOptions : OptionGroup("Local model (pick one)") {
    val url by option("--llm-url", envvar = "D2G_LLM_URL", help = "Use a llama-server that's already running, e.g. http://127.0.0.1:8080")
    val model by option("--model", envvar = "D2G_LLM_MODEL", help = "Path to a .gguf model file").path()
    val hf by option("--hf", envvar = "D2G_LLM_HF", help = "Hugging Face repo llama-server downloads once, e.g. ggml-org/gemma-3-12b-it-GGUF")
    val binary by option("--llama-server", envvar = "D2G_LLAMA_SERVER", help = "llama-server binary").default("llama-server")

    val configured: Boolean get() = url != null || model != null || hf != null

    /** What night notes record as the model, before it's loaded. */
    fun label(): String = when {
        model != null -> ModelSource.File(model!!).label
        hf != null -> ModelSource.HuggingFace(hf!!).label
        else -> "llama-server"
    }
}

/** Opens the model the options point at. Tests swap this for a fake. */
typealias ModelOpener = (LlmOptions, (String) -> Unit) -> LanguageModel

val openLlamaServer: ModelOpener = { o, status ->
    when {
        o.url != null -> LlamaServer.connect(o.url!!)
        o.model != null -> LlamaServer.start(o.binary, ModelSource.File(o.model!!), status)
        o.hf != null -> LlamaServer.start(o.binary, ModelSource.HuggingFace(o.hf!!), status)
        else -> throw UsageError(
            "Pick a model: --hf ggml-org/gemma-3-12b-it-GGUF (downloads once), --model file.gguf, " +
                "or --llm-url of a running llama-server. Or set D2G_LLM_HF.",
        )
    }
}

class ProcessTranscript(private val openModel: ModelOpener) : CliktCommand(name = "process-transcript") {
    override fun help(context: Context) =
        "Turn a typed bedtime chat (one line per turn, optionally `Name: text`) into a night and its moments."

    private val file by argument("FILE").path(mustExist = true, canBeDir = false)
    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val by by option("--by", help = "Member id of who's recording, e.g. noah").required()
    private val at by option("--at", help = "When you talked, \"YYYY-MM-DD HH:MM\" (default: now)")
    private val question by option("--question", help = "The evening question you answered").default(DEFAULT_QUESTION)
    private val llm by LlmOptions()

    override fun run() {
        val (store, spaceNote) = NightCommands.openSpace(space)
        val (recordedAt, offset) = whenTalked(at, ZoneId.of(spaceNote.timezone))
        NightCommands.precheck(store, spaceNote, by, recordedAt)
        val transcript = TypedChat.parse(file.readText())
        if (transcript.isEmpty()) throw UsageError("$file has no lines")

        echo("Reading ${transcript.size} lines…")
        val model = LazyModel(llm.label()) { openModel(llm) { echo(it) } }
        NightCommands.process(
            this, store, model,
            NightProcessor.NightInput(
                recordedBy = by,
                device = "mac (typed)",
                recordedAt = recordedAt,
                utcOffset = offset,
                question = question,
                transcript = transcript,
                durationS = transcript.size * TypedChat.SECONDS_PER_LINE,
                audio = null,
                sttModel = "typed",
            ),
        )
    }

    companion object {
        const val DEFAULT_QUESTION = "What was your favourite moment today?"
    }
}
