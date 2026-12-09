package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.recap.WrappedStory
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
}
