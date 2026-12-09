package app.dream2gether.core.space

import app.dream2gether.core.model.Comment
import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightId
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ShareCardTest {
    private val ramen = Moment(
        id = MomentId("m-2026-10-07-ramen-n9qe"), title = "Ramen from scratch", emoji = "🍜",
        date = LocalDate(2026, 10, 7), dateConfidence = DateConfidence.EXACT, night = NightId("s-2026-10-07-2250-sam"),
        story = "Six hours. ==Best soup of my life.==", quote = "I'd do it again tomorrow.",
        comments = listOf(Comment("Kim", "8 Oct", "secret")),
    )

    @Test
    fun `card text has the moment, not the marks or comments`() {
        val text = ShareCard.text(ShareCard.of(ramen))
        assertEquals("🍜 Ramen from scratch\nWed 7 Oct 2026\n\nSix hours. Best soup of my life.\n\n“I'd do it again tomorrow.”", text)
        assertFalse("secret" in text)
    }

    @Test
    fun `approximate dates say so and private moments aren't shared`() {
        assertEquals("around Wed 7 Oct 2026", ShareCard.of(ramen.copy(dateConfidence = DateConfidence.APPROX)).date)
        assertFailsWith<ShareCard.PrivateMoment> { ShareCard.of(ramen.copy(private = true)) }
    }
}
