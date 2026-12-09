package app.dream2gether.core.eval

import app.dream2gether.core.llm.LanguageModel
import app.dream2gether.core.llm.LlmRequest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EvalScorerTest {
    private val dir = File("../eval/cases")
    private fun case(id: String) = EvalCase.parse(File(dir, "$id.json").readText()) to File(dir, "$id.txt").readText()

    private fun m(title: String, story: String, dayRef: String, who: String, cats: String, seg: Int, firstTime: Boolean = false, people: String = "") =
        """{"title":"$title","emoji":"✨","day_ref":"$dayRef","day_ref_end":"","approx":false,"who":"$who",
            "categories":[$cats],"places":[],"people":[$people],"first_time":$firstTime,"story":"$story","quote":"",
            "photo_hint":"","segments":[$seg]}"""

    private fun answer(moments: List<String>, dreams: List<String> = emptyList()) =
        """{"moments":[${moments.joinToString(",")}],"dreams":[${dreams.joinToString(",") { "{\"text\":\"$it\",\"segments\":[]}" }}]}"""

    private fun fixed(answer: String) = object : LanguageModel {
        override val name = "fixed"
        override fun complete(request: LlmRequest) = answer
    }

    private fun run(id: String, answer: String) = EvalRunner(fixed(answer)).run(listOf(case(id))).runs.single().score

    private val perfect01 = answer(
        listOf(
            m("Pancake on the ceiling", "Sam flipped a pancake onto the ceiling.", "today", "noah", "\"food\",\"silly\"", 1),
            m("Calm lake walk", "We walked by the lake and fed swans.", "today", "sam", "\"outdoors\"", 2),
        ),
        listOf("Go camping at the lake in spring"),
    )

    @Test
    fun `a perfect answer scores 100`() {
        val s = run("01-pancake-ceiling", perfect01)
        assertEquals(2, s.matched)
        assertEquals(s.attrsChecked, s.attrsRight)
        assertTrue(s.clean)
        assertEquals(100.0, s.score)
    }

    @Test
    fun `wrong details, junk and missed dreams cost points`() {
        val s = run(
            "01-pancake-ceiling",
            answer(
                listOf(
                    m("Pancake on the ceiling", "A pancake on the ceiling.", "yesterday", "sam", "\"food\"", 1),
                    m("Laundry chaos", "The dryer broke again.", "today", "both", "\"silly\"", 6),
                ),
            ),
        )
        assertEquals(1, s.matched)
        assertEquals(1, s.avoidHits)
        assertFalse(s.clean)
        assertEquals(0, s.dreamsFound)
        assertTrue(s.notes.any { "wrong date" in it }, s.notes.toString())
        assertTrue(s.notes.any { "missed: lake" in it })
        assertTrue(s.score < 50, s.score.toString())
    }

    @Test
    fun `on a quiet night finding nothing is perfect and inventing is not`() {
        assertEquals(100.0, run("05-quiet-night", answer(emptyList())).score)
        val invented = run(
            "05-quiet-night",
            answer(listOf(m("Nice tea", "The tea was nice.", "today", "both", "\"cozy\"", 2), m("Train ride", "The train.", "today", "both", "\"cozy\"", 1))),
        )
        assertEquals(1, invented.extra)
        assertEquals(1, invented.avoidHits)
    }

    @Test
    fun `runner scores every case and checks weekday dates on a Sunday`() {
        val weekend = answer(
            listOf(
                m("Chestnuts at the market", "Hot chestnuts.", "weekday:saturday", "both", "\"food\"", 1),
                m("Board game marathon", "Noah won the game.", "weekday:friday", "noah", "\"people\"", 3, people = "\"Mila\",\"Jonas\""),
                m("Lazy sofa afternoon", "Reading on the sofa.", "today", "both", "\"cozy\"", 6),
            ),
        )
        assertEquals(100.0, run("02-weekend-sunday", weekend).score)

        val all = dir.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }.map { case(it.nameWithoutExtension) }
        val report = EvalRunner(fixed(answer(emptyList()))).run(all)
        assertEquals(5, report.runs.size)
        assertEquals(100.0, report.runs.last().score.score, "the quiet night wants nothing")
        assertTrue(report.score < 50)
    }
}
