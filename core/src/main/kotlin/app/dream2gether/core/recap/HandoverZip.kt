package app.dream2gether.core.recap

import app.dream2gether.core.record.Wav
import app.dream2gether.core.space.SpaceStore
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a [HandoverExport.Bundle] as one zip (`fav-moments-2026-10/…` inside), straight from the
 * space: the phone's export (B-404b). Files are added one at a time, so a month of photos never
 * sits in memory at once.
 */
object HandoverZip {
    /** Cuts one voice clip; `null` leaves it out. The default handles `.wav`; the phone adds `.m4a`. */
    fun interface Cutter {
        fun cut(clip: HandoverExport.Clip): ByteArray?
    }

    data class Written(val photos: Int, val clips: Int, val missing: List<String>)

    fun write(
        bundle: HandoverExport.Bundle,
        store: SpaceStore,
        out: OutputStream,
        cutter: Cutter = Cutter { wavClip(store, it) },
        progress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Written {
        val total = 1 + bundle.photos.size + bundle.clips.size
        var done = 0
        val missing = mutableListOf<String>()
        var photos = 0
        var clips = 0
        ZipOutputStream(out).use { z ->
            fun add(name: String, bytes: ByteArray) {
                z.putNextEntry(ZipEntry("${bundle.folder}/$name"))
                z.write(bytes)
                z.closeEntry()
            }
            add(bundle.markdownFile, bundle.markdown.encodeToByteArray())
            progress(++done, total)
            for (p in bundle.photos) {
                val bytes = store.readBytes(p.from)
                if (bytes == null) missing += p.from else { add(p.to, bytes); photos++ }
                progress(++done, total)
            }
            for (c in bundle.clips) {
                val bytes = runCatching { cutter.cut(c) }.getOrNull()
                if (bytes == null) missing += c.from else { add(c.to, bytes); clips++ }
                progress(++done, total)
            }
        }
        return Written(photos, clips, missing)
    }

    /** A `.wav` night cut in plain Kotlin; anything else is left to the platform. */
    fun wavClip(store: SpaceStore, clip: HandoverExport.Clip): ByteArray? {
        if (!clip.from.endsWith(".wav", ignoreCase = true)) return null
        return store.readBytes(clip.from)?.let { Wav.cut(it, clip.fromMs, clip.toMs) }
    }
}
