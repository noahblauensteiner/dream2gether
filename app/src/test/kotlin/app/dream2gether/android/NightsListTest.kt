package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.model.NightId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.space.NightRow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The nights list renders rows from the files' data and plays the one you tap (B-105). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NightsListTest {
    @get:Rule val compose = createComposeRule()

    private val rows = listOf(
        NightRow(NightId("s-2026-10-07-2250-sam"), "Wed 7 Oct", "22:50", 6, "Sam", NightStatus.EXTRACTED,
            listOf("🍜 Ramen from scratch"), 12, "audio/2026-10/s-2026-10-07-2250-sam.m4a"),
        NightRow(NightId("s-2026-10-08-2310-noah"), "Thu 8 Oct", "23:10", 3, "Noah", NightStatus.RECORDED,
            emptyList(), 0, "audio/2026-10/s-2026-10-08-2310-noah.m4a"),
    )

    @Test
    fun shows_nights_with_their_moments_and_plays_on_tap() {
        var played: String? = null
        compose.setContent { NightsList(rows, playing = null, onPlay = { played = it.id.value }) }
        compose.onNodeWithText("Wed 7 Oct · 22:50 · 6 min · Sam").assertIsDisplayed()
        compose.onNodeWithText("🍜 Ramen from scratch").assertIsDisplayed()
        compose.onNodeWithText("Recorded · not processed yet").assertIsDisplayed()
        compose.onNodeWithContentDescription("Play Thu 8 Oct").performClick()
        assertEquals("s-2026-10-08-2310-noah", played)
    }

    @Test
    fun recorded_nights_offer_transcribe_and_show_progress() {
        var asked: String? = null
        compose.setContent {
            NightsList(rows, playing = null, onPlay = {}, jobs = mapOf("s-2026-10-07-2250-sam" to "Transcribing… keep the app open"), onTranscribe = { asked = it.id.value })
        }
        compose.onNodeWithText("Transcribing… keep the app open").assertIsDisplayed()
        compose.onNodeWithText("Transcribe").performClick()
        assertEquals("s-2026-10-08-2310-noah", asked)
    }

    @Test
    fun empty_space_says_so() {
        compose.setContent { NightsList(emptyList(), playing = null, onPlay = {}) }
        compose.onNodeWithText("No nights yet. Tonight's the first one 🌙").assertIsDisplayed()
    }

}
