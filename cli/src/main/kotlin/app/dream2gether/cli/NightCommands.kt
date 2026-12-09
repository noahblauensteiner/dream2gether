package app.dream2gether.cli

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.Space
import app.dream2gether.core.notes.shortDay
import app.dream2gether.core.process.NightProcessor
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.UsageError
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toKotlinLocalDateTime
import java.nio.file.Path
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.io.path.absolute

/** Shared by the commands that turn a night into notes: open the space, check, process, report. */
internal object NightCommands {
    fun openSpace(dir: Path): Pair<FileSpaceStore, Space> {
        val root = dir.absolute().normalize()
        val store = FileSpaceStore(root)
        val space = runCatching { SpaceReader.space(store) }.getOrElse { throw UsageError("$root: ${it.message}") }
        return store to space
    }

    /** Fails fast, before slow transcription, when the member is unknown or the night already exists. */
    fun precheck(store: FileSpaceStore, space: Space, by: String, recordedAt: LocalDateTime) {
        if (space.member(by) == null) {
            throw UsageError("--by $by isn't in this space (members: ${space.members.joinToString { it.id }})")
        }
        val path = SpaceLayout.nightNote(NightId.of(recordedAt, by))
        if (store.exists(path)) throw UsageError("This night already exists: $path. Use another --at time.")
    }

    fun process(cmd: CliktCommand, store: FileSpaceStore, model: LazyModel, input: NightProcessor.NightInput) {
        try {
            report(cmd, NightProcessor(store, model, ::nowIso).process(input))
        } catch (e: IllegalArgumentException) {
            throw UsageError(e.message ?: "Bad input")
        } catch (e: NightProcessor.AlreadyProcessed) {
            throw UsageError("${e.message}. Use another --at time.")
        } catch (e: CliktError) {
            throw e
        } catch (e: Exception) {
            throw CliktError(e.message ?: e.toString(), e)
        } finally {
            model.close()
        }
    }

    private fun report(cmd: CliktCommand, r: NightProcessor.Processed) {
        cmd.echo("🌙 Night saved: ${r.nightPath}")
        if (r.moments.isEmpty()) cmd.echo("   No favourite moments found in this one.")
        else cmd.echo("✨ ${r.moments.size} moment${if (r.moments.size == 1) "" else "s"}:")
        r.moments.zip(r.momentPaths).forEach { (m, path) ->
            val day = m.date?.let(::shortDay) ?: "date unknown"
            cmd.echo("   ${m.emoji} ${m.title}  ($day)  $path")
        }
        r.night.dreams.forEach { cmd.echo("💭 ${it.text}") }
    }
}

/**
 * Opens the model on first use, so a night with nothing said never loads a multi-GB model.
 * The name comes from the options until then, and from the model once it's open.
 */
internal class LazyModel(private val label: String, private val open: () -> LanguageModel) : LanguageModel, AutoCloseable {
    private var model: LanguageModel? = null

    override val name: String get() = model?.name ?: label

    override fun complete(request: LlmRequest): String = (model ?: open().also { model = it }).complete(request)

    override fun close() {
        (model as? AutoCloseable)?.close()
    }
}

private val AT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** Parses `--at`; without it, [fallback] (now, or a file's time) in the space's time zone. */
internal fun whenTalked(at: String?, zone: ZoneId, fallback: java.time.LocalDateTime = java.time.LocalDateTime.now(zone)): Pair<LocalDateTime, UtcOffset> {
    val local = if (at == null) {
        fallback.truncatedTo(ChronoUnit.MINUTES)
    } else {
        runCatching { java.time.LocalDateTime.parse(at.trim(), AT_FORMAT) }
            .getOrElse { throw UsageError("--at must look like \"2026-10-24 22:41\"") }
    }
    val offsetSeconds = zone.rules.getOffset(local).totalSeconds
    return local.toKotlinLocalDateTime() to UtcOffset(seconds = offsetSeconds)
}

internal fun nowIso(): String = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString()
