package app.dream2gether.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.dream2gether.core.space.LastNight

/**
 * "🌙 Last night: 3 favourite moments", posted when overnight processing finds moments. Silent
 * (it lands at 3 am), and the lock screen shows only that moments are ready, not what they are.
 */
object MorningNotice {
    private const val CHANNEL = "last-night"
    private const val ID = 301

    @SuppressLint("MissingPermission") // checked just below
    fun post(context: Context, card: LastNight) {
        if (card.moments.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName("Last night").build(),
        )
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val hidden = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("🌙 Last night's moments are ready")
            .build()
        val text = card.moments.joinToString(" · ")
        manager.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.star_on)
                .setContentTitle(card.headline)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(card.moments.joinToString("\n")))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(hidden)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}
