package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.model.NightId
import app.dream2gether.core.space.LastNight
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The morning card shows last night's moments, or what's still going on (B-301). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LastNightCardTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shows_last_nights_moments() {
        val card = LastNight(LocalDate(2026, 12, 9), "Last night · Wed 9 Dec", listOf("🍜 Ramen from scratch", "😂 The goat"), null,
            listOf(NightId("s-2026-12-09-2300-noah")))
        compose.setContent { LastNightCard(card) }
        compose.onNodeWithText("Last night · Wed 9 Dec").assertIsDisplayed()
        compose.onNodeWithText("😂 The goat").assertIsDisplayed()
    }

    @Test
    fun says_when_its_still_processing() {
        val card = LastNight(LocalDate(2026, 12, 9), "Tonight · Wed 9 Dec", emptyList(), LastNight.STILL_PROCESSING,
            listOf(NightId("s-2026-12-09-2300-noah")))
        compose.setContent { LastNightCard(card) }
        compose.onNodeWithText(LastNight.STILL_PROCESSING).assertIsDisplayed()
    }
}
