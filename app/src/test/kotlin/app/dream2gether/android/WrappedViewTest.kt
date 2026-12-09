package app.dream2gether.android

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.recap.WrappedStory
import app.dream2gether.core.recap.YearMonthKey
import java.io.File
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Month Wrapped pages, one at a time (B-403). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WrappedViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun goes_through_the_pages() {
        val pages = listOf(
            WrappedStory.Page("🍂", "October: Soup & Storms", listOf("12 favourite moments · 12 nights of talking")),
            WrappedStory.Page("🏆", "What October was about", listOf("🥇 💞 Us · 5")),
            WrappedStory.Page("🌙", "See you next month"),
        )
        compose.setContent { WrappedView(pages) }
        compose.onNodeWithText("October: Soup & Storms").assertIsDisplayed()
        compose.onNodeWithText("1 / 3").assertIsDisplayed()
        compose.onNodeWithText("Next →").performClick()
        compose.onNodeWithText("🥇 💞 Us · 5").assertIsDisplayed()
        compose.onNodeWithText("2 / 3").assertIsDisplayed()
    }

    @Test
    fun export_row_goes_from_button_to_share_and_save() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            ExportView(YearMonthKey(2026, 10), ExportState.Idle, clips = true, onClips = { clicks += "clips $it" }, onExport = { clicks += "export" },
                onShare = { clicks += "share" }, onSave = { clicks += "save" })
        }
        compose.onNodeWithText("📦 Export Oct").performClick()
        compose.onNodeWithText("Private moments, full nights and transcripts stay on the phone.").assertIsDisplayed()
        assertEquals(listOf("export"), clicks)
    }

    @Test
    fun export_row_shows_the_zip_when_ready() {
        val clicks = mutableListOf<String>()
        val done = MonthExport.Done(File("fav-moments-2026-10.zip"), moments = 12, photos = 4, clips = 12, missing = 1)
        compose.setContent {
            ExportView(YearMonthKey(2026, 10), ExportState.Ready(done, "3.2 MB"), clips = true, onClips = {}, onExport = { clicks += "again" },
                onShare = { clicks += "share" }, onSave = { clicks += "save" })
        }
        compose.onNodeWithText("📦 fav-moments-2026-10.zip · 3.2 MB").assertIsDisplayed()
        compose.onNodeWithText("12 moments · 4 photos · 12 voice clips").assertIsDisplayed()
        compose.onNodeWithText("1 files couldn't be added.").assertIsDisplayed()
        compose.onNodeWithText("Share").performClick()
        compose.onNodeWithText("Save to…").performClick()
        assertEquals(listOf("share", "save"), clicks)
    }

    @Test
    fun export_to_a_cloud_folder_asks_first() {
        val clicks = mutableListOf<String>()
        val done = MonthExport.Done(File("fav-moments-2026-10.zip"), moments = 12, photos = 4, clips = 12, missing = 0)
        val ask = CloudAsk(android.net.Uri.parse("content://com.google.android.apps.docs.storage/document/x"), "Google Drive")
        compose.setContent {
            ExportView(YearMonthKey(2026, 10), ExportState.Ready(done, "3.2 MB", cloud = ask), clips = true, onClips = {}, onExport = {},
                onShare = { clicks += "share" }, onSave = {}, onCloudOk = { clicks += "ok" }, onCloudCancel = { clicks += "cancel" })
        }
        compose.onNodeWithText("⚠️ That's Google Drive, not this phone.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Save anyway").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Share").assertDoesNotExist()
        assertEquals(listOf("ok", "cancel"), clicks)
    }

    @Test
    fun export_says_where_it_went() {
        val done = MonthExport.Done(File("fav-moments-2026-10.zip"), moments = 12, photos = 4, clips = 12, missing = 0)
        compose.setContent {
            ExportView(YearMonthKey(2026, 10), ExportState.Ready(done, "3.2 MB", saved = "Saved to Google Drive."), true, {}, {}, {}, {})
        }
        compose.onNodeWithText("✅ Saved to Google Drive.").assertIsDisplayed()
    }

    @Test
    fun export_row_shows_progress_and_failure() {
        compose.setContent {
            Column {
                ExportView(YearMonthKey(2026, 10), ExportState.Working(5, 14), true, {}, {}, {}, {})
                ExportView(YearMonthKey(2026, 11), ExportState.Failed("disk full"), true, {}, {}, {}, {})
            }
        }
        compose.onNodeWithText("📦 Packing… 5 / 14").assertIsDisplayed()
        compose.onNodeWithText("Export failed: disk full").assertIsDisplayed()
        compose.onNodeWithText("📦 Export Nov").assertIsDisplayed()
    }

    @Test
    fun size_labels() {
        assertEquals("3.2 MB", MonthExport.sizeLabel(3_200_000))
        assertEquals("12 KB", MonthExport.sizeLabel(11_500))
    }
}
