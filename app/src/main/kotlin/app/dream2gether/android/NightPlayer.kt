package app.dream2gether.android

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri

/** Plays one night's recording at a time, straight from the space folder. */
class NightPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    var playing: String? = null
        private set

    /** Starts [id] (stopping anything else), or stops it if it's the one playing. Returns what plays now. */
    fun toggle(id: String, uri: Uri, onDone: () -> Unit): String? {
        val wasPlaying = playing
        stop()
        if (wasPlaying == id) return null
        player = MediaPlayer().apply {
            setDataSource(context, uri)
            setOnCompletionListener { stop(); onDone() }
            prepare()
            start()
        }
        playing = id
        return id
    }

    fun stop() {
        player?.release()
        player = null
        playing = null
    }
}
