package app.dream2gether.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.Space
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.TreeSpaceStore
import java.time.ZoneId

/** What the home screen shows once a space is open. */
data class SpaceSummary(val space: Space, val nights: Int, val moments: Int)

/** Opening, creating and remembering the space folder. All calls do file I/O: keep them off the main thread. */
class SpaceSession(private val context: Context) {
    val prefs = SpacePrefs(context)

    sealed interface State {
        data object NoFolder : State
        data class NeedsSpace(val folder: Uri, val folderName: String, val notEmpty: Boolean) : State
        data class Open(val folder: Uri, val summary: SpaceSummary) : State
    }

    /** Called with the folder the picker returned: keep access to it across restarts. */
    fun choose(folder: Uri): State {
        context.contentResolver.takePersistableUriPermission(
            folder,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        prefs.folder = folder
        prefs.me = null
        return load()
    }

    fun load(): State {
        val folder = prefs.folder ?: return State.NoFolder
        val stillAllowed = context.contentResolver.persistedUriPermissions.any { it.uri == folder && it.isWritePermission }
        val root = DocumentFile.fromTreeUri(context, folder)
        if (!stillAllowed || root == null || !root.isDirectory) {
            prefs.folder = null
            return State.NoFolder
        }
        val store = TreeSpaceStore(SafDocNode(context.contentResolver, root))
        if (!store.exists(SpaceLayout.SPACE_NOTE)) {
            return State.NeedsSpace(folder, root.name.orEmpty(), notEmpty = root.listFiles().isNotEmpty())
        }
        val summary = SpaceSummary(
            space = SpaceReader.space(store),
            nights = SpaceReader.nights(store).size,
            moments = SpaceReader.moments(store).size,
        )
        return State.Open(folder, summary)
    }

    /** Creates a space in the chosen folder with you (and optionally your partner) as members. */
    fun create(folder: Uri, spaceName: String, myName: String, partnerName: String?): State {
        val root = DocumentFile.fromTreeUri(context, folder) ?: error("Folder is gone")
        val me = Member(Member.idFrom(myName), myName.trim())
        val members = listOfNotNull(
            me,
            partnerName?.takeIf { it.isNotBlank() }?.let { Member(Member.idFrom(it), it.trim()) }?.takeIf { it.id != me.id },
        )
        val space = Space(name = spaceName.trim(), members = members, timezone = ZoneId.systemDefault().id)
        SpaceInit.create(TreeSpaceStore(SafDocNode(context.contentResolver, root)), space)
        prefs.me = me.id
        return load()
    }

    fun forget() {
        prefs.folder?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        prefs.folder = null
        prefs.me = null
    }
}
