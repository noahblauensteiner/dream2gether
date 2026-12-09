package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.model.Collection
import app.dream2gether.core.model.CollectionKind
import app.dream2gether.core.model.MomentId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** Collections list, reorder, and boards (B-305). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CollectionsViewTest {
    @get:Rule val compose = createComposeRule()

    private val ramen = MomentId("m-2026-10-07-ramen-n9qe")
    private val storm = MomentId("m-2026-10-17-storm-t3ob")

    @Test
    fun lists_collections_and_boards() {
        var opened: String? = null
        var board: String? = null
        val food = Collection("best-food-2026", CollectionKind.ALBUM, "🍝 Best food of 2026", moments = listOf(ramen, storm))
        compose.setContent {
            CollectionsView(listOf(food), listOf("collections/october-board.canvas"), onOpen = { opened = it }, onOpenCanvas = { board = it })
        }
        compose.onNodeWithText("🍝 Best food of 2026 · album · 2 moments").performClick()
        compose.onNodeWithText("october-board").assertIsDisplayed()
        compose.onNodeWithText("Open in Obsidian").performScrollTo().performClick()
        assertEquals("best-food-2026", opened)
        assertEquals("collections/october-board.canvas", board)
    }

    @Test
    fun moves_and_removes_moments() {
        val moves = mutableListOf<Pair<MomentId, Int>>()
        var removed: MomentId? = null
        compose.setContent {
            CollectionView("🍝 Best food of 2026", listOf(CollectionItem(ramen, "🍜 Ramen"), CollectionItem(storm, "⛈️ Storm")),
                onMove = { id, by -> moves += id to by }, onRemove = { removed = it }, onOpenMoment = {})
        }
        compose.onAllNodesWithText("↑")[0].assertIsNotEnabled()
        compose.onAllNodesWithText("↑")[1].performClick()
        compose.onAllNodesWithText("✕")[0].performClick()
        assertEquals(listOf(storm to -1), moves)
        assertEquals(ramen, removed)
    }
}
