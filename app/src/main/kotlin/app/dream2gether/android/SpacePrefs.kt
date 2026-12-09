package app.dream2gether.android

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import kotlinx.datetime.LocalDate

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

    private companion object {
        const val FOLDER = "folder"
        const val ME = "me"
        const val LAST_BACKUP = "last_backup"
        const val BACKUP_SNOOZE = "backup_snooze"
    }
}
