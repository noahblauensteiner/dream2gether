package app.dream2gether.android

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.dream2gether.core.models.InstalledModel
import app.dream2gether.core.models.Models
import java.io.File

/**
 * Model files in the app's own storage (never the space folder, never downloaded by the app).
 * You get them onto the phone yourself, e.g. copied from the Mac, then pick them here once.
 */
class ModelStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "models").apply { mkdirs() }

    fun installed(): List<InstalledModel> =
        dir.listFiles().orEmpty().filter { it.isFile }.mapNotNull { f ->
            Models.kindOf(f.name)?.let { InstalledModel(f.name, it, f.length()) }
        }.sortedBy { it.file }

    fun file(model: InstalledModel): File = File(dir, model.file)

    /** The speech model to use on this phone, or null if none is installed. */
    fun speech(): File? = Models.pickSpeech(installed(), ramGb())?.let(::file)

    /** The language model (picks moments) to use on this phone, or null if none is installed. */
    fun language(): File? = Models.pickLanguage(installed(), ramGb())?.let(::file)

    /** Copies a picked file in, after checking it's a model. Call off the main thread. */
    fun import(uri: Uri, onProgress: (copied: Long, total: Long) -> Unit): InstalledModel {
        val (name, size) = nameAndSize(uri)
        val head = context.contentResolver.openInputStream(uri)?.use { readHead(it) } ?: error("Can't read the file")
        val kind = Models.check(name, head)
        val part = File(dir, "$name.part")
        context.contentResolver.openInputStream(uri)?.use { input ->
            part.outputStream().use { out ->
                val buf = ByteArray(BUFFER)
                var copied = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    copied += n
                    onProgress(copied, size)
                }
            }
        } ?: error("Can't read the file")
        val target = File(dir, name)
        target.delete()
        check(part.renameTo(target)) { "Can't save $name" }
        return InstalledModel(name, kind, target.length())
    }

    fun remove(model: InstalledModel) {
        file(model).delete()
    }

    fun ramGb(): Int {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return ((info.totalMem + GB / 2) / GB).toInt()
    }

    /** The file's first bytes. (InputStream.readNBytes needs Android 13; the app runs on 10.) */
    private fun readHead(input: java.io.InputStream): ByteArray {
        val head = ByteArray(HEAD_BYTES)
        var got = 0
        while (got < head.size) {
            val n = input.read(head, got, head.size - got)
            if (n < 0) break
            got += n
        }
        return head.copyOf(got)
    }

    private fun nameAndSize(uri: Uri): Pair<String, Long> {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0) ?: "model.bin"
                val size = if (c.isNull(1)) -1L else c.getLong(1)
                return name to size
            }
        }
        return (uri.lastPathSegment ?: "model.bin") to -1L
    }

    private companion object {
        const val HEAD_BYTES = 16
        const val BUFFER = 1 shl 20
        const val GB = 1L shl 30
    }
}
