package app.dream2gether.android

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dream2gether.core.model.MomentId
import app.dream2gether.core.model.NightStatus
import app.dream2gether.core.space.NightRow

private val Soft = Color(0xFFD9D6E8)

/** The space's nights, newest first, each with a play button for its recording. */
@Composable
fun NightsList(
    nights: List<NightRow>,
    playing: String?,
    onPlay: (NightRow) -> Unit,
    modifier: Modifier = Modifier,
    jobs: Map<String, NightJob> = emptyMap(),
    onTranscribe: (NightRow) -> Unit = {},
    onPickMoments: (NightRow) -> Unit = {},
    onOpenMoment: (MomentId) -> Unit = {},
) {
    if (nights.isEmpty()) {
        Text("No nights yet. Tonight's the first one 🌙", color = Soft.copy(alpha = 0.6f), modifier = modifier)
        return
    }
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(nights, key = { it.id.value }) { night ->
            NightItem(night, night.id.value == playing, onPlay, jobs[night.id.value], onTranscribe, onPickMoments, onOpenMoment)
        }
    }
}

@Composable
private fun NightItem(
    night: NightRow,
    isPlaying: Boolean,
    onPlay: (NightRow) -> Unit,
    job: NightJob?,
    onTranscribe: (NightRow) -> Unit,
    onPickMoments: (NightRow) -> Unit,
    onOpenMoment: (MomentId) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text("${night.day} · ${night.time} · ${night.minutes} min · ${night.recordedBy}", color = Soft, fontSize = 15.sp)
            if (job == null && night.moments.isNotEmpty()) {
                night.moments.forEachIndexed { i, label ->
                    val id = night.momentIds.getOrNull(i)
                    Text(
                        label,
                        color = Soft.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 3.dp).then(if (id != null) Modifier.clickable { onOpenMoment(id) } else Modifier),
                    )
                }
            }
            val detail = when {
                job != null -> job.text
                night.moments.isNotEmpty() -> null
                night.status == NightStatus.RECORDED -> "Recorded · not processed yet"
                night.status == NightStatus.TRANSCRIBED -> "Transcribed · ${night.lines} lines · moments next"
                night.status == NightStatus.FAILED -> "⚠️ ${night.error ?: "Processing failed"}"
                else -> "No favourite moments in this one"
            }
            detail?.let { Text(it, color = Soft.copy(alpha = 0.65f), fontSize = 13.sp) }
            val idle = job?.running != true
            // A failed night retries the step it got stuck on: no transcript yet, or no moments yet.
            val failed = night.status == NightStatus.FAILED
            val canTranscribe = idle && night.audioPath != null &&
                (night.status == NightStatus.RECORDED || (failed && night.lines == 0))
            if (canTranscribe) TextButton(onClick = { onTranscribe(night) }) { Text("Transcribe", fontSize = 13.sp) }
            if (idle && (night.status == NightStatus.TRANSCRIBED || (failed && night.lines > 0))) {
                TextButton(onClick = { onPickMoments(night) }) { Text("Pick moments", fontSize = 13.sp) }
            }
        }
        if (night.audioPath != null) {
            TextButton(
                onClick = { onPlay(night) },
                modifier = Modifier.semantics { contentDescription = if (isPlaying) "Stop ${night.day}" else "Play ${night.day}" },
            ) { Text(if (isPlaying) "■" else "▶", fontSize = 20.sp) }
        }
    }
}
