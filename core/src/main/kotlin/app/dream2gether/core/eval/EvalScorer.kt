package app.dream2gether.core.eval

import app.dream2gether.core.extract.MomentExtractor
import app.dream2gether.core.model.Moment

/** How one model did on one case. All counts, so the report can show "2/3" style numbers. */
data class CaseScore(
    val name: String,
    val expected: Int,
    val matched: Int,
    val attrsChecked: Int,
    val attrsRight: Int,
    val dreamsExpected: Int,
    val dreamsFound: Int,
    /** Found moments beyond the case's `max_moments`. */
    val extra: Int,
    /** Found moments about something the case says to avoid. */
    val avoidHits: Int,
    val notes: List<String>,
) {
    val clean: Boolean get() = extra == 0 && avoidHits == 0

    /**
     * 0–100: half for finding the expected moments, a quarter for getting their details right,
     * 15 for dreams, 10 for not adding junk. A part with nothing to expect counts as full marks;
     * details without anything to check follow the moments found, so finding nothing earns nothing.
     */
    val score: Double
        get() {
            fun ratio(a: Int, b: Int) = if (b == 0) 1.0 else a.toDouble() / b
            val details = if (attrsChecked == 0) ratio(matched, expected) else ratio(attrsRight, attrsChecked)
            return 50 * ratio(matched, expected) + 25 * details +
                15 * ratio(dreamsFound, dreamsExpected) + 10 * (if (clean) 1.0 else 0.0)
        }
}

object EvalScorer {
    fun score(case: EvalCase, result: MomentExtractor.Result): CaseScore {
        val notes = mutableListOf<String>()
        val unused = result.moments.toMutableList()
        var matched = 0
        var checked = 0
        var right = 0

        for (want in case.moments) {
            val hit = unused.firstOrNull { about(it, want.about) }
            if (hit == null) {
                notes += "missed: ${want.about.joinToString(" ")}"
                continue
            }
            unused -= hit
            matched++
            fun check(label: String, ok: Boolean) {
                checked++
                if (ok) right++ else notes += "${hit.title}: wrong $label"
            }
            want.date?.let { check("date (${hit.date ?: "unknown"}, want $it)", hit.date?.toString() == it) }
            if (want.categoriesAny.isNotEmpty()) {
                check("categories (${hit.categories.joinToString { it.key }})", hit.categories.any { it.key in want.categoriesAny })
            }
            want.who?.let { check("who (${hit.who}, want $it)", hit.who == it) }
            want.firstTime?.let { check("first time", hit.firstTime == it) }
            if (want.peopleAny.isNotEmpty()) check("people (${hit.people.joinToString()})", hit.people.any { it in want.peopleAny })
        }

        val extra = maxOf(0, result.moments.size - case.maxMoments)
        if (extra > 0) notes += "$extra moment(s) too many"
        val avoided = result.moments.filter { m -> case.avoid.any { about(m, listOf(it)) } }
        avoided.forEach { notes += "shouldn't be a moment: ${it.title}" }

        val dreamsFound = case.dreams.count { want ->
            result.dreams.any { d -> want.about.all { it.lowercase() in d.text.lowercase() } }
                .also { if (!it) notes += "missed dream: ${want.about.joinToString(" ")}" }
        }

        return CaseScore(
            name = case.name,
            expected = case.moments.size,
            matched = matched,
            attrsChecked = checked,
            attrsRight = right,
            dreamsExpected = case.dreams.size,
            dreamsFound = dreamsFound,
            extra = extra,
            avoidHits = avoided.size,
            notes = notes,
        )
    }

    private fun about(m: Moment, words: List<String>): Boolean {
        val text = "${m.title} ${m.story}".lowercase()
        return words.all { it.lowercase() in text }
    }
}
