package app.dream2gether.android

import android.content.ContentResolver
import androidx.documentfile.provider.DocumentFile
import app.dream2gether.core.space.DocNode

/** A file or folder from the system folder picker, for [app.dream2gether.core.space.TreeSpaceStore]. */
class SafDocNode(private val resolver: ContentResolver, private val doc: DocumentFile) : DocNode {
    override val name: String get() = doc.name.orEmpty()
    override val isDirectory: Boolean get() = doc.isDirectory

    override fun child(name: String): DocNode? = doc.findFile(name)?.let { SafDocNode(resolver, it) }

    override fun children(): List<DocNode> = doc.listFiles().map { SafDocNode(resolver, it) }

    override fun createDirectory(name: String): DocNode =
        SafDocNode(resolver, doc.createDirectory(name) ?: error("Can't create folder $name"))

    // octet-stream keeps the name exactly as given (no extra extension from the provider).
    override fun createFile(name: String): DocNode =
        SafDocNode(resolver, doc.createFile("application/octet-stream", name) ?: error("Can't create file $name"))

    override fun readBytes(): ByteArray =
        resolver.openInputStream(doc.uri)?.use { it.readBytes() } ?: error("Can't read $name")

    override fun writeBytes(bytes: ByteArray) {
        // "wt" truncates: without it some providers keep the old tail of a longer file.
        resolver.openOutputStream(doc.uri, "wt")?.use { it.write(bytes) } ?: error("Can't write $name")
    }

    override fun delete() {
        doc.delete()
    }
}
