package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The bedtime nudge settings (B-502). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BedtimeViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun off_by_default_and_switches_on() {
        val toggles = mutableListOf<Boolean>()
        compose.setContent { BedtimeView(on = false, time = "22:30", note = null, onToggle = { toggles += it }, onStep = {}) }
        compose.onNodeWithText("Off. Switch on for a gentle reminder at bedtime.").assertIsDisplayed()
        compose.onNode(isToggleable()).assertIsOff().performClick()
        assertEquals(listOf(true), toggles)
    }

    @Test
    fun on_shows_the_time_and_steps_it() {
        val steps = mutableListOf<Int>()
        compose.setContent { BedtimeView(on = true, time = "22:30", note = "Notifications are off", onToggle = {}, onStep = { steps += it }) }
        compose.onNode(isToggleable()).assertIsOn()
        compose.onNodeWithText("22:30").assertIsDisplayed()
        compose.onNodeWithText("Notifications are off").assertIsDisplayed()
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("−").performClick()
        assertEquals(listOf(1, -1), steps)
    }

    @Test
    fun step_buttons_have_spoken_labels() {
        // TalkBack reads these instead of "plus" / "minus" (B-504).
        val steps = mutableListOf<Int>()
        compose.setContent { BedtimeView(on = true, time = "22:30", note = null, onToggle = {}, onStep = { steps += it }) }
        compose.onNodeWithContentDescription("15 minutes later").performClick()
        compose.onNodeWithContentDescription("15 minutes earlier").performClick()
        assertEquals(listOf(1, -1), steps)
    }
}
