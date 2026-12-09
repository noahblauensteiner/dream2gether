package app.dream2gether.core.space

import app.dream2gether.core.notes.SpaceNote
import app.dream2gether.core.questions.SpecialDay

/** Changes to `space.md` made from the app (B-501: special days). Everything else in it stays. */
class SpaceEdits(private val store: SpaceStore) {
    class BadSpecialDay(text: String) : IllegalArgumentException("Write it as MM-DD and a name, e.g. \"06-14 Our anniversary\" (got \"$text\")")

    fun specialDays(): List<String> = SpaceReader.space(store).specialDays

    /**
     * Adds a day, replacing one on the same date (an evening has one question). Returns the new
     * list, sorted by date; lines that don't parse stay at the end.
     */
    fun addSpecialDay(text: String): List<String> {
        val day = SpecialDay.parse(text) ?: throw BadSpecialDay(text)
        val others = specialDays().filterNot { SpecialDay.parse(it)?.let { d -> d.month == day.month && d.day == day.day } == true }
        return save(others + day.toString())
    }

    fun removeSpecialDay(line: String): List<String> = save(specialDays() - line)

    private fun save(lines: List<String>): List<String> {
        val sorted = lines.sortedWith(compareBy({ SpecialDay.parse(it) == null }, { SpecialDay.parse(it)?.let { d -> d.month * 100 + d.day } ?: 0 }))
        val space = SpaceReader.space(store)
        store.writeText(SpaceLayout.SPACE_NOTE, SpaceNote.write(space.copy(specialDays = sorted)))
        return sorted
    }
}
