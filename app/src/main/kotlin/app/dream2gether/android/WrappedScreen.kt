package app.dream2gether.android

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.notes.MonthNote
import app.dream2gether.core.recap.MonthStats
import app.dream2gether.core.recap.WrappedStory
import app.dream2gether.core.recap.YearMonthKey
import app.dream2gether.core.space.SpaceLayout
import app.dream2gether.core.space.SpaceReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)
private val Card = Color(0xFF1D2140)

/** "October Wrapped" (B-403): pick a month, swipe through its story. */
@Composable
fun ColumnScope.WrappedScreen(session: SpaceSession, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var months by remember { mutableStateOf<List<YearMonthKey>>(emptyList()) }
    var month by remember { mutableStateOf<YearMonthKey?>(null) }
    var pages by remember { mutableStateOf<List<WrappedStory.Page>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(month) {
        problem = null
        runCatching {
            withContext(Dispatchers.IO) {
                val store = session.store() ?: error("Choose the space folder again")
                val nights = SpaceReader.nights(store)
                val moments = SpaceReader.moments(store)
                val all = (moments.map { YearMonthKey.of(MonthStats.dayOf(it)) } +
                    nights.map { YearMonthKey(it.recordedAt.year, it.recordedAt.month.ordinal + 1) })
                    .distinct().sortedByDescending { it.toString() }
                val pick = month ?: all.firstOrNull()
                val story = pick?.let { p ->
                    val page = store.readText(SpaceLayout.monthNote(p.toString()))?.let { runCatching { MonthNote.read(it) }.getOrNull() }
                    WrappedStory.pages(MonthStats.compute(p, nights, moments), page)
                }
                Triple(all, pick, story)
            }
        }.onSuccess { (all, pick, story) ->
            months = all
            if (month == null) month = pick
            pages = story
        }.onFailure { e -> problem = e.message ?: e.toString() }
    }

    TextButton(onClick = onBack) { Text("← Back") }
    if (months.size > 1) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            months.forEach { m ->
                TextButton(onClick = { month = m }) {
                    Text("${m.name.take(3)} ${m.year}", color = if (m == month) Gold else Soft.copy(alpha = 0.7f))
                }
            }
        }
    }
    val story = pages
    when {
        problem != null -> Text(problem!!, color = Color(0xFFE76F51))
        months.isEmpty() && story == null -> Text("No nights yet. Your first Wrapped comes after a few evenings 🌙", color = Soft)
        story == null -> Text("…", color = Soft)
        else -> {
            WrappedView(story, modifier = Modifier.weight(1f))
            month?.let { MonthExportBox(session, it) }
        }
    }
}

/** What the export row shows (B-404b). */
/** "Save to…" picked a place that may upload (B-505). */
data class CloudAsk(val target: Uri, val place: String)

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val done: Int, val total: Int) : ExportState
    /** [cloud]: a picked place off the phone, waiting for "Save anyway"; [saved]: where it went. */
    data class Ready(val done: MonthExport.Done, val size: String, val cloud: CloudAsk? = null, val saved: String? = null) : ExportState
    data class Failed(val message: String) : ExportState
}

@Composable
private fun MonthExportBox(session: SpaceSession, month: YearMonthKey) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(month) { mutableStateOf<ExportState>(ExportState.Idle) }
    var clips by remember { mutableStateOf(true) }
    fun write(ready: ExportState.Ready, uri: Uri, place: String?) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { MonthExport.saveTo(context, ready.done, uri) } }
                .onSuccess { state = ready.copy(cloud = null, saved = "Saved${place?.let { " to $it" } ?: ""}.") }
                .onFailure { e -> state = ExportState.Failed(e.message ?: e.toString()) }
        }
    }
    val saveTo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val ready = state as? ExportState.Ready
        if (uri != null && ready != null) {
            val cloud = CloudPlaces.cloudName(uri.authority)
            // Off the phone: ask first, the export isn't encrypted.
            if (cloud != null) state = ready.copy(cloud = CloudAsk(uri, cloud), saved = null) else write(ready, uri, null)
        }
    }
    ExportView(
        month = month,
        state = state,
        clips = clips,
        onClips = { clips = it },
        onExport = {
            state = ExportState.Working(0, 1)
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        MonthExport.build(context, session, month, clips) { d, t ->
                            // Late progress must not hide the finished zip.
                            scope.launch { if (state is ExportState.Working) state = ExportState.Working(d, t) }
                        }
                    }
                }.onSuccess { done -> state = ExportState.Ready(done, MonthExport.sizeLabel(done.file.length())) }
                    .onFailure { e -> state = ExportState.Failed(e.message ?: e.toString()) }
            }
        },
        onShare = { (state as? ExportState.Ready)?.let { MonthExport.share(context, it.done) } },
        onSave = { (state as? ExportState.Ready)?.let { saveTo.launch(it.done.name) } },
        onCloudOk = { (state as? ExportState.Ready)?.let { r -> r.cloud?.let { write(r, it.target, it.place) } } },
        onCloudCancel = {
            (state as? ExportState.Ready)?.let { r ->
                // The picker already made an empty file there: take it away again.
                r.cloud?.let { c -> runCatching { DocumentsContract.deleteDocument(context.contentResolver, c.target) } }
                state = r.copy(cloud = null)
            }
        },
    )
}

/** Export row under the story: voice clips on/off, Export, then Share / Save to…. */
@Composable
fun ExportView(
    month: YearMonthKey,
    state: ExportState,
    clips: Boolean,
    onClips: (Boolean) -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onCloudOk: () -> Unit = {},
    onCloudCancel: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        when (state) {
            is ExportState.Working -> Text("📦 Packing… ${state.done} / ${state.total}", color = Soft)
            is ExportState.Ready -> {
                val d = state.done
                Text("📦 ${d.name} · ${state.size}", color = Gold)
                Text("${d.moments} moments · ${d.photos} photos · ${d.clips} voice clips", color = Soft, fontSize = 13.sp)
                if (d.missing > 0) Text("${d.missing} files couldn't be added.", color = Color(0xFFE76F51), fontSize = 13.sp)
                val cloud = state.cloud
                if (cloud != null) {
                    Text(
                        "⚠️ That's ${cloud.place}, not this phone. The export isn't encrypted: the whole month " +
                            "(stories, photos, voice clips) would be uploaded there.",
                        color = Color(0xFFE76F51), fontSize = 13.sp,
                    )
                    Row {
                        TextButton(onClick = onCloudOk) { Text("Save anyway") }
                        TextButton(onClick = onCloudCancel) { Text("Cancel") }
                    }
                } else {
                    state.saved?.let { Text("✅ $it", color = Gold, fontSize = 13.sp) }
                    Row {
                        TextButton(onClick = onShare) { Text("Share") }
                        TextButton(onClick = onSave) { Text("Save to…") }
                        TextButton(onClick = onExport) { Text("Again") }
                    }
                    Text("Share sends the zip, unencrypted, to the app you pick.", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
                }
            }
            else -> {
                if (state is ExportState.Failed) Text("Export failed: ${state.message}", color = Color(0xFFE76F51), fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Switch(checked = clips, onCheckedChange = onClips)
                    Text("🔊 voice clips", color = Soft, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    Button(onClick = onExport) { Text("📦 Export ${month.name.take(3)}") }
                }
            }
        }
        Text("Private moments, full nights and transcripts stay on the phone.", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
    }
}

/** The story pages: swipe, or tap Next. */
@Composable
fun WrappedView(pages: List<WrappedStory.Page>, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            val p = pages[i]
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp).background(Card, RoundedCornerShape(20.dp)).padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(p.emoji, fontSize = 64.sp)
                Spacer(Modifier.height(16.dp))
                Text(p.headline, color = Gold, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(16.dp))
                p.lines.forEach { Text(it, color = Soft, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("${pager.currentPage + 1} / ${pages.size}", color = Soft.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (pager.currentPage < pages.lastIndex) {
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text("Next →") }
            }
        }
    }
}
