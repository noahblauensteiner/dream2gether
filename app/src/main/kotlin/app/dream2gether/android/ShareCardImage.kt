package app.dream2gether.android

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import app.dream2gether.core.space.ShareCard
import java.io.File

/**
 * Draws a moment's share card (1080×1350, the shape messengers and Instagram like) and hands it
 * to the system share sheet with the text version (B-307). The file lives in the app's cache:
 * only what you pick in the share sheet leaves the phone.
 */
object ShareCardImage {
    private const val W = 1080
    private const val H = 1350
    private const val PAD = 72f
    private val GOLD = 0xFFE9C46A.toInt()
    private val SOFT = 0xFFD9D6E8.toInt()

    fun render(context: Context, name: String, card: ShareCard.Card, photo: Bitmap?): File {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawPaint(Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H.toFloat(), 0xFF1D2140.toInt(), 0xFF0E1020.toInt(), Shader.TileMode.CLAMP)
        })
        var y = PAD
        if (photo != null) {
            val box = RectF(PAD, PAD, W - PAD, PAD + 600f)
            canvas.drawBitmap(photo, centerCrop(photo, box), box, Paint(Paint.FILTER_BITMAP_FLAG))
            y = box.bottom + 48f
        }
        val width = (W - 2 * PAD).toInt()
        y = draw(canvas, card.emoji, text(120f, SOFT), width, y, maxLines = 1) + 16f
        y = draw(canvas, card.title, text(68f, GOLD, Typeface.DEFAULT_BOLD), width, y, maxLines = 3) + 12f
        card.date?.let { y = draw(canvas, it, text(38f, SOFT and 0xB3FFFFFF.toInt()), width, y, maxLines = 1) + 32f }
        val footerTop = H - PAD - 48f
        val storyLines = (((footerTop - y - (if (card.quote != null) 140f else 0f)) / 58f).toInt()).coerceAtLeast(1)
        if (card.story.isNotBlank()) y = draw(canvas, card.story, text(42f, SOFT), width, y, maxLines = storyLines) + 28f
        card.quote?.let { q ->
            if (y < footerTop - 60f) draw(canvas, "“$q”", text(40f, GOLD, Typeface.create(Typeface.SERIF, Typeface.ITALIC)), width, y, maxLines = 2)
        }
        canvas.drawText("🌙 dream2gether", PAD, H - PAD, text(32f, SOFT and 0x80FFFFFF.toInt()))

        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "$name.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bitmap.recycle()
        return file
    }

    /** Opens the share sheet with the card picture and its text. */
    fun share(context: Context, file: File, card: ShareCard.Card) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, ShareCard.text(card))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Share “${card.title}”").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun text(size: Float, color: Int, face: Typeface = Typeface.DEFAULT) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = face
        }

    /** Draws wrapped text at [top]; returns where it ends. */
    private fun draw(canvas: Canvas, s: String, paint: TextPaint, width: Int, top: Float, maxLines: Int): Float {
        val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(PAD, top)
        layout.draw(canvas)
        canvas.restore()
        return top + layout.height
    }

    private fun centerCrop(src: Bitmap, box: RectF): Rect {
        val want = box.width() / box.height()
        val have = src.width.toFloat() / src.height
        return if (have > want) {
            val w = (src.height * want).toInt()
            val x = (src.width - w) / 2
            Rect(x, 0, x + w, src.height)
        } else {
            val h = (src.width / want).toInt()
            val y = (src.height - h) / 2
            Rect(0, y, src.width, y + h)
        }
    }
}
