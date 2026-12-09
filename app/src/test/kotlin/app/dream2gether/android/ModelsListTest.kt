package app.dream2gether.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dream2gether.core.models.InstalledModel
import app.dream2gether.core.models.ModelKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ModelsListTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun shows_models_marks_the_one_in_use_and_adds() {
        var added = 0
        val small = InstalledModel("ggml-small.en.bin", ModelKind.SPEECH, 466_000_000)
        compose.setContent { ModelsList(listOf(small), inUse = small.file, busy = null, onAdd = { added++ }, onRemove = {}) }
        compose.onNodeWithText("🎙️ Whisper small (English) · 466 MB ✓ in use").assertIsDisplayed()
        compose.onNodeWithText("Add model").performClick()
        assertEquals(1, added)
    }

    @Test
    fun empty_says_how_to_get_one() {
        compose.setContent { ModelsList(emptyList(), inUse = null, busy = "Copying… 40%", onAdd = {}, onRemove = {}) }
        compose.onNodeWithText("Copying… 40%").assertIsDisplayed()
        compose.onNodeWithText("No speech model yet. Copy a ggml-….bin onto the phone (e.g. from the Mac), then add it.").assertIsDisplayed()
    }
}
