package app.dream2gether.core.eval

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.model.Category
import app.dream2gether.core.process.TypedChat
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/** Format check for the eval set in /eval/cases (B-009): every case is complete and consistent. */
class EvalSetTest {
    private val dir = File("../eval/cases")

    private fun cases() = dir.listFiles { f -> f.extension == "json" }!!.sortedBy { it.name }

    @Test
    fun `eval set has five cases, each with a chat`() {
        assertEquals(5, cases().size)
        cases().forEach { json -> assertTrue(File(dir, json.nameWithoutExtension + ".txt").isFile, "chat for ${json.name}") }
    }

    @Test
    fun `cases are consistent with their chats`() {
        for (file in cases()) {
            val case = runCatching { EvalCase.parse(file.readText()) }.getOrElse { fail("${file.name}: ${it.message}") }
            val chat = File(dir, file.nameWithoutExtension + ".txt").readText()
            val where = file.name
            assertTrue(TypedChat.parse(chat).isNotEmpty(), "$where: empty chat")
            val space = case.space()
            assertTrue(space.member(case.by) != null, "$where: --by ${case.by} not a member")
            val at = LocalDateTime.parse(case.at.replace(' ', 'T'))
            val evening = DateRef.eveningOf(at)
            assertTrue(case.maxMoments >= case.moments.size, "$where: max_moments below expected count")

            val text = chat.lowercase()
            for (m in case.moments) {
                m.about.forEach { assertTrue(it.lowercase() in text, "$where: '$it' isn't in the chat") }
                m.date?.let { assertTrue(LocalDate.parse(it) <= evening, "$where: $it is after the chat") }
                m.categoriesAny.forEach { assertTrue(Category.fromKey(it) != null, "$where: unknown category $it") }
                m.who?.let { assertTrue(it == "both" || space.member(it) != null, "$where: unknown who $it") }
            }
            case.avoid.forEach { assertTrue(it.lowercase() in text, "$where: avoid word '$it' isn't in the chat") }
            case.dreams.flatMap { it.about }.forEach { assertTrue(it.lowercase() in text, "$where: dream word '$it' isn't in the chat") }
        }
    }
}
