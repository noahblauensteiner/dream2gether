package app.dream2gether.cli

import app.dream2gether.core.recap.HandoverExport
import app.dream2gether.core.recap.YearMonthKey
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.optional
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.outputStream
import kotlin.io.path.relativeTo
import kotlin.io.path.writeText

/**
 * `d2g export 2026-10`: the month's journal handover bundle (docs/journal-handover-format.md),
 * as a folder and a zip, outside the space. The only thing meant to leave the vault, so private
 * moments, full nights and transcripts stay behind.
 */
class Export(private val audioTools: AudioTools) : CliktCommand(name = "export") {
    override fun help(context: Context) =
        "Make the month's journal handover: fav-moments-YYYY-MM.md with its photos and voice clips, as a folder and a zip."

    private val month by argument("MONTH", help = "YYYY-MM (default: this month)").optional()
    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val out by option("--out", help = "Where the bundle goes (default: ~/Desktop, else your home folder). Not inside the space.").path()
    private val noClips by option("--no-clips", help = "Leave the voice clips out").flag()
    private val replace by option("--replace", help = "Overwrite an earlier export of this month").flag()

    override fun run() {
        val (store, spaceNote) = NightCommands.openSpace(space)
        val period = try {
            month?.let(YearMonthKey::parse) ?: LocalDate.now(ZoneId.of(spaceNote.timezone)).let { YearMonthKey(it.year, it.monthValue) }
        } catch (e: IllegalArgumentException) {
            throw UsageError(e.message ?: "Bad month")
        }
        val home = Path.of(System.getProperty("user.home"))
        val target = (out ?: home.resolve("Desktop").takeIf { it.isDirectory() } ?: home).toAbsolutePath().normalize()
        val root = store.root.toAbsolutePath().normalize()
        if (target.startsWith(root)) {
            throw UsageError("Put the export outside the space ($root), or Obsidian shows every moment twice. Use --out.")
        }

        val bundle = HandoverExport(store, ::nowIso).build(period, voiceClips = !noClips)
        val dir = target.resolve(bundle.folder)
        val zip = target.resolve("${bundle.folder}.zip")
        if (dir.exists() || zip.exists()) {
            if (!replace) throw UsageError("$dir already exists. Use --replace to overwrite it.")
            // Only ever delete what an earlier export made.
            if (dir.exists() && !dir.resolve(bundle.markdownFile).isRegularFile()) {
                throw UsageError("$dir isn't an earlier export (no ${bundle.markdownFile}); not touching it.")
            }
            if (dir.exists()) dir.toFile().deleteRecursively()
            Files.deleteIfExists(zip)
        }

        try {
            dir.createDirectories()
            dir.resolve(bundle.markdownFile).writeText(bundle.markdown)
            for (p in bundle.photos) {
                val to = dir.resolve(p.to).also { it.parent.createDirectories() }
                root.resolve(p.from).copyTo(to)
            }
            for (c in bundle.clips) {
                val to = dir.resolve(c.to).also { it.parent.createDirectories() }
                audioTools.cut(root.resolve(c.from), c.fromMs, c.toMs, to)
            }
            zipFolder(dir, zip)
        } catch (e: Exception) {
            throw CliktError(e.message ?: e.toString(), e)
        }

        val moments = Regex("<!-- moment: ").findAll(bundle.markdown).count()
        echo("📦 ${bundle.folder}: $moments moments, ${bundle.photos.size} photos, ${bundle.clips.size} voice clips")
        echo("   Folder: $dir")
        echo("   Zip:    $zip")
        echo("   Private moments, full nights and transcripts stayed home.")
    }

    private fun zipFolder(dir: Path, zip: Path) {
        ZipOutputStream(zip.outputStream()).use { z ->
            Files.walk(dir).use { paths ->
                paths.filter { it.isRegularFile() }.sorted().forEach { f ->
                    z.putNextEntry(ZipEntry("${dir.fileName}/${f.relativeTo(dir).toString().replace('\\', '/')}"))
                    Files.copy(f, z)
                    z.closeEntry()
                }
            }
        }
    }
}
