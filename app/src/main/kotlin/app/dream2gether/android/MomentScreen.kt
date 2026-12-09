package app.dream2gether.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.notes.shortDay
import app.dream2gether.core.space.Highlight
import app.dream2gether.core.space.MomentEdits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.toKotlinLocalDate

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)

/** One moment, editable (B-302). Loads and saves through core's [MomentEdits], off the main thread. */
@Composable
fun ColumnScope.MomentScreen(session: SpaceSession, id: MomentId, me: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var moment by remember { mutableStateOf<Moment?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun change(block: (MomentEdits) -> Moment) {
        scope.launch {
            problem = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = session.store() ?: error("Choose the space folder again")
                    block(MomentEdits(store))
                }
            }.onSuccess { moment = it }.onFailure { e -> problem = e.message ?: e.toString() }
        }
    }
    LaunchedEffect(id) { change { it.load(id) } }

    TextButton(onClick = onBack) { Text("← Back") }
    val m = moment
    if (m == null) {
        Text(problem ?: "…", color = Soft)
        return
    }
    MomentView(
        moment = m,
        onStar = { star -> change { it.setStar(id, star) } },
        onPrivate = { private -> change { it.setPrivate(id, private) } },
        onSave = { title, emoji, story -> change { it.edit(id, title, emoji, story) } },
        onComment = { text -> change { it.comment(id, me, text, java.time.LocalDate.now().toKotlinLocalDate()) } },
        modifier = Modifier.weight(1f),
    )
    problem?.let { Text(it, color = Color(0xFFE76F51)) }
}

/** The moment's fields and buttons, without any file I/O (so it can be tested on its own). */
@Composable
fun MomentView(
    moment: Moment,
    onStar: (Boolean) -> Unit,
    onPrivate: (Boolean) -> Unit,
    onSave: (title: String, emoji: String, story: String) -> Unit,
    onComment: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Keyed on the saved values only: tapping ⭐ doesn't throw away what you're typing.
    var emoji by remember(moment.id, moment.emoji) { mutableStateOf(moment.emoji) }
    var title by remember(moment.id, moment.title) { mutableStateOf(moment.title) }
    var story by remember(moment.id, moment.story) { mutableStateOf(TextFieldValue(moment.story)) }
    var comment by remember(moment.id, moment.comments.size) { mutableStateOf("") }
    val changed = emoji != moment.emoji || title != moment.title || story.text != moment.story

    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Row {
            OutlinedTextField(emoji, { emoji = it }, label = { Text("Emoji") }, singleLine = true, modifier = Modifier.width(88.dp))
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Text(details(moment), color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onStar(!moment.star) }) { Text(if (moment.star) "⭐ Starred" else "☆ Star") }
            OutlinedButton(onClick = { onPrivate(!moment.private) }) { Text(if (moment.private) "🙈 Private" else "👀 Shared") }
        }
        if (moment.private) Text("Private: stays in the space, never in recaps or exports.", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(story, { story = it }, label = { Text("Story") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                val r = Highlight.toggle(story.text, story.selection.start, story.selection.end)
                story = TextFieldValue(r.text, TextRange(r.selectionStart, r.selectionEnd))
            }) { Text("==Highlight==") }
            Button(enabled = changed, onClick = { onSave(title, emoji, story.text) }) { Text("Save") }
        }
        moment.quote?.let {
            Spacer(Modifier.height(4.dp))
            Text("“$it”", color = Gold, fontStyle = FontStyle.Italic)
        }
        Spacer(Modifier.height(16.dp))
        Text("💬 Comments", color = Soft, fontSize = 15.sp)
        moment.comments.forEach { c ->
            Text("${c.author} · ${c.date}: ${c.text}", color = Soft.copy(alpha = 0.85f), fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp))
        }
        Row {
            OutlinedTextField(comment, { comment = it }, label = { Text("Add a comment") }, modifier = Modifier.weight(1f))
            TextButton(enabled = comment.isNotBlank(), onClick = { onComment(comment); comment = "" }) { Text("Add") }
        }
    }
}

private fun details(m: Moment): String = listOfNotNull(
    m.date?.let { (if (m.dateConfidence == DateConfidence.APPROX) "≈ " else "") + shortDay(it) },
    m.categories.takeIf { it.isNotEmpty() }?.joinToString(" ") { "${it.emoji} ${it.label}" },
    m.people.takeIf { it.isNotEmpty() }?.joinToString(", "),
    m.places.takeIf { it.isNotEmpty() }?.joinToString(", ") { "📍 $it" },
).joinToString(" · ")
