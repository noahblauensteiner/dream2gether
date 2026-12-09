package app.dream2gether.android

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.model.Collection
import app.dream2gether.core.model.DateConfidence
import app.dream2gether.core.model.Moment
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.notes.shortDay
import app.dream2gether.core.space.Collections
import app.dream2gether.core.space.HearIt
import app.dream2gether.core.space.Highlight
import app.dream2gether.core.space.MomentEdits
import app.dream2gether.core.space.MomentMerge
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.ShareCard
import app.dream2gether.core.space.SpaceReader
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

    // ▶️ Hear it: where in the night's recording this moment was talked about.
    val context = LocalContext.current
    val player = remember { NightPlayer(context) }
    var hearing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    // 📷 Photos: picked with the system photo picker (no permission), re-encoded, copied into the space.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) change { edits ->
            uris.fold(edits.load(id)) { _, uri -> edits.addPhoto(id, PhotoImport.toJpeg(context, uri)) }
        }
    }
    var thumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(moment?.photos) {
        val names = moment?.photos ?: return@LaunchedEffect
        thumbs = withContext(Dispatchers.IO) {
            names.mapNotNull { name ->
                val uri = SpaceLayout.photoPath(name)?.let(session::uriOf) ?: return@mapNotNull null
                PhotoImport.thumbnail(context, uri)?.let { name to it }
            }.toMap()
        }
    }

    // 📚 Add to…: which collections this moment is in.
    var collections by remember { mutableStateOf<List<Collection>>(emptyList()) }
    fun collect(block: (Collections) -> Unit) {
        scope.launch {
            problem = null
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = session.store() ?: error("Choose the space folder again")
                    Collections(store).also(block).list()
                }
            }.onSuccess { collections = it }.onFailure { e -> problem = e.message ?: e.toString() }
        }
    }
    LaunchedEffect(id) { collect {} }

    // 🔗 Merge: other moments of the same night first, then the nearest by date.
    var candidates by remember { mutableStateOf<List<Pair<MomentId, String>>>(emptyList()) }
    LaunchedEffect(moment?.id, moment?.merged) {
        val m = moment ?: return@LaunchedEffect
        candidates = withContext(Dispatchers.IO) {
            runCatching {
                val store = session.store() ?: return@runCatching emptyList()
                SpaceReader.moments(store).filter { it.id != m.id }
                    .sortedWith(compareBy<Moment>({ it.night != m.night }, { o -> daysApart(o.date, m.date) }))
                    .take(MAX_CANDIDATES)
                    .map { it.id to "${it.emoji} ${it.title}" }
            }.getOrDefault(emptyList())
        }
    }

    var hear by remember { mutableStateOf<Pair<Uri, HearIt.Window>?>(null) }
    LaunchedEffect(moment?.audioFromMs, moment?.audioToMs) {
        val m = moment ?: return@LaunchedEffect
        hear = withContext(Dispatchers.IO) {
            runCatching {
                val store = session.store() ?: return@runCatching null
                val night = SpaceReader.night(store, m.night) ?: return@runCatching null
                val file = night.audioFile ?: return@runCatching null
                val uri = session.uriOf(SpaceLayout.audio(night.id, file.substringAfterLast('.'))) ?: return@runCatching null
                HearIt.window(m, night.durationS * 1000L)?.let { uri to it }
            }.getOrNull()
        }
    }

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
        collections = collections.map { it.fileName to it.title },
        inCollections = collections.filter { id in it.moments }.map { it.fileName }.toSet(),
        onToggleCollection = { name ->
            val inIt = collections.firstOrNull { it.fileName == name }?.moments?.contains(id) == true
            collect { if (inIt) it.remove(name, id) else it.add(name, id) }
        },
        onNewCollection = { title -> collect { c -> c.add(c.create(title).fileName, id) } },
        thumbs = thumbs,
        onAddPhotos = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onRemovePhoto = { name -> change { it.removePhoto(id, name) } },
        onShare = {
            scope.launch {
                problem = null
                runCatching {
                    val m = moment ?: return@runCatching
                    val card = ShareCard.of(m)
                    val file = withContext(Dispatchers.IO) {
                        val photo = m.photos.firstNotNullOfOrNull { name ->
                            SpaceLayout.photoPath(name)?.let(session::uriOf)?.let { PhotoImport.load(context, it, 1080) }
                        }
                        ShareCardImage.render(context, m.id.value, card, photo)
                    }
                    ShareCardImage.share(context, file, card)
                }.onFailure { e -> problem = e.message ?: e.toString() }
            }
        },
        mergeCandidates = candidates,
        onMerge = { other ->
            change { edits ->
                val store = session.store() ?: error("Choose the space folder again")
                MomentMerge(store).merge(id, other)
                edits.load(id)
            }
            collect {}
        },
        hearIt = hear?.second?.label,
        hearing = hearing,
        onHear = {
            hear?.let { (uri, w) ->
                hearing = runCatching { player.toggle(id.value, uri, w.fromMs, w.toMs) { hearing = false } != null }
                    .getOrElse { e -> problem = "Can't play it: ${e.message}"; false }
            }
        },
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
    /** `01:00–01:41`, when the moment has a stretch of recording to play. */
    hearIt: String? = null,
    hearing: Boolean = false,
    onHear: () -> Unit = {},
    onShare: () -> Unit = {},
    mergeCandidates: List<Pair<MomentId, String>> = emptyList(),
    onMerge: (MomentId) -> Unit = {},
    collections: List<Pair<String, String>> = emptyList(),
    inCollections: Set<String> = emptySet(),
    onToggleCollection: (String) -> Unit = {},
    onNewCollection: (String) -> Unit = {},
    thumbs: Map<String, ImageBitmap> = emptyMap(),
    onAddPhotos: () -> Unit = {},
    onRemovePhoto: (String) -> Unit = {},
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
        if (moment.private) Text("Private: stays in the space, never in recaps, exports or shares.", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
        else TextButton(onClick = onShare) { Text("📤 Share as a card") }
        hearIt?.let {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = onHear) { Text(if (hearing) "■ Stop" else "▶️ Hear it · $it") }
        }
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
        Text("📷 Photos", color = Soft, fontSize = 15.sp)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            moment.photos.forEach { name ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(modifier = Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                        val thumb = thumbs[name]
                        if (thumb != null) Image(thumb, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp))
                        else Text("🖼️", fontSize = 32.sp)
                    }
                    TextButton(onClick = { onRemovePhoto(name) }) { Text("Remove", fontSize = 12.sp) }
                }
            }
        }
        TextButton(onClick = onAddPhotos) { Text("📷 Add photos") }
        Spacer(Modifier.height(12.dp))
        Text("📚 Add to…", color = Soft, fontSize = 15.sp)
        collections.forEach { (name, title) ->
            val inIt = name in inCollections
            TextButton(onClick = { onToggleCollection(name) }) { Text(if (inIt) "✓ $title" else "+ $title") }
        }
        var newTitle by remember(moment.id, collections.size) { mutableStateOf("") }
        Row {
            OutlinedTextField(newTitle, { newTitle = it }, label = { Text("New collection") }, singleLine = true, modifier = Modifier.weight(1f))
            TextButton(enabled = newTitle.isNotBlank(), onClick = { onNewCollection(newTitle) }) { Text("Create") }
        }
        if (mergeCandidates.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            var picking by remember(moment.id) { mutableStateOf(false) }
            var chosen by remember(moment.id, moment.merged) { mutableStateOf<Pair<MomentId, String>?>(null) }
            TextButton(onClick = { picking = !picking; chosen = null }) { Text("🔗 Merge with another moment…") }
            val pick = chosen
            if (pick != null) {
                Text("Merge “${pick.second}” into this one? Its story, photos and comments come along, then it's deleted.",
                    color = Soft, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onMerge(pick.first); chosen = null; picking = false }) { Text("Merge") }
                    TextButton(onClick = { chosen = null }) { Text("Cancel") }
                }
            } else if (picking) {
                mergeCandidates.forEach { c -> TextButton(onClick = { chosen = c }) { Text(c.second, fontSize = 13.sp) } }
            }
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

private const val MAX_PHOTOS = 10
private const val MAX_CANDIDATES = 12

private fun daysApart(a: kotlinx.datetime.LocalDate?, b: kotlinx.datetime.LocalDate?): Long =
    if (a == null || b == null) Long.MAX_VALUE else kotlin.math.abs(a.toEpochDays().toLong() - b.toEpochDays().toLong())
