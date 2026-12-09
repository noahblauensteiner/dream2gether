package app.dream2gether.android

import android.content.Context
import app.dream2gether.core.process.NightTranscriber
import app.dream2gether.core.space.NightRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/**
 * Transcribing nights on the phone while the app is open. Runs outside the screen's lifecycle, so
 * turning the phone or leaving the list doesn't stop it. Overnight processing comes with B-204.
 */
object NightJobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutable = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Night id → what's happening to it ("Transcribing…", or the last error). */
    val state: StateFlow<Map<String, String>> = mutable.asStateFlow()

    fun transcribe(context: Context, session: SpaceSession, night: NightRow, onDone: () -> Unit) {
        val id = night.id.value
        if (mutable.value[id] == RUNNING) return
        mutable.value = mutable.value + (id to RUNNING)
        val app = context.applicationContext
        scope.launch {
            val result = runCatching {
                val model = ModelStore(app).speech() ?: error("Add a speech model first: tap Models")
                val uri = night.audioPath?.let(session::uriOf) ?: error("The recording isn't in the folder")
                val store = session.store() ?: error("Choose the space folder again")
                val wav = File.createTempFile("night", ".wav", app.cacheDir)
                try {
                    AudioDecoder.toWhisperWav(app, uri, wav)
                    NightTranscriber(store, WhisperAndroid(model), ::now).transcribe(night.id, wav.path)
                } finally {
                    wav.delete()
                }
            }
            mutable.value = result.fold(
                onSuccess = { mutable.value - id },
                onFailure = { e -> mutable.value + (id to "⚠️ ${e.message ?: e}") },
            )
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    const val RUNNING = "Transcribing… keep the app open"

    private fun now() = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString()
}
