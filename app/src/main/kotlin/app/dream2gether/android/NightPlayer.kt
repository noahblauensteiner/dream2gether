package app.dream2gether.android

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper

/** Plays one recording at a time, straight from the space folder: a whole night or one moment's stretch. */
class NightPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var watcher: Runnable? = null
    var playing: String? = null
        private set

    /** Starts [id] (stopping anything else), or stops it if it's the one playing. Returns what plays now. */
    fun toggle(id: String, uri: Uri, onDone: () -> Unit): String? = toggle(id, uri, null, null, onDone)

    /** Like [toggle], but only [fromMs]–[toMs] of the recording (▶️ Hear it). */
    fun toggle(id: String, uri: Uri, fromMs: Long?, toMs: Long?, onDone: () -> Unit): String? {
        val wasPlaying = playing
        stop()
        if (wasPlaying == id) return null
        player = MediaPlayer().apply {
            setDataSource(context, uri)
            setOnCompletionListener { stop(); onDone() }
            prepare()
            if (fromMs != null && fromMs > 0) seekTo(fromMs, MediaPlayer.SEEK_CLOSEST)
            start()
        }
        playing = id
        if (toMs != null) stopAt(toMs, onDone)
        return id
    }

    fun stop() {
        watcher?.let(handler::removeCallbacks)
        watcher = null
        player?.release()
        player = null
        playing = null
    }

    private fun stopAt(toMs: Long, onDone: () -> Unit) {
        val check = object : Runnable {
            override fun run() {
                val p = player ?: return
                if (p.currentPosition >= toMs) {
                    stop()
                    onDone()
                } else {
                    handler.postDelayed(this, 100)
                }
            }
        }
        watcher = check
        handler.post(check)
    }
}
