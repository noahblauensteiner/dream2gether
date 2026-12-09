package app.dream2gether.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import app.dream2gether.core.recap.HandoverExport
import app.dream2gether.core.recap.HandoverZip
import app.dream2gether.core.recap.YearMonthKey
import java.io.File
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/**
 * The month's handover zip on the phone (B-404b, docs/journal-handover-format.md). It's built in
 * the app's cache; only what you send from the share sheet or save with "Save to…" leaves the
 * app. Private moments, full nights and transcripts never get in.
 */
object MonthExport {
    data class Done(val file: File, val moments: Int, val photos: Int, val clips: Int, val missing: Int) {
        val name: String get() = file.name
    }

    /** Blocking: call off the main thread. */
    fun build(context: Context, session: SpaceSession, month: YearMonthKey, voiceClips: Boolean, progress: (Int, Int) -> Unit): Done {
        val store = session.store() ?: error("Choose the space folder again")
        val bundle = HandoverExport(store) { OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString() }.build(month, voiceClips)
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.filter { it.name.endsWith(".zip") }?.forEach { it.delete() }
        val file = File(dir, "${bundle.folder}.zip")
        val written = try {
            file.outputStream().buffered().use { out ->
                HandoverZip.write(bundle, store, out, cutter = { clip ->
                    HandoverZip.wavClip(store, clip) ?: session.uriOf(clip.from)?.let { ClipCutter.cut(context, it, clip.fromMs, clip.toMs) }
                }, progress = progress)
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        val moments = Regex("<!-- moment: ").findAll(bundle.markdown).count()
        return Done(file, moments, written.photos, written.clips, written.missing.size)
    }

    fun share(context: Context, done: Done) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", done.file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share ${done.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Copies the zip to where you picked with "Save to…". Blocking. */
    fun saveTo(context: Context, done: Done, target: Uri) {
        val out = context.contentResolver.openOutputStream(target) ?: error("Can't write there")
        out.use { o -> done.file.inputStream().use { it.copyTo(o) } }
    }

    fun sizeLabel(bytes: Long): String = when {
        bytes >= 1_000_000 -> "%.1f MB".format(bytes / 1_000_000.0)
        else -> "${(bytes + 999) / 1000} KB"
    }
}
