package app.dream2gether.android

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.NightId
import app.dream2gether.core.notes.shortDay
import app.dream2gether.core.process.PendingRecording
import app.dream2gether.core.record.AutoStop
import app.dream2gether.core.record.Levels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toKotlinLocalDateTime
import java.io.File
import java.time.ZoneId

/**
 * Records tonight's chat. Runs as a foreground service of type microphone, so it keeps going with
 * the screen off; its notification is the "mic is on" sign. Stops on tap, after a few quiet
 * minutes, or at the cap (core's [AutoStop]), then hands the file to [PendingRecordings].
 */
class RecorderService : Service() {
    private class Active(
        val by: String,
        val question: String?,
        val at: LocalDateTime,
        val offset: UtcOffset,
        val file: File,
        val recorder: MediaRecorder,
        val startedMs: Long,
        val autoStop: AutoStop,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var active: Active? = null
    private var ticker: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent.getStringExtra(EXTRA_BY) ?: return stopNow(), intent.getStringExtra(EXTRA_QUESTION))
            ACTION_STOP -> finish("Stopped.")
            ACTION_DISCARD -> discard()
        }
        return START_NOT_STICKY
    }

    private fun stopNow(): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    private fun start(by: String, question: String?) {
        if (active != null) return
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

        val zone = ZoneId.systemDefault()
        val now = java.time.LocalDateTime.now(zone).withNano(0)
        val at = now.toKotlinLocalDateTime()
        val file = File(PendingRecordings.dir(this), "${NightId.of(at, by)}.m4a")
        val recorder = try {
            newRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(SAMPLE_RATE)
                setAudioEncodingBitRate(BIT_RATE)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            RecordingBus.set(RecordingBus.State.Failed("Can't use the microphone: ${e.message}"))
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val a = Active(by, question, at, UtcOffset(seconds = zone.rules.getOffset(now).totalSeconds), file, recorder, System.currentTimeMillis(), AutoStop())
        active = a
        RecordingBus.set(RecordingBus.State.Recording(0, Levels.FLOOR_DB))
        ticker = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                val db = Levels.peakDb(runCatching { a.recorder.maxAmplitude }.getOrDefault(0))
                val decision = a.autoStop.feed(db, TICK_MS)
                RecordingBus.set(RecordingBus.State.Recording(System.currentTimeMillis() - a.startedMs, db))
                when (decision) {
                    AutoStop.Decision.STOP_SILENCE -> { finish("Stopped after a few quiet minutes."); break }
                    AutoStop.Decision.STOP_MAX -> { finish("Stopped at the 30-minute cap."); break }
                    AutoStop.Decision.CONTINUE -> Unit
                }
            }
        }
    }

    /** Ends the recording and moves it into the space. A too-short or broken file is dropped. */
    private fun finish(why: String) {
        val a = active ?: return
        active = null
        ticker?.cancel()
        val ok = runCatching { a.recorder.stop() }.isSuccess
        a.recorder.release()
        val seconds = ((System.currentTimeMillis() - a.startedMs) / 1000).toInt()
        if (!ok || seconds < 1) {
            a.file.delete()
            RecordingBus.set(RecordingBus.State.Discarded("Too short to keep."))
            done()
            return
        }
        PendingRecordings.add(this, PendingRecording.of(a.by, ThisPhone.device(), a.at, a.offset, seconds, a.question, "m4a"))
        SpacePrefs(this).lastRecordedEvening = DateRef.eveningOf(a.at) // tonight's bedtime nudge can stay quiet (B-502)
        RecordingBus.set(RecordingBus.State.Saving)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        scope.launch {
            val result = withContext(Dispatchers.IO) { PendingRecordings.saveAll(applicationContext) }
            NightProcessingJob.schedule(applicationContext)
            val night = result.saved.lastOrNull()
            RecordingBus.set(
                when {
                    night != null -> RecordingBus.State.Saved("${shortDay(night.recordedAt.date)} · ${minutes(night.durationS)}", why)
                    else -> RecordingBus.State.Failed(
                        "Kept safe on this phone (${result.error ?: "will retry"}). The app tries again next time it opens.",
                    )
                },
            )
            done()
        }
    }

    private fun discard() {
        val a = active ?: return
        active = null
        ticker?.cancel()
        runCatching { a.recorder.stop() }
        a.recorder.release()
        a.file.delete()
        RecordingBus.set(RecordingBus.State.Discarded("Thrown away. Nothing saved."))
        done()
    }

    private fun done() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // Killed while recording: keep what we have rather than lose the night.
        active?.let { finish("The app was closed; the recording so far is kept.") }
        scope.cancel()
        super.onDestroy()
    }

    private fun notification() = run {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName("Recording").build(),
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("🌙 Recording tonight's chat")
            .setContentText("Stops by itself after a few quiet minutes")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()

    private fun minutes(seconds: Int) = if (seconds < 60) "$seconds s" else "${(seconds + 30) / 60} min"

    companion object {
        private const val ACTION_START = "app.dream2gether.record.START"
        private const val ACTION_STOP = "app.dream2gether.record.STOP"
        private const val ACTION_DISCARD = "app.dream2gether.record.DISCARD"
        private const val EXTRA_BY = "by"
        private const val EXTRA_QUESTION = "question"
        private const val CHANNEL = "recording"
        private const val NOTIFICATION_ID = 1
        private const val SAMPLE_RATE = 44_100
        private const val BIT_RATE = 64_000
        private const val TICK_MS = 100L

        fun start(context: Context, by: String, question: String?) = ContextCompat.startForegroundService(
            context,
            Intent(context, RecorderService::class.java).setAction(ACTION_START).putExtra(EXTRA_BY, by).putExtra(EXTRA_QUESTION, question),
        )

        fun stop(context: Context) = context.startService(Intent(context, RecorderService::class.java).setAction(ACTION_STOP))

        fun discard(context: Context) = context.startService(Intent(context, RecorderService::class.java).setAction(ACTION_DISCARD))
    }
}
