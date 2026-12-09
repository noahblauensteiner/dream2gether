package app.dream2gether.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.dream2gether.core.backup.Backup
import app.dream2gether.core.model.Member
import app.dream2gether.core.model.Space
import app.dream2gether.core.space.SpaceInit
import app.dream2gether.core.process.NightQueue
import app.dream2gether.core.space.ConflictCopies
import app.dream2gether.core.space.LastNight
import app.dream2gether.core.space.NightList
import app.dream2gether.core.space.NightRow
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import app.dream2gether.core.space.TreeSpaceStore
import kotlinx.datetime.toKotlinLocalDateTime
import java.time.ZoneId

/** What the home screen shows once a space is open. */
/** [pending]: this phone's nights still to process ([NightJobs.pending]); [lastNight]: the morning card. */
data class SpaceSummary(
    val space: Space,
    val nights: List<NightRow>,
    val moments: Int,
    val pending: Int = 0,
    val lastNight: LastNight? = null,
    /** Notes changed on both phones before a sync ([ConflictCopies]). */
    val conflicts: Int = 0,
)

/** Opening, creating and remembering the space folder. All calls do file I/O: keep them off the main thread. */
class SpaceSession(val context: Context) {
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
        val nights = NightList.build(store)
        val models = ModelStore(context)
        val summary = SpaceSummary(
            space = SpaceReader.space(store),
            nights = nights,
            moments = SpaceReader.moments(store).size,
            pending = prefs.me?.let { me ->
                NightQueue.pending(nights, me, ThisPhone.device(), models.speech() != null, models.language() != null).size
            } ?: 0,
            lastNight = LastNight.of(nights, java.time.LocalDateTime.now().toKotlinLocalDateTime()),
            conflicts = ConflictCopies.find(store).size,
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

    /**
     * Opens an encrypted backup into [folder], which must be empty (B-405b). A wrong passphrase
     * writes nothing. Blocking.
     */
    fun restore(folder: Uri, backup: Uri, passphrase: CharArray, progress: (Int) -> Unit = {}): State {
        val root = DocumentFile.fromTreeUri(context, folder) ?: error("Folder is gone")
        check(root.listFiles().isEmpty()) { "Restore into an empty folder, so nothing gets mixed up." }
        val input = context.contentResolver.openInputStream(backup) ?: error("Can't read the backup")
        input.buffered().use { Backup.restore(it, passphrase, TreeSpaceStore(SafDocNode(context.contentResolver, root)), progress) }
        prefs.me = null
        return load()
    }

    /** The open space's files, or null when no folder is chosen. */
    fun store(): TreeSpaceStore? {
        val root = prefs.folder?.let { DocumentFile.fromTreeUri(context, it) } ?: return null
        return TreeSpaceStore(SafDocNode(context.contentResolver, root))
    }

    /** The space folder's name, which is also its Obsidian vault name. */
    fun folderName(): String? = prefs.folder?.let { DocumentFile.fromTreeUri(context, it) }?.name

    /** The content URI of a file in the space, e.g. a night's audio, for the media player. */
    fun uriOf(path: String): Uri? {
        val root = prefs.folder?.let { DocumentFile.fromTreeUri(context, it) } ?: return null
        return path.split('/').filter { it.isNotEmpty() }.fold(root as DocumentFile?) { dir, name -> dir?.findFile(name) }?.uri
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
