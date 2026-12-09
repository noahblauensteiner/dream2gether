package app.dream2gether.android

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Backup, restore and the monthly nudge (B-405b). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun passphrase_rules() {
        assertEquals("At least 8 characters", passphraseProblem("short", null))
        assertEquals("The two passphrases differ", passphraseProblem("chestnut-storm", "chestnut-stork"))
        assertNull(passphraseProblem("chestnut-storm", "chestnut-storm"))
        assertNull(passphraseProblem("chestnut-storm", null))
    }

    @Test
    fun backup_needs_the_passphrase_twice() {
        val got = mutableListOf<String>()
        compose.setContent { BackupView("No backup yet", BackupState.Idle, onBackup = { got += String(it) }) }
        compose.onNodeWithText("No backup yet").assertIsDisplayed()
        compose.onNodeWithText("Save backup to…").assertIsNotEnabled()
        compose.onNodeWithText("Passphrase").performTextInput("chestnut-storm")
        compose.onNodeWithText("Same passphrase again").performTextInput("chestnut-stork")
        compose.onNodeWithText("The two passphrases differ").assertIsDisplayed()
        compose.onNodeWithText("Save backup to…").assertIsNotEnabled()
        assertEquals(emptyList(), got)
    }

    @Test
    fun matching_passphrases_start_the_backup() {
        val got = mutableListOf<String>()
        compose.setContent { BackupView("No backup yet", BackupState.Idle, onBackup = { got += String(it) }) }
        compose.onNodeWithText("Passphrase").performTextInput("chestnut-storm")
        compose.onNodeWithText("Same passphrase again").performTextInput("chestnut-storm")
        compose.onNodeWithText("Save backup to…").assertIsEnabled().performClick()
        assertEquals(listOf("chestnut-storm"), got)
    }

    @Test
    fun backup_progress_done_and_failure() {
        compose.setContent {
            Column {
                BackupView("Last backup: today", BackupState.Working(3, 40), onBackup = {})
                BackupView("x", BackupState.Done(40, "dream2gether-backup-2026-12-09.d2g"), onBackup = {})
                BackupView("y", BackupState.Failed("disk full"), onBackup = {})
            }
        }
        // Three screens stacked are taller than the test screen: check they're there, not on screen.
        compose.onNodeWithText("Sealing… 3 / 40 files").assertExists()
        compose.onNodeWithText("✅ Backed up 40 files to dream2gether-backup-2026-12-09.d2g").assertExists()
        compose.onNodeWithText("Backup failed: disk full").assertExists()
    }

    @Test
    fun reminder_card_buttons() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            BackupReminderCard("Last backup: 33 days ago (6 Nov)", onBackup = { clicks += "backup" }, onLater = { clicks += "later" },
                onAlreadyDid = { clicks += "did" })
        }
        compose.onNodeWithText("🔐 Time for a backup? Last backup: 33 days ago (6 Nov).").assertIsDisplayed()
        compose.onNodeWithText("Back up").performClick()
        compose.onNodeWithText("Later").performClick()
        compose.onNodeWithText("Already did").performClick()
        assertEquals(listOf("backup", "later", "did"), clicks)
    }

    @Test
    fun restore_picks_a_file_then_asks_the_passphrase() {
        val got = mutableListOf<String>()
        var picks = 0
        compose.setContent {
            Column {
                RestoreView(fileName = null, working = null, problem = null, onPick = { picks++ }, onRestore = {})
                RestoreView(fileName = "dream2gether-backup-2026-12-09.d2g", working = null, problem = "Wrong passphrase, or the backup is damaged",
                    onPick = {}, onRestore = { got += String(it) })
            }
        }
        compose.onNodeWithText("Pick a .d2g backup").performClick()
        assertEquals(1, picks)
        compose.onNodeWithText("Wrong passphrase, or the backup is damaged").assertIsDisplayed()
        compose.onNodeWithText("Passphrase").performTextInput("chestnut-storm")
        compose.onNodeWithText("Restore").performClick()
        assertEquals(listOf("chestnut-storm"), got)
    }
}
