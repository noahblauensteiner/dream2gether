package app.dream2gether.android

import android.content.Context
import android.os.Build
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.process.NightQueue
import app.dream2gether.core.process.NightQueue.Step
import app.dream2gether.core.process.NightReprocessor
import app.dream2gether.core.process.NightTranscriber
import app.dream2gether.core.space.LastNight
import app.dream2gether.core.space.NightList
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.SpaceStore
import app.dream2gether.llama.LlamaAndroid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toKotlinLocalDateTime
import java.io.File
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

/** What's happening to a night: a step that's running, or the last error. */
data class NightJob(val text: String, val running: Boolean)

/** This phone's name in night notes (`device:`). */
object ThisPhone {
    fun device(): String = Member.idFrom(Build.MODEL ?: "android")
}

/**
 * Processing nights on the phone: transcribing, then picking the moments. Taps on a night and
 * the overnight queue ([processAll], run by [NightProcessingJob]) share this, outside any
 * screen's lifecycle. One model is in memory at a time: steps take turns, and whisper is freed
 * before llama loads.
 */
object NightJobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val heavy = Mutex()
    private val mutable = MutableStateFlow<Map<String, NightJob>>(emptyMap())
    private val finished = MutableStateFlow(0)
    private val queueLock = Any()
    private var queue: Job? = null
    @Volatile private var stopQueue = false

    /** Night id → its job. Finished jobs disappear; failed ones stay with their error. */
    val state: StateFlow<Map<String, NightJob>> = mutable.asStateFlow()

    /** Goes up each time a step finishes and the folder changed: screens reload on it. */
    val changes: StateFlow<Int> = finished.asStateFlow()

    /** Not the night's fault (no model, folder gone, recording not synced yet): don't mark it failed. */
    private class NotReady(message: String) : Exception(message)

    /** Transcribes the recording, then picks the moments if a moment-picking model is installed. */
    fun transcribe(context: Context, session: SpaceSession, id: NightId) = launchStep(context, session, id, Step.TRANSCRIBE)

    /** Picks the moments of a transcribed night (e.g. after adding the model later). */
    fun pickMoments(context: Context, session: SpaceSession, id: NightId) = launchStep(context, session, id, Step.PICK)

    /** This phone's nights that still need work ([NightQueue]). Does file I/O. */
    fun pending(context: Context, session: SpaceSession): List<NightQueue.Todo> {
        val me = session.prefs.me ?: return emptyList()
        val store = session.store() ?: return emptyList()
        val models = ModelStore(context)
        return NightQueue.pending(NightList.build(store), me, ThisPhone.device(), models.speech() != null, models.language() != null)
    }

    /**
     * Works through [pending] nights one at a time, oldest first, and returns the running queue
     * (the one already running, if any). Saves waiting recordings first.
     */
    fun processAll(context: Context, session: SpaceSession): Job {
        synchronized(queueLock) {
            stopQueue = false
            queue?.takeIf { it.isActive }?.let { return it }
            return startQueue(context.applicationContext, session).also { queue = it }
        }
    }

    private fun startQueue(app: Context, session: SpaceSession): Job =
        scope.launch {
            PendingRecordings.saveAll(app)
            val tried = mutableSetOf<NightQueue.Todo>()
            val done = mutableSetOf<NightId>()
            while (!stopQueue) {
                val todo = pending(app, session).firstOrNull { it !in tried && mutable.value[it.id.value]?.running != true } ?: break
                tried += todo
                if (runStep(app, session, todo.id, todo.step)) done += todo.id
            }
            if (done.isNotEmpty()) runCatching { morningNotice(app, session, done) }
        }

    /** Tell them in the morning, if last night is among the nights just done and has moments. */
    private fun morningNotice(app: Context, session: SpaceSession, done: Set<NightId>) {
        val store = session.store() ?: return
        val card = LastNight.of(NightList.build(store), java.time.LocalDateTime.now().toKotlinLocalDateTime()) ?: return
        if (card.nights.any { it in done }) MorningNotice.post(app, card)
    }

    /** The system wants its resources back: finish the night in hand, then stop. */
    fun stopAfterCurrent() {
        stopQueue = true
    }

    private fun launchStep(context: Context, session: SpaceSession, id: NightId, step: Step) {
        if (mutable.value[id.value]?.running == true) return
        set(id, WAITING)
        val app = context.applicationContext
        scope.launch { runStep(app, session, id, step) }
    }

    /** True when the step worked (or had nothing to do). */
    private suspend fun runStep(app: Context, session: SpaceSession, id: NightId, step: Step): Boolean {
        set(id, WAITING)
        val result = runCatching {
            heavy.withLock {
                val store = session.store() ?: throw NotReady("Choose the space folder again")
                val night = SpaceReader.night(store, id) ?: throw NotReady("That night isn't in the folder any more")
                when (step) {
                    Step.TRANSCRIBE -> {
                        if (night.status != NightStatus.RECORDED && night.status != NightStatus.FAILED) return@withLock
                        set(id, TRANSCRIBING)
                        transcribeNow(app, session, store, id, night.audioFile ?: throw NotReady("This night has no recording"))
                        val llm = ModelStore(app).language() ?: return@withLock
                        set(id, PICKING)
                        pickNow(store, llm, id)
                    }
                    Step.PICK -> {
                        if (night.status != NightStatus.TRANSCRIBED && night.status != NightStatus.FAILED) return@withLock
                        val llm = ModelStore(app).language() ?: throw NotReady("Add a moment-picking model first: tap Models")
                        set(id, PICKING)
                        pickNow(store, llm, id)
                    }
                }
            }
        }
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error != null && error !is NotReady) {
            runCatching { session.store()?.let { NightQueue.markFailed(it, id, message(error)) } }
        }
        mutable.update { jobs ->
            if (error == null) jobs - id.value else jobs + (id.value to NightJob("⚠️ ${message(error)}", running = false))
        }
        finished.update { it + 1 }
        return error == null
    }

    private fun transcribeNow(app: Context, session: SpaceSession, store: SpaceStore, id: NightId, audioFile: String) {
        val model = ModelStore(app).speech() ?: throw NotReady("Add a speech model first: tap Models")
        val uri = session.uriOf(SpaceLayout.audio(id, audioFile.substringAfterLast('.')))
            ?: throw NotReady("The recording isn't in the folder (yet)")
        val wav = File.createTempFile("night", ".wav", app.cacheDir)
        try {
            AudioDecoder.toWhisperWav(app, uri, wav)
            NightTranscriber(store, WhisperAndroid(model), ::now).transcribe(id, wav.path)
        } finally {
            wav.delete()
        }
    }

    private fun pickNow(store: SpaceStore, model: File, id: NightId) {
        LlamaAndroid(model).use { NightReprocessor(store, it, ::now).reprocess(id) }
    }

    private fun set(id: NightId, text: String) = mutable.update { it + (id.value to NightJob(text, running = true)) }

    private fun message(e: Throwable) = e.message ?: e.toString()

    const val WAITING = "Waiting for the night before…"
    const val TRANSCRIBING = "Transcribing… keep the app open"
    const val PICKING = "Picking moments… keep the app open"

    private fun now() = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString()
}
