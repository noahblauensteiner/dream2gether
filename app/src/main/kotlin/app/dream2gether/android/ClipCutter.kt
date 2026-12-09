package app.dream2gether.android

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

/**
 * Cuts a stretch of a night's `.m4a` into its own `.m4a` without re-encoding (B-404b): the
 * AAC frames are copied as they are, so it's fast and sounds exactly like the night.
 */
object ClipCutter {
    fun cut(context: Context, source: Uri, fromMs: Long, toMs: Long): ByteArray? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, source, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val fromUs = fromMs * 1000
            val toUs = toMs * 1000
            extractor.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val size = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 256 * 1024
            val buf = ByteBuffer.allocate(size.coerceAtLeast(64 * 1024))
            // A clip past the end of the recording: nothing to write, and MediaMuxer can't stop empty.
            if (extractor.readSampleData(buf, 0) < 0 || extractor.sampleTime > toUs) return null

            val tmp = File.createTempFile("clip", ".m4a", context.cacheDir)
            try {
                val muxer = MediaMuxer(tmp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    val out = muxer.addTrack(format)
                    muxer.start()
                    val info = MediaCodec.BufferInfo()
                    val first = extractor.sampleTime
                    while (true) {
                        val n = extractor.readSampleData(buf, 0)
                        val t = extractor.sampleTime
                        if (n < 0 || t > toUs) break
                        val key = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                        info.set(0, n, t - first, key)
                        muxer.writeSampleData(out, buf, info)
                        if (!extractor.advance()) break
                    }
                    muxer.stop()
                } finally {
                    muxer.release()
                }
                return tmp.readBytes()
            } finally {
                tmp.delete()
            }
        } finally {
            extractor.release()
        }
    }
}
