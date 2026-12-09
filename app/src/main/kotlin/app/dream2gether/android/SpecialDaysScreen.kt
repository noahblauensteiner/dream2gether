package app.dream2gether.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.questions.EveningQuestion
import app.dream2gether.core.questions.SpecialDay
import app.dream2gether.core.space.SpaceEdits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)
private val Warn = Color(0xFFE76F51)

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 🎉 Special days (B-501): anniversaries and birthdays get their own evening question. */
@Composable
fun ColumnScope.SpecialDaysScreen(session: SpaceSession, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var lines by remember { mutableStateOf<List<String>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun change(block: (SpaceEdits) -> List<String>) {
        problem = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { block(SpaceEdits(session.store() ?: error("Choose the space folder again"))) } }
                .onSuccess { lines = it }
                .onFailure { e -> problem = e.message ?: e.toString() }
        }
    }
    LaunchedEffect(Unit) { change { it.specialDays() } }

    TextButton(onClick = onBack) { Text("← Back") }
    SpecialDaysView(
        lines = lines.orEmpty(),
        problem = problem,
        onAdd = { text -> change { it.addSpecialDay(text) } },
        onRemove = { line -> change { it.removeSpecialDay(line) } },
    )
}

@Composable
fun SpecialDaysView(lines: List<String>, problem: String?, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var date by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("🎉 Special days", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Text("On these evenings the app asks its own question. Both phones see them (they live in space.md).", color = Soft, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        if (lines.isEmpty()) Text("None yet. Your anniversary? Birthdays?", color = Soft.copy(alpha = 0.7f))
        lines.forEach { line ->
            val day = SpecialDay.parse(line)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    if (day == null) {
                        Text(line, color = Warn)
                        Text("Can't read this one: use MM-DD and a name", color = Warn, fontSize = 12.sp)
                    } else {
                        Text("${day.day} ${MONTHS[day.month - 1]} · ${day.label}", color = Soft)
                        Text(day.question ?: EveningQuestion.forEvening(sampleDate(day), listOf(day)).text, color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
                    }
                }
                TextButton(onClick = { onRemove(line) }) { Text("✕", modifier = Modifier.semantics { contentDescription = "Remove special day" }) }
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(date, { date = it }, label = { Text("Date (MM-DD)") }, placeholder = { Text("06-14") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, placeholder = { Text("Our anniversary") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(question, { question = it }, label = { Text("Own question (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val line = specialDayLine(date, name, question)
        if (date.isNotBlank() && name.isNotBlank() && line == null) Text("Date as MM-DD, like 06-14", color = Warn, fontSize = 13.sp)
        problem?.let { Text(it, color = Warn, fontSize = 13.sp) }
        Button(enabled = line != null, onClick = {
            line?.let(onAdd)
            date = ""; name = ""; question = ""
        }) { Text("Add") }
    }
}

/** The `space.md` line for the form, or null when it doesn't make a special day. */
fun specialDayLine(date: String, name: String, question: String): String? {
    val text = "${date.trim()} ${name.trim()}" + question.trim().takeIf { it.isNotEmpty() }?.let { " | $it" }.orEmpty()
    return SpecialDay.parse(text)?.toString()
}

/** A leap year, so every special day (29 Feb too) exists: just to show its question. */
private fun sampleDate(d: SpecialDay) = kotlinx.datetime.LocalDate(2028, d.month, d.day)
