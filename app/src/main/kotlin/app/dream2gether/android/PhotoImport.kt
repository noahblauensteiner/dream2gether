package app.dream2gether.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

/**
 * Photos picked for a moment are re-encoded before they go into the space: JPEG, at most
 * [MAX_SIDE] px. That drops the EXIF data (GPS included), turns HEIC into something Obsidian
 * shows, and keeps the shared folder small.
 */
object PhotoImport {
    const val MAX_SIDE = 2048
    private const val QUALITY = 85

    fun toJpeg(context: Context, uri: Uri): ByteArray {
        val bitmap = decode(context, uri, MAX_SIDE)
        return ByteArrayOutputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) { "Couldn't save the photo as JPEG" }
            bitmap.recycle()
            out.toByteArray()
        }
    }

    /** A bitmap at most [side] px, e.g. for the share card, or null if it can't be read. */
    fun load(context: Context, uri: Uri, side: Int): Bitmap? = runCatching { decode(context, uri, side) }.getOrNull()

    /** A small version for the moment screen, or null if it can't be read. */
    fun thumbnail(context: Context, uri: Uri, side: Int = 320): ImageBitmap? =
        runCatching { decode(context, uri, side).asImageBitmap() }.getOrNull()

    private fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val longest = maxOf(w, h)
            if (longest > maxSide) {
                val scale = maxSide.toDouble() / longest
                decoder.setTargetSize(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()))
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
}
