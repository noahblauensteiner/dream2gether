package app.dream2gether.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.model.MomentId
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
        NightRow(NightId("s-2026-10-09-2240-sam"), "Fri 9 Oct", "22:40", 8, "Sam", NightStatus.TRANSCRIBED,
            emptyList(), 21, "audio/2026-10/s-2026-10-09-2240-sam.m4a"),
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
    fun tapping_a_moment_opens_it() {
        var opened: String? = null
        val withIds = rows.map { if (it.moments.isEmpty()) it else it.copy(momentIds = listOf(MomentId("m-2026-10-07-ramen-n9qe"))) }
        compose.setContent { NightsList(withIds, playing = null, onPlay = {}, onOpenMoment = { opened = it.value }) }
        compose.onNodeWithText("🍜 Ramen from scratch").performClick()
        assertEquals("m-2026-10-07-ramen-n9qe", opened)
    }

    @Test
    fun recorded_nights_offer_transcribe_and_show_progress() {
        var asked: String? = null
        compose.setContent {
            NightsList(rows, playing = null, onPlay = {}, jobs = mapOf("s-2026-10-07-2250-sam" to NightJob(NightJobs.TRANSCRIBING, running = true)), onTranscribe = { asked = it.id.value })
        }
        compose.onNodeWithText("Transcribing… keep the app open").assertIsDisplayed()
        compose.onNodeWithText("Transcribe").performClick()
        assertEquals("s-2026-10-08-2310-noah", asked)
    }

    @Test
    fun transcribed_nights_offer_pick_moments_unless_busy() {
        var asked: String? = null
        var jobs by mutableStateOf(emptyMap<String, NightJob>())
        compose.setContent { NightsList(rows, playing = null, onPlay = {}, jobs = jobs, onPickMoments = { asked = it.id.value }) }
        compose.onNodeWithText("Transcribed · 21 lines · moments next").assertIsDisplayed()
        compose.onNodeWithText("Pick moments").performClick()
        assertEquals("s-2026-10-09-2240-sam", asked)

        jobs = mapOf("s-2026-10-09-2240-sam" to NightJob(NightJobs.PICKING, running = true))
        compose.onNodeWithText("Picking moments… keep the app open").assertIsDisplayed()
        compose.onNodeWithText("Pick moments").assertDoesNotExist()

        jobs = mapOf("s-2026-10-09-2240-sam" to NightJob("⚠️ The chat is too long for the model's context", running = false))
        compose.onNodeWithText("⚠️ The chat is too long for the model's context").assertIsDisplayed()
        compose.onNodeWithText("Pick moments").assertIsDisplayed()
    }

    @Test
    fun failed_nights_show_why_and_retry_the_step_they_got_stuck_on() {
        val failed = listOf(
            NightRow(NightId("s-2026-10-10-2300-noah"), "Sat 10 Oct", "23:00", 4, "Noah", NightStatus.FAILED,
                emptyList(), 0, "audio/2026-10/s-2026-10-10-2300-noah.m4a", error = "Can't decode the recording"),
            NightRow(NightId("s-2026-10-11-2300-noah"), "Sun 11 Oct", "23:00", 4, "Noah", NightStatus.FAILED,
                emptyList(), 30, "audio/2026-10/s-2026-10-11-2300-noah.m4a", error = "The chat is too long for the model's context"),
        )
        var transcribe: String? = null
        var pick: String? = null
        compose.setContent {
            NightsList(failed, playing = null, onPlay = {}, onTranscribe = { transcribe = it.id.value }, onPickMoments = { pick = it.id.value })
        }
        compose.onNodeWithText("⚠️ Can't decode the recording").assertIsDisplayed()
        compose.onNodeWithText("⚠️ The chat is too long for the model's context").assertIsDisplayed()
        compose.onNodeWithText("Transcribe").performClick()
        compose.onNodeWithText("Pick moments").performClick()
        assertEquals("s-2026-10-10-2300-noah", transcribe)
        assertEquals("s-2026-10-11-2300-noah", pick)
    }

    @Test
    fun empty_space_says_so() {
        compose.setContent { NightsList(emptyList(), playing = null, onPlay = {}) }
        compose.onNodeWithText("No nights yet. Tonight's the first one 🌙").assertIsDisplayed()
    }

}
