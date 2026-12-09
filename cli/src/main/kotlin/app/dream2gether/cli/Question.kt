package app.dream2gether.cli

import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.questions.EveningQuestion
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.path
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.toKotlinLocalDateTime
import java.nio.file.Path
import java.time.ZoneId

/** `d2g question`: tonight's evening question, the same one the phones show (B-501). */
class Question : CliktCommand(name = "question") {
    override fun help(context: Context) = "Show tonight's evening question (or another evening's, or the next few)."

    private val space by option("--space", envvar = "D2G_SPACE", help = "Space folder (default: current folder)").path().default(Path.of("."))
    private val date by option("--date", help = "Evening as YYYY-MM-DD (default: tonight)")
    private val days by option("--days", help = "Show this many evenings from then on").int().default(1)
    private val another by option("--another", help = "Not feeling it? A different question from the bank").flag()

    override fun run() {
        val (_, spaceNote) = NightCommands.openSpace(space)
        val start = date?.let { runCatching { LocalDate.parse(it) }.getOrElse { throw UsageError("--date must be YYYY-MM-DD") } }
            ?: DateRef.eveningOf(java.time.LocalDateTime.now(ZoneId.of(spaceNote.timezone)).toKotlinLocalDateTime())
        if (days !in 1..366) throw UsageError("--days must be 1 to 366")
        repeat(days) { i ->
            val evening = start.plus(DatePeriod(days = i))
            val q = EveningQuestion.forEvening(evening, spaceNote.specials)
            val text = if (another) EveningQuestion.another(q.text) else q.text
            echo(if (days == 1) "💬 $text" else "$evening ${evening.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}  $text")
        }
    }
}
