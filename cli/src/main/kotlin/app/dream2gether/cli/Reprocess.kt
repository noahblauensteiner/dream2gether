package app.dream2gether.cli

import app.dream2gether.core.model.NightId
import app.dream2gether.core.process.NightReprocessor
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.groups.provideDelegate
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists

class Reprocess(
    private val openModel: ModelOpener,
    private val openStt: SttOpener,
    private val audioTools: AudioTools,
) : CliktCommand(name = "reprocess") {
    override fun help(context: Context) =
        "Pick the moments of a night again (new model or prompt). Moments you edited, starred or collected stay."

    private val night by argument("NIGHT", help = "Night id (s-2026-10-24-2241-noah) or its note's path")
    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val retranscribe by option("--retranscribe", help = "Transcribe the night's audio again first (e.g. with a better whisper model)").flag()
    private val whisper by WhisperOptions()
    private val llm by LlmOptions()

    override fun run() {
        val (store, _) = NightCommands.openSpace(space)
        val id = try {
            NightId(night.substringAfterLast('/').removeSuffix(".md"))
        } catch (e: IllegalArgumentException) {
            throw UsageError("$night isn't a night id like s-2026-10-24-2241-noah")
        }
        val current = SpaceReader.night(store, id) ?: throw UsageError("No night $id in this space")

        var sttName: String? = null
        val transcript = if (!retranscribe) null else {
            val audio = current.audioFile ?: throw UsageError("$id has no audio (typed chat), so there's nothing to transcribe")
            val stt = openStt(whisper)
            sttName = stt.name
            val wav = Files.createTempFile("d2g-night", ".wav")
            try {
                audioTools.toWhisperWav(store.root.resolve(SpaceLayout.audio(id, audio.substringAfterLast('.'))), wav)
                echo("Transcribing again with ${stt.name}…")
                val spaceNote = SpaceReader.space(store)
                val hint = (spaceNote.members.map { it.name } + spaceNote.glossaryPeople + spaceNote.glossaryPlaces).joinToString(", ")
                stt.transcribe(wav.toString(), spaceNote.language, hint.ifBlank { null })
            } finally {
                wav.deleteIfExists()
            }
        }

        val model = LazyModel(llm.label()) { openModel(llm) { echo(it) } }
        val r = try {
            NightReprocessor(store, model, ::nowIso).reprocess(id, transcript, sttName)
        } catch (e: Exception) {
            throw if (e is CliktError) e else CliktError(e.message ?: e.toString(), e)
        } finally {
            model.close()
        }

        echo("🌙 $id re-processed with ${r.night.processing?.llmModel}")
        r.kept.forEach { echo("   ✋ kept (edited or loved): ${it.emoji} ${it.title}") }
        r.refreshed.forEach { echo("   🔄 refreshed: ${it.emoji} ${it.title}") }
        r.added.forEach { echo("   ✨ new: ${it.emoji} ${it.title}") }
        r.removed.forEach { echo("   🗑️ removed: $it") }
    }
}
