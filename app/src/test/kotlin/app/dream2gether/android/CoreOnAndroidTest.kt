package app.dream2gether.android

import app.dream2gether.core.model.NightId
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

/** The shared core runs on the app's classpath (same Kotlin code the Mac CLI uses). */
class CoreOnAndroidTest {
    @Test
    fun `core is available to the app`() {
        assertEquals("s-2026-10-24-2241-noah", NightId.of(LocalDateTime(2026, 10, 24, 22, 41), "noah").value)
    }
}
