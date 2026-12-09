package app.dream2gether.android

/**
 * Where a file picked with the system file picker really lives (B-505). The phone's own storage,
 * Downloads and USB drives are local; anything else (Drive, OneDrive, Dropbox, …) may upload what
 * you save there. Told apart by the picker's provider (the URI authority).
 */
object CloudPlaces {
    private val LOCAL = setOf(
        "com.android.externalstorage.documents", // phone storage, SD cards, USB sticks
        "com.android.providers.downloads.documents", // Downloads
        "com.android.providers.media.documents",
        "com.android.mtp.documents", // a camera or another device over USB
    )

    private val KNOWN = mapOf(
        "com.google.android.apps.docs.storage" to "Google Drive",
        "com.google.android.apps.docs.storage.legacy" to "Google Drive",
        "com.microsoft.skydrive.content.StorageAccessProvider" to "OneDrive",
        "com.dropbox.product.android.dbapp.document_provider.documents" to "Dropbox",
        "org.nextcloud.documents" to "Nextcloud",
        "com.box.android.documents" to "Box",
    )

    /** A name for a place that isn't on this phone, or null when it is. */
    fun cloudName(authority: String?): String? = when {
        authority == null || authority in LOCAL -> null
        else -> KNOWN[authority] ?: "another app's storage"
    }
}
