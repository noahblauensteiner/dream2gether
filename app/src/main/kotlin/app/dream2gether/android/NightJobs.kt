package app.dream2gether.android

import android.content.Context
import app.dream2gether.core.model.NightId
import app.dream2gether.core.process.NightReprocessor
import app.dream2gether.core.process.NightTranscriber
import app.dream2gether.core.space.NightRow
import app.dream2gether.core.space.SpaceStore
import app.dream2gether.llama.LlamaAndroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/** What's happening to a night: a step that's running, or the last error. */
data class NightJob(val text: String, val running: Boolean)

/**
 * Processing nights on the phone while the app is open: transcribing, then picking the moments.
 * Runs outside the screen's lifecycle, so turning the phone or leaving the list doesn't stop it.
 * One model is in memory at a time: whisper is freed before llama loads. Overnight processing
 * comes with B-204.
 */
object NightJobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutable = MutableStateFlow<Map<String, NightJob>>(emptyMap())

    /** Night id → its job. Finished jobs disappear; failed ones stay with their error. */
    val state: StateFlow<Map<String, NightJob>> = mutable.asStateFlow()

    /** Transcribes the recording, then picks the moments if a moment-picking model is installed. */
    fun transcribe(context: Context, session: SpaceSession, night: NightRow, onDone: () -> Unit) =
        launchJob(context, night, TRANSCRIBING, onDone) { app, step ->
            val models = ModelStore(app)
            val model = models.speech() ?: error("Add a speech model first: tap Models")
            val uri = night.audioPath?.let(session::uriOf) ?: error("The recording isn't in the folder")
            val store = session.store() ?: error("Choose the space folder again")
            val wav = File.createTempFile("night", ".wav", app.cacheDir)
            try {
                AudioDecoder.toWhisperWav(app, uri, wav)
                NightTranscriber(store, WhisperAndroid(model), ::now).transcribe(night.id, wav.path)
            } finally {
                wav.delete()
            }
            val llm = models.language() ?: return@launchJob
            step(PICKING)
            pick(store, llm, night.id)
        }

    /** Picks the moments of a transcribed night (e.g. after adding the model later). */
    fun pickMoments(context: Context, session: SpaceSession, night: NightRow, onDone: () -> Unit) =
        launchJob(context, night, PICKING, onDone) { app, _ ->
            val llm = ModelStore(app).language() ?: error("Add a moment-picking model first: tap Models")
            val store = session.store() ?: error("Choose the space folder again")
            pick(store, llm, night.id)
        }

    private fun pick(store: SpaceStore, model: File, id: NightId) {
        LlamaAndroid(model).use { NightReprocessor(store, it, ::now).reprocess(id) }
    }

    private fun launchJob(
        context: Context,
        night: NightRow,
        first: String,
        onDone: () -> Unit,
        work: (app: Context, step: (String) -> Unit) -> Unit,
    ) {
        val id = night.id.value
        if (mutable.value[id]?.running == true) return
        set(id, NightJob(first, running = true))
        val app = context.applicationContext
        scope.launch {
            val result = runCatching { work(app) { text -> set(id, NightJob(text, running = true)) } }
            mutable.update { jobs ->
                result.fold(
                    onSuccess = { jobs - id },
                    onFailure = { e -> jobs + (id to NightJob("⚠️ ${e.message ?: e}", running = false)) },
                )
            }
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    private fun set(id: String, job: NightJob) = mutable.update { it + (id to job) }

    const val TRANSCRIBING = "Transcribing… keep the app open"
    const val PICKING = "Picking moments… keep the app open"

    private fun now() = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString()
}
