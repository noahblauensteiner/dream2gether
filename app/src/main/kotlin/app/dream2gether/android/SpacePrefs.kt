package app.dream2gether.android

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import app.dream2gether.core.questions.BedtimeReminder
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Which space folder this phone uses and who "me" is. Kept on the phone only (backups are off). */
class SpacePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("space", Context.MODE_PRIVATE)

    var folder: Uri?
        get() = prefs.getString(FOLDER, null)?.let(Uri::parse)
        set(value) = prefs.edit { putString(FOLDER, value?.toString()) }

    /** Member id of the person holding this phone. */
    var me: String?
        get() = prefs.getString(ME, null)
        set(value) = prefs.edit { putString(ME, value) }

    /** When this phone last made an encrypted backup (B-405b). */
    var lastBackup: LocalDate?
        get() = prefs.getString(LAST_BACKUP, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(value) = prefs.edit { putString(LAST_BACKUP, value?.toString()) }

    /** "Later" on the backup reminder: quiet until then. */
    var backupSnoozedUntil: LocalDate?
        get() = prefs.getString(BACKUP_SNOOZE, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(value) = prefs.edit { putString(BACKUP_SNOOZE, value?.toString()) }

    /** Bedtime nudge (B-502): off until you switch it on. */
    var bedtimeOn: Boolean
        get() = prefs.getBoolean(BEDTIME_ON, false)
        set(value) = prefs.edit { putBoolean(BEDTIME_ON, value) }

    var bedtimeAt: LocalTime
        get() = BedtimeReminder.parse(prefs.getString(BEDTIME_AT, null)) ?: BedtimeReminder.DEFAULT
        set(value) = prefs.edit { putString(BEDTIME_AT, BedtimeReminder.label(value)) }

    /** The last evening this phone recorded, so the nudge skips it. */
    var lastRecordedEvening: LocalDate?
        get() = prefs.getString(LAST_EVENING, null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(value) = prefs.edit { putString(LAST_EVENING, value?.toString()) }

    /** Optional app lock (B-503). */
    var lockOn: Boolean
        get() = prefs.getBoolean(LOCK_ON, false)
        set(value) = prefs.edit { putBoolean(LOCK_ON, value) }

    private companion object {
        const val LOCK_ON = "lock_on"
        const val BEDTIME_ON = "bedtime_on"
        const val BEDTIME_AT = "bedtime_at"
        const val LAST_EVENING = "last_recorded_evening"
        const val FOLDER = "folder"
        const val ME = "me"
        const val LAST_BACKUP = "last_backup"
        const val BACKUP_SNOOZE = "backup_snooze"
    }
}
