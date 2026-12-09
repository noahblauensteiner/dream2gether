package app.dream2gether.android

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which picked places are off the phone (B-505). */
class CloudPlacesTest {
    @Test
    fun local_places_are_quiet() {
        assertNull(CloudPlaces.cloudName("com.android.externalstorage.documents"))
        assertNull(CloudPlaces.cloudName("com.android.providers.downloads.documents"))
        assertNull(CloudPlaces.cloudName(null))
    }

    @Test
    fun clouds_are_named() {
        assertEquals("Google Drive", CloudPlaces.cloudName("com.google.android.apps.docs.storage"))
        assertEquals("OneDrive", CloudPlaces.cloudName("com.microsoft.skydrive.content.StorageAccessProvider"))
        assertEquals("another app's storage", CloudPlaces.cloudName("com.example.sync.documents"))
    }
}
