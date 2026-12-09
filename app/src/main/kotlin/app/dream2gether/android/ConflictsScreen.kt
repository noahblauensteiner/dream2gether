package app.dream2gether.android

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.space.ConflictCopies
import app.dream2gether.core.space.SpaceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)

/** A note changed on both phones before they synced, with what differs. */
data class ConflictItem(val conflict: ConflictCopies.Conflict, val differences: List<String>)

/** Pick which version of a note to keep (B-306). */
@Composable
fun ColumnScope.ConflictsScreen(session: SpaceSession, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var items by remember { mutableStateOf<List<ConflictItem>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun io(block: (SpaceStore) -> Unit) {
        scope.launch {
            problem = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = session.store() ?: error("Choose the space folder again")
                    block(store)
                    ConflictCopies.find(store).map { ConflictItem(it, ConflictCopies.differences(store, it)) }
                }
            }.onSuccess { items = it }.onFailure { e -> problem = e.message ?: e.toString() }
        }
    }
    LaunchedEffect(Unit) { io {} }

    TextButton(onClick = onBack) { Text("← Back") }
    val list = items
    if (list == null) {
        Text("…", color = Soft)
    } else {
        ConflictsView(list, onKeep = { c, keepCopy -> io { ConflictCopies.resolve(it, c, keepCopy) } }, modifier = Modifier.weight(1f))
    }
    problem?.let { Text(it, color = Color(0xFFE76F51)) }
}

@Composable
fun ConflictsView(items: List<ConflictItem>, onKeep: (ConflictCopies.Conflict, Boolean) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("Changed on both phones", color = Gold, fontSize = 18.sp)
        if (items.isEmpty()) Text("All sorted ✨", color = Soft)
        else Text("Both phones changed these notes before syncing. Pick the version to keep; the other is deleted.",
            color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        items.forEach { item ->
            val c = item.conflict
            Spacer(Modifier.height(16.dp))
            Text("📝 ${c.original.substringAfterLast('/').removeSuffix(".md")}", color = Soft, fontSize = 15.sp)
            Text("Other version saved ${c.savedAt}", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
            item.differences.forEach { Text(it, color = Soft.copy(alpha = 0.85f), fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
            OutlinedButton(onClick = { onKeep(c, false) }) { Text("Keep − (in place)", fontSize = 13.sp) }
            OutlinedButton(onClick = { onKeep(c, true) }) { Text("Keep + (${c.savedAt})", fontSize = 13.sp) }
        }
    }
}
