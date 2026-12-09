package app.dream2gether.android

import android.content.Context
import android.net.Uri
import androidx.core.content.edit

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

    private companion object {
        const val FOLDER = "folder"
        const val ME = "me"
    }
}
