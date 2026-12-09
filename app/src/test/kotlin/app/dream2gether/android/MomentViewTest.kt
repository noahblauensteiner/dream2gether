package app.dream2gether.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.model.Category
import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightId
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The moment screen edits fields and toggles ⭐ / 🙈 / comments through callbacks (B-302). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MomentViewTest {
    @get:Rule val compose = createComposeRule()

    private val ramen = Moment(
        id = MomentId("m-2026-10-07-ramen-n9qe"), title = "Ramen from scratch", emoji = "🍜",
        date = LocalDate(2026, 10, 7), dateConfidence = DateConfidence.EXACT, categories = listOf(Category.entries.first()),
        night = NightId("s-2026-10-07-2250-sam"), story = "We made ramen.", quote = "I'd do it again tomorrow.",
        comments = listOf(Comment("Alex", "8 Oct", "Best soup of my life.")),
    )

    @Test
    fun star_private_and_comment_go_through_the_callbacks() {
        var star: Boolean? = null
        var private: Boolean? = null
        var comment: String? = null
        compose.setContent { MomentView(ramen, onStar = { star = it }, onPrivate = { private = it }, onSave = { _, _, _ -> }, onComment = { comment = it }) }
        compose.onNodeWithText("“I'd do it again tomorrow.”").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Alex · 8 Oct: Best soup of my life.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("☆ Star").performScrollTo().performClick()
        compose.onNodeWithText("👀 Shared").performScrollTo().performClick()
        compose.onNodeWithText("Add a comment").performScrollTo().performTextInput("Less salt next time.")
        compose.onNodeWithText("Add").performScrollTo().performClick()
        assertEquals(true, star)
        assertEquals(true, private)
        assertEquals("Less salt next time.", comment)
    }

    @Test
    fun hear_it_plays_the_moments_stretch() {
        var heard = 0
        var hearing by mutableStateOf(false)
        compose.setContent {
            MomentView(ramen, onStar = {}, onPrivate = {}, onSave = { _, _, _ -> }, onComment = {},
                hearIt = "01:00–01:41", hearing = hearing, onHear = { heard++; hearing = !hearing })
        }
        compose.onNodeWithText("▶️ Hear it · 01:00–01:41").performScrollTo().performClick()
        compose.onNodeWithText("■ Stop").assertIsDisplayed()
        assertEquals(1, heard)
    }

    @Test
    fun photos_can_be_added_and_removed() {
        var added = 0
        var removed: String? = null
        val withPhoto = ramen.copy(photos = listOf("m-2026-10-07-ramen-n9qe-1.jpg"))
        compose.setContent {
            MomentView(withPhoto, onStar = {}, onPrivate = {}, onSave = { _, _, _ -> }, onComment = {},
                onAddPhotos = { added++ }, onRemovePhoto = { removed = it })
        }
        compose.onNodeWithText("📷 Add photos").performScrollTo().performClick()
        compose.onNodeWithText("Remove").performScrollTo().performClick()
        assertEquals(1, added)
        assertEquals("m-2026-10-07-ramen-n9qe-1.jpg", removed)
    }

    @Test
    fun add_to_toggles_collections_and_makes_new_ones() {
        val toggled = mutableListOf<String>()
        var created: String? = null
        compose.setContent {
            MomentView(ramen, onStar = {}, onPrivate = {}, onSave = { _, _, _ -> }, onComment = {},
                collections = listOf("best-food-2026" to "🍝 Best food", "autumn" to "🍂 Autumn"), inCollections = setOf("best-food-2026"),
                onToggleCollection = { toggled += it }, onNewCollection = { created = it })
        }
        compose.onNodeWithText("✓ 🍝 Best food").performScrollTo().performClick()
        compose.onNodeWithText("+ 🍂 Autumn").performScrollTo().performClick()
        compose.onNodeWithText("New collection").performScrollTo().performTextInput("Zoo days")
        compose.onNodeWithText("Create").performScrollTo().performClick()
        assertEquals(listOf("best-food-2026", "autumn"), toggled)
        assertEquals("Zoo days", created)
    }

    @Test
    fun shares_a_card_unless_private() {
        var shared = 0
        var moment by mutableStateOf(ramen)
        compose.setContent { MomentView(moment, onStar = {}, onPrivate = {}, onSave = { _, _, _ -> }, onComment = {}, onShare = { shared++ }) }
        compose.onNodeWithText("📤 Share as a card").performScrollTo().performClick()
        assertEquals(1, shared)
        moment = ramen.copy(private = true)
        compose.onNodeWithText("Private: stays in the space, never in recaps, exports or shares.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("📤 Share as a card").assertDoesNotExist()
    }

    @Test
    fun merging_asks_first() {
        var merged: MomentId? = null
        val soup = MomentId("m-2026-10-07-soup-ab12")
        compose.setContent {
            MomentView(ramen, onStar = {}, onPrivate = {}, onSave = { _, _, _ -> }, onComment = {},
                mergeCandidates = listOf(soup to "🍲 Soup night"), onMerge = { merged = it })
        }
        compose.onNodeWithText("🔗 Merge with another moment…").performScrollTo().performClick()
        compose.onNodeWithText("🍲 Soup night").performScrollTo().performClick()
        assertEquals(null, merged, "not before saying yes")
        compose.onNodeWithText("Merge").performScrollTo().performClick()
        assertEquals(soup, merged)
    }

    @Test
    fun save_is_enabled_once_something_changed() {
        var saved: Triple<String, String, String>? = null
        compose.setContent { MomentView(ramen, onStar = {}, onPrivate = {}, onSave = { t, e, s -> saved = Triple(t, e, s) }, onComment = {}) }
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Ramen from scratch").performTextReplacement("Six-hour ramen")
        compose.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(Triple("Six-hour ramen", "🍜", "We made ramen."), saved)
    }
}
