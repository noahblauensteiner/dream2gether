package app.dream2gether.cli

import app.dream2gether.core.backup.Backup
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.path
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.absolute
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.inputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.outputStream

/** Asks for a passphrase without echoing it. `null` = no terminal to ask on. */
fun interface Secrets {
    fun read(prompt: String): CharArray?
}

val consoleSecrets = Secrets { prompt -> System.console()?.readPassword("%s", prompt) }

private fun passphrase(secrets: Secrets, confirm: Boolean): CharArray {
    val first = secrets.read("Passphrase: ") ?: throw UsageError("Run this in a terminal so it can ask for the passphrase.")
    if (first.size < Backup.MIN_PASSPHRASE) throw UsageError("Use a passphrase of at least ${Backup.MIN_PASSPHRASE} characters.")
    if (confirm) {
        val again = secrets.read("Same passphrase again: ") ?: throw UsageError("No passphrase given.")
        val same = first.contentEquals(again)
        again.fill(' ')
        if (!same) throw UsageError("The two passphrases differ.")
    }
    return first
}

private fun sizeLabel(bytes: Long) = if (bytes >= 1_000_000) "%.1f MB".format(bytes / 1_000_000.0) else "${(bytes + 999) / 1000} KB"

/** `d2g backup`: the whole space, encrypted, as `dream2gether-backup-YYYY-MM-DD.d2g` outside it (B-405). */
class BackupCommand(private val secrets: Secrets) : CliktCommand(name = "backup") {
    override fun help(context: Context) =
        "Seal the whole space (notes, audio, photos, Obsidian settings) into one encrypted .d2g file, for a USB stick or another disk."

    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val out by option("--out", help = "Folder for the backup file (default: ~/Desktop, else your home folder). Not inside the space.").path()

    override fun run() {
        val (store, _) = NightCommands.openSpace(space)
        val root = store.root.toAbsolutePath().normalize()
        val home = Path.of(System.getProperty("user.home"))
        val dir = (out ?: home.resolve("Desktop").takeIf { it.isDirectory() } ?: home).toAbsolutePath().normalize()
        if (dir.startsWith(root)) throw UsageError("Put the backup outside the space ($root), or it would back itself up next time. Use --out.")
        dir.createDirectories()

        val today = kotlinx.datetime.LocalDate.parse(java.time.LocalDate.now().toString())
        val base = Backup.fileName(today).removeSuffix(".d2g")
        val file = generateSequence(1) { it + 1 }.map { n -> dir.resolve(if (n == 1) "$base.d2g" else "$base-$n.d2g") }.first { !it.exists() }

        val pass = passphrase(secrets, confirm = true)
        val tmp = dir.resolve(".${file.fileName}.part")
        val summary = try {
            tmp.outputStream().buffered().use { Backup.write(store, it, pass) }
                .also { Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE) }
        } catch (e: Exception) {
            tmp.deleteIfExists()
            throw CliktError(e.message ?: e.toString(), e)
        } finally {
            pass.fill(' ')
        }
        echo("🔐 Backed up ${summary.files} files (${sizeLabel(summary.bytes)}) → $file (${sizeLabel(file.fileSize())})")
        echo("   Keep the passphrase safe: without it nobody, not even you, can open this file.")
    }
}

/** `d2g restore FILE DIR`: opens a backup into a new, empty folder (B-405). */
class RestoreCommand(private val secrets: Secrets) : CliktCommand(name = "restore") {
    override fun help(context: Context) = "Open a .d2g backup into DIR (new or empty), ready for Obsidian and the phones."

    private val file by argument("FILE").path(mustExist = true)
    private val dir by argument("DIR").path()

    override fun run() {
        if (!file.isRegularFile()) throw UsageError("$file isn't a file.")
        val root = dir.absolute().normalize()
        if (!root.isEmptyDir()) throw UsageError("$root isn't empty. Restore into a new folder, so nothing gets mixed up.")
        root.createDirectories()
        val pass = passphrase(secrets, confirm = false)
        val summary = try {
            file.inputStream().buffered().use { Backup.restore(it, pass, FileSpaceStore(root)) }
        } catch (e: Backup.WrongPassphrase) {
            // The first chunk failed, so nothing was written.
            throw CliktError(e.message ?: "Wrong passphrase")
        } catch (e: Exception) {
            throw CliktError("${e.message ?: e}\n   What was restored so far is in $root; delete it before trying again.", e)
        } finally {
            pass.fill(' ')
        }
        echo("📂 Restored ${summary.files} files (${sizeLabel(summary.bytes)}) into $root")
        if (root.resolve("space.md").exists()) echo("   Open it in Obsidian: Open folder as vault → $root")
        else echo("   ⚠️ No space.md in it: this may not be a whole space.")
    }
}
