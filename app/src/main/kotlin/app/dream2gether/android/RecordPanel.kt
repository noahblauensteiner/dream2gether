package app.dream2gether.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.dream2gether.core.record.Levels

private const val QUESTION = "What was your favourite moment today?"

/** The big button: tap to record, tap to stop, long-press to throw the recording away. */
@Composable
fun RecordPanel(me: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    val state by RecordingBus.state.collectAsState()
    var note by remember { mutableStateOf<String?>(null) }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.RECORD_AUDIO] == true) RecorderService.start(context, me, QUESTION)
        else note = "dream2gether needs the microphone to record. Nothing is ever sent anywhere."
    }

    fun startRecording() {
        note = null
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (mic) {
            RecorderService.start(context, me, QUESTION)
        } else {
            val wanted = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            askMic.launch(wanted.toTypedArray())
        }
    }

    LaunchedEffect(state) { if (state is RecordingBus.State.Saved) onSaved() }

    val recording = state as? RecordingBus.State.Recording
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(QUESTION, color = Color(0xFFD9D6E8).copy(alpha = 0.7f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(160.dp)
                .clip(CircleShape)
                .background(if (recording != null) Color(0xFF7A2E3A).copy(alpha = 0.5f + glow(recording.levelDb)) else MaterialTheme.colorScheme.primary)
                .pointerInput(recording != null) {
                    detectTapGestures(
                        onTap = { if (recording != null) RecorderService.stop(context) else if (state != RecordingBus.State.Saving) startRecording() },
                        onLongPress = { if (recording != null) RecorderService.discard(context) },
                    )
                },
        ) {
            if (recording != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("■", fontSize = 28.sp, color = Color.White)
                    Text(clock(recording.elapsedMs), fontSize = 22.sp, color = Color.White)
                }
            } else {
                Text("● Record", fontSize = 20.sp, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        Spacer(Modifier.height(16.dp))
        val line = when (val s = state) {
            is RecordingBus.State.Recording -> "Tap to stop · long-press to throw away"
            RecordingBus.State.Saving -> "Saving…"
            is RecordingBus.State.Saved -> "🌙 Saved: ${s.label}. ${s.why}"
            is RecordingBus.State.Discarded -> "🗑️ ${s.why}"
            is RecordingBus.State.Failed -> "⚠️ ${s.message}"
            RecordingBus.State.Idle -> null
        }
        (note ?: line)?.let { Text(it, color = Color(0xFFD9D6E8).copy(alpha = 0.75f), textAlign = TextAlign.Center) }
    }
}

/** 0 (silence) … 0.5 (loud): the button glows a little while you talk. */
private fun glow(db: Double): Float = (((db - Levels.FLOOR_DB) / -Levels.FLOOR_DB).coerceIn(0.0, 1.0) * 0.5).toFloat()

private fun clock(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}
