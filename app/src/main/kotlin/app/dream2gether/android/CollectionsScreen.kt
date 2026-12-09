package app.dream2gether.android

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.model.Collection
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.space.Collections
import app.dream2gether.core.space.SpaceReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)

/** One row of a collection: the moment and its label (`🍜 Ramen from scratch`). */
data class CollectionItem(val id: MomentId, val label: String)

/** Albums, projects and artworks (B-305): open one, reorder it, or open a board in Obsidian. */
@Composable
fun ColumnScope.CollectionsScreen(session: SpaceSession, onOpenMoment: (MomentId) -> Unit, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler { if (open != null) open = null else onBack() }
    var all by remember { mutableStateOf<List<Collection>>(emptyList()) }
    var canvases by remember { mutableStateOf<List<String>>(emptyList()) }
    var items by remember { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun io(block: (Collections) -> Unit) {
        scope.launch {
            problem = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = session.store() ?: error("Choose the space folder again")
                    val c = Collections(store)
                    block(c)
                    val list = c.list()
                    val shown = open?.let { name -> list.firstOrNull { it.fileName == name } }
                    Triple(list, c.canvases(), shown?.moments.orEmpty().map { id ->
                        CollectionItem(id, SpaceReader.moment(store, id)?.let { "${it.emoji} ${it.title}" } ?: "❓ ${id.value}")
                    })
                }
            }.onSuccess { (list, boards, rows) ->
                all = list
                canvases = boards
                items = rows
            }.onFailure { e -> problem = e.message ?: e.toString() }
        }
    }
    LaunchedEffect(open) { io {} }

    TextButton(onClick = { if (open != null) open = null else onBack() }) { Text("← Back") }
    val shown = all.firstOrNull { it.fileName == open }
    if (open != null && shown != null) {
        CollectionView(
            title = shown.title,
            items = items,
            onMove = { id, by -> io { it.move(shown.fileName, id, by) } },
            onRemove = { id -> io { it.remove(shown.fileName, id) } },
            onOpenMoment = onOpenMoment,
            modifier = Modifier.weight(1f),
        )
    } else {
        CollectionsView(
            collections = all,
            canvases = canvases,
            onOpen = { open = it },
            onOpenCanvas = { path -> problem = openInObsidian(context, session.folderName(), path) },
            modifier = Modifier.weight(1f),
        )
    }
    problem?.let { Text(it, color = Color(0xFFE76F51)) }
}

@Composable
fun CollectionsView(
    collections: List<Collection>,
    canvases: List<String>,
    onOpen: (String) -> Unit,
    onOpenCanvas: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("📚 Collections", color = Gold, fontSize = 18.sp)
        if (collections.isEmpty()) {
            Text("None yet. Open a moment and tap a collection under “Add to”, or make a new one there.",
                color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        collections.forEach { c ->
            val count = if (c.moments.size == 1) "1 moment" else "${c.moments.size} moments"
            Text("${c.title} · ${c.kind.key} · $count", color = Soft, fontSize = 15.sp,
                modifier = Modifier.fillMaxWidth().clickable { onOpen(c.fileName) }.padding(vertical = 8.dp))
        }
        if (canvases.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("🎨 Boards (edit them in Obsidian)", color = Gold, fontSize = 16.sp)
            canvases.forEach { path ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(path.substringAfterLast('/').removeSuffix(".canvas"), color = Soft, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onOpenCanvas(path) }) { Text("Open in Obsidian", fontSize = 13.sp) }
                }
            }
        }
    }
}

@Composable
fun CollectionView(
    title: String,
    items: List<CollectionItem>,
    onMove: (MomentId, Int) -> Unit,
    onRemove: (MomentId) -> Unit,
    onOpenMoment: (MomentId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(title, color = Gold, fontSize = 18.sp)
        if (items.isEmpty()) Text("Empty so far. Add moments from their own screen.", color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        items.forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.label, color = Soft, fontSize = 15.sp,
                    modifier = Modifier.weight(1f).clickable { onOpenMoment(item.id) }.padding(vertical = 6.dp))
                TextButton(enabled = i > 0, onClick = { onMove(item.id, -1) }) { Text("↑") }
                TextButton(enabled = i < items.lastIndex, onClick = { onMove(item.id, 1) }) { Text("↓") }
                TextButton(onClick = { onRemove(item.id) }) { Text("✕", modifier = Modifier.semantics { contentDescription = "Remove from collection" }) }
            }
        }
    }
}

/** Opens a file of the space in Obsidian (vault = the space folder's name). Returns a problem, if any. */
private fun openInObsidian(context: Context, vault: String?, path: String): String? {
    if (vault == null) return "Choose the space folder again"
    val uri = Uri.parse("obsidian://open?vault=${Uri.encode(vault)}&file=${Uri.encode(path)}")
    return try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (_: ActivityNotFoundException) {
        "Obsidian isn't installed on this phone. Open the board on the Mac instead."
    }
}
