package app.dream2gether.android

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import app.dream2gether.core.model.Night
import app.dream2gether.core.process.PendingRecording
import app.dream2gether.core.process.RecordedNight
import app.dream2gether.core.space.TreeSpaceStore
import java.io.File

/**
 * Finished recordings wait in app-private storage until they're safely in the space folder.
 * Nothing is deleted here before the space has it, so a full disk, a missing folder or a crash
 * never loses a night: the app just tries again next time.
 */
object PendingRecordings {
    data class Result(val saved: List<Night>, val waiting: Int, val error: String?)

    fun dir(context: Context): File = File(context.filesDir, "recordings").apply { mkdirs() }

    fun add(context: Context, pending: PendingRecording) {
        File(dir(context), "${pending.id}.json").writeText(pending.toJson())
    }

    /** Moves every waiting recording into the space. Call off the main thread. */
    fun saveAll(context: Context): Result {
        val waiting = dir(context).listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
        if (waiting.isEmpty()) return Result(emptyList(), 0, null)
        val folder = SpacePrefs(context).folder ?: return Result(emptyList(), waiting.size, "Choose a space folder first")
        val root = DocumentFile.fromTreeUri(context, folder) ?: return Result(emptyList(), waiting.size, "The space folder is gone")
        val store = TreeSpaceStore(SafDocNode(context.contentResolver, root))

        val saved = mutableListOf<Night>()
        var error: String? = null
        for (json in waiting) {
            val pending = runCatching { PendingRecording.fromJson(json.readText()) }.getOrNull() ?: continue
            val audio = File(json.parentFile, pending.audio)
            if (!audio.exists()) { json.delete(); continue }
            try {
                saved += RecordedNight.save(store, pending, audio.readBytes())
                audio.delete()
                json.delete()
            } catch (e: RecordedNight.Exists) {
                // Saved on an earlier try that crashed before cleaning up.
                audio.delete()
                json.delete()
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
        }
        val left = dir(context).listFiles { f -> f.extension == "json" }.orEmpty().size
        return Result(saved, left, error)
    }
}
