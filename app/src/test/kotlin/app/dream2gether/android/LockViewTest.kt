package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The optional app lock (B-503). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LockViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun locked_screen_shows_nothing_but_the_unlock_button() {
        var taps = 0
        compose.setContent { LockedView(problem = "Too many attempts", onUnlock = { taps++ }) }
        compose.onNodeWithText("dream2gether is locked").assertIsDisplayed()
        compose.onNodeWithText("Too many attempts").assertIsDisplayed()
        compose.onNodeWithText("Unlock").performClick()
        assertEquals(1, taps)
    }

    @Test
    fun lock_card_switches() {
        val toggles = mutableListOf<Boolean>()
        compose.setContent { LockCardView(on = false, note = "Set a screen lock (PIN, pattern or fingerprint) on the phone first.", onToggle = { toggles += it }) }
        compose.onNodeWithText("Off. Anyone holding the unlocked phone can open the app.").assertIsDisplayed()
        compose.onNodeWithText("Set a screen lock (PIN, pattern or fingerprint) on the phone first.").assertIsDisplayed()
        compose.onNode(isToggleable()).assertIsOff().performClick()
        assertEquals(listOf(true), toggles)
    }
}
