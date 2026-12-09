package app.dream2gether.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.questions.BedtimeReminder
import app.dream2gether.core.questions.EveningQuestion
import app.dream2gether.core.space.SpaceReader
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The opt-in bedtime nudge (B-502): "🌙 Favourite moment time?" with tonight's question.
 *
 * An inexact alarm (it may ring up to 15 minutes late), so no exact-alarm permission. There's
 * no boot receiver either (that would be another permission): the next nudge is set each time
 * one rings and each time the app opens. After a restart it comes back once you open the app.
 */
object Bedtime {
    private const val CHANNEL = "bedtime"
    private const val ID = 302
    private const val WINDOW_MS = 15 * 60 * 1000L

    fun schedule(context: Context) {
        val prefs = SpacePrefs(context)
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val ring = pending(context)
        if (!prefs.bedtimeOn) {
            alarms.cancel(ring)
            return
        }
        val zone = ZoneId.systemDefault()
        val next = BedtimeReminder.nextAt(LocalDateTime.now(zone).toKotlinLocalDateTime(), prefs.bedtimeAt)
        val at = next.toJavaLocalDateTime().atZone(zone).toInstant().toEpochMilli()
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW_MS, ring)
    }

    /** Rings: nudge unless this evening is already recorded here, then set tomorrow's. */
    fun ring(context: Context) {
        val prefs = SpacePrefs(context)
        if (prefs.bedtimeOn) {
            val evening = DateRef.eveningOf(LocalDateTime.now().toKotlinLocalDateTime())
            if (BedtimeReminder.needed(prefs.lastRecordedEvening, evening)) {
                val specials = runCatching { SpaceSession(context).store()?.let { SpaceReader.space(it).specials } }.getOrNull().orEmpty()
                post(context, EveningQuestion.forEvening(evening, specials).text)
            }
        }
        schedule(context)
    }

    @SuppressLint("MissingPermission") // checked just below
    private fun post(context: Context, question: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName("Bedtime nudge").build(),
        )
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("🌙 Favourite moment time?")
                .setContentText(question)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, BedtimeReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Wakes for [Bedtime]. Not exported: only our own alarm can send it. */
class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        Thread {
            try {
                Bedtime.ring(context.applicationContext)
            } finally {
                done.finish()
            }
        }.start()
    }
}
