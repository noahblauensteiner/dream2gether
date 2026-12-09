package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Special days and their questions (B-501). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SpecialDaysViewTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun form_line() {
        assertEquals("06-14 Our anniversary", specialDayLine("6-14", " Our anniversary ", ""))
        assertEquals("03-02 Kim's birthday | Best part?", specialDayLine("03-02", "Kim's birthday", "Best part?"))
        assertNull(specialDayLine("14-06", "Oops", ""))
        assertNull(specialDayLine("06-14", "", ""))
    }

    @Test
    fun lists_days_with_their_questions_and_removes() {
        val removed = mutableListOf<String>()
        compose.setContent {
            SpecialDaysView(listOf("06-14 Our anniversary", "12-09 Kim's birthday | Best part?", "14-06 oops"), null, onAdd = {}, onRemove = { removed += it })
        }
        compose.onNodeWithText("14 Jun · Our anniversary").assertIsDisplayed()
        compose.onNodeWithText("🎉 Our anniversary! Favourite memory of us from this past year?").assertIsDisplayed()
        compose.onNodeWithText("Best part?").assertIsDisplayed()
        compose.onNodeWithText("Can't read this one: use MM-DD and a name").assertIsDisplayed()
        assertEquals(emptyList(), removed)
    }

    @Test
    fun adds_a_day() {
        val added = mutableListOf<String>()
        compose.setContent { SpecialDaysView(emptyList(), null, onAdd = { added += it }, onRemove = {}) }
        compose.onNodeWithText("None yet. Your anniversary? Birthdays?").assertIsDisplayed()
        compose.onNodeWithText("Add").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Date (MM-DD)").performTextInput("06-14")
        compose.onNodeWithText("Name").performTextInput("Our anniversary")
        compose.onNodeWithText("Add").performScrollTo().assertIsEnabled().performClick()
        assertEquals(listOf("06-14 Our anniversary"), added)
    }
}
