package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.space.ConflictCopies
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Sync conflicts: see what differs, keep one version (B-306). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ConflictsViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shows_the_difference_and_keeps_the_chosen_version() {
        val c = ConflictCopies.Conflict(
            "moments/2026-12/m-2026-12-09-ramen-n9qe.md",
            "moments/2026-12/m-2026-12-09-ramen-n9qe.sync-conflict-20261209-183412-ABCDEFG.md",
            "9 Dec 18:34", "ABCDEFG",
        )
        var kept: Boolean? = null
        compose.setContent { ConflictsView(listOf(ConflictItem(c, listOf("− star: true", "+ star: false"))), onKeep = { _, copy -> kept = copy }) }
        compose.onNodeWithText("📝 m-2026-12-09-ramen-n9qe").assertIsDisplayed()
        compose.onNodeWithText("+ star: false").assertIsDisplayed()
        compose.onNodeWithText("Keep + (9 Dec 18:34)").performScrollTo().performClick()
        assertEquals(true, kept)
    }

    @Test
    fun says_when_all_is_sorted() {
        compose.setContent { ConflictsView(emptyList(), onKeep = { _, _ -> }) }
        compose.onNodeWithText("All sorted ✨").assertIsDisplayed()
    }
}
