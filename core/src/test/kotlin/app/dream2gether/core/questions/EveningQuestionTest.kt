package app.dream2gether.core.questions

import app.dream2gether.core.questions.EveningQuestion.Kind
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EveningQuestionTest {
    private fun q(y: Int, m: Int, d: Int, specials: List<SpecialDay> = emptyList()) = EveningQuestion.forEvening(LocalDate(y, m, d), specials)

    @Test
    fun `most nights ask the default`() {
        val month = (1..30).map { q(2026, 11, it) }
        assertTrue(month.count { it.kind == Kind.DEFAULT } >= 15)
    }

    @Test
    fun `sunday asks about the weekend and month end about the month`() {
        assertEquals(Kind.SUNDAY, q(2026, 12, 6).kind) // a Sunday
        assertEquals(EveningQuestion.SUNDAY, q(2026, 12, 6).text)
        assertEquals(Kind.MONTH_END, q(2026, 11, 30).kind)
        assertEquals(Kind.MONTH_END, q(2026, 2, 28).kind)
        assertEquals(Kind.MONTH_END, q(2028, 2, 29).kind)
        assertEquals(Kind.MONTH_END, q(2026, 5, 31).kind) // a Sunday too: the month wins
    }

    @Test
    fun `every fourth night brings a bank question and the bank cycles`() {
        var day = LocalDate(2026, 1, 1)
        val bank = mutableListOf<String>()
        repeat(800) {
            val n = EveningQuestion.forEvening(day)
            if (n.kind == Kind.BANK) bank += n.text
            day = day.plus(DatePeriod(days = 1))
        }
        assertTrue(bank.size > 100, "${bank.size}")
        // 15 bank turns in a row (ignoring the nights that Sunday or month end took) never repeat.
        assertTrue(EveningQuestion.BANK.all { it in bank })
        val turns = (0 until 15).map { EveningQuestion.forEvening(LocalDate.fromEpochDays(4 * (1000 + it))) }
        val texts = turns.filter { it.kind == Kind.BANK }.map { it.text }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun `same evening, same question`() {
        assertEquals(q(2026, 12, 9), q(2026, 12, 9))
    }

    @Test
    fun `special days come first`() {
        val specials = listOf(SpecialDay.parse("12-06 Our anniversary")!!, SpecialDay.parse("12-09 Kim's birthday")!!)
        assertEquals(Question("🎉 Our anniversary! Favourite memory of us from this past year?", Kind.SPECIAL, "Our anniversary"), q(2026, 12, 6, specials))
        assertEquals("🎂 Kim's birthday! What was the best part of the day?", q(2026, 12, 9, specials).text)
        val own = SpecialDay.parse("12-31 New Year's Eve | What was our best adventure this year?")!!
        assertEquals("What was our best adventure this year?", q(2026, 12, 31, listOf(own)).text)
    }

    @Test
    fun `special days parse and print`() {
        val s = SpecialDay.parse("6-14  Our anniversary ")!!
        assertEquals(SpecialDay(6, 14, "Our anniversary"), s)
        assertEquals("06-14 Our anniversary", s.toString())
        assertEquals("03-02 Kim's birthday | What made you feel celebrated?", SpecialDay.parse("03-02 Kim's birthday | What made you feel celebrated?").toString())
        assertNull(SpecialDay.parse("13-01 Nope"))
        assertNull(SpecialDay.parse("02-30 Nope"))
        assertEquals(SpecialDay(2, 29, "Leap day"), SpecialDay.parse("02-29 Leap day"))
        assertNull(SpecialDay.parse("06-14"))
        assertNull(SpecialDay.parse("anniversary"))
    }

    @Test
    fun `another one walks the bank`() {
        val first = EveningQuestion.another(EveningQuestion.DEFAULT)
        val seen = generateSequence(first) { EveningQuestion.another(it) }.take(15).toList()
        assertEquals(15, seen.toSet().size)
        assertEquals(first, EveningQuestion.another(seen.last()))
    }

    private fun Question(text: String, kind: Kind, label: String?) = EveningQuestion.Question(text, kind, label)
}
