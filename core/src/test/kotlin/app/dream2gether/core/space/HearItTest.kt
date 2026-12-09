package app.dream2gether.core.space

import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HearItTest {
    private fun moment(from: Long?, to: Long?) = Moment(
        id = MomentId("m-2026-10-07-ramen-n9qe"), title = "Ramen", emoji = "🍜", date = null,
        dateConfidence = DateConfidence.UNKNOWN, night = NightId("s-2026-10-07-2250-sam"), story = "",
        audioFromMs = from, audioToMs = to,
    )

    @Test
    fun `plays the stretch with a little lead-in and tail`() {
        val w = HearIt.window(moment(62_000, 100_000), durationMs = 600_000)!!
        assertEquals(HearIt.Window(60_500, 101_000), w)
        assertEquals("01:00–01:41", w.label)
    }

    @Test
    fun `clamps to the recording and fills in a missing end`() {
        assertEquals(HearIt.Window(0, 31_500), HearIt.window(moment(500, null), durationMs = null))
        assertEquals(HearIt.Window(588_500, 600_000), HearIt.window(moment(590_000, 650_000), durationMs = 600_000))
        assertNull(HearIt.window(moment(null, null), durationMs = 600_000))
    }
}
