package app.dream2gether.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.dream2gether.core.questions.BedtimeReminder

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)
private val Card = Color(0xFF1D2140)

/** ⏰ Bedtime nudge settings (B-502), saved and scheduled as you change them. */
@Composable
fun BedtimeCard(session: SpaceSession) {
    val context = LocalContext.current
    val prefs = session.prefs
    var on by remember { mutableStateOf(prefs.bedtimeOn) }
    var at by remember { mutableStateOf(prefs.bedtimeAt) }
    var note by remember { mutableStateOf<String?>(null) }

    fun save() {
        prefs.bedtimeOn = on
        prefs.bedtimeAt = at
        Bedtime.schedule(context)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { on = true; save() } else note = "Notifications are off for dream2gether, so the nudge can't show. Turn them on in the phone's settings."
    }
    BedtimeView(
        on = on,
        time = BedtimeReminder.label(at),
        note = note,
        onToggle = { want ->
            note = null
            val needsAsk = want && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsAsk) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else { on = want; save() }
        },
        onStep = { steps -> at = BedtimeReminder.step(at, steps); save() },
    )
}

@Composable
fun BedtimeView(on: Boolean, time: String, note: String?, onToggle: (Boolean) -> Unit, onStep: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Card, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("⏰ Bedtime nudge", color = Soft, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = onToggle)
        }
        if (on) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onStep(-1) }) { Text("−", fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = "15 minutes earlier" }) }
                Text(time, color = Gold, fontSize = 20.sp)
                TextButton(onClick = { onStep(1) }) { Text("+", fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = "15 minutes later" }) }
            }
            Text(
                "Around $time with tonight's question (it may come up to 15 minutes late). " +
                    "Skipped on evenings you already recorded on this phone. After a restart, open the app once to set it again.",
                color = Soft.copy(alpha = 0.6f), fontSize = 12.sp,
            )
        } else {
            Text("Off. Switch on for a gentle reminder at bedtime.", color = Soft.copy(alpha = 0.6f), fontSize = 12.sp)
        }
        note?.let { Text(it, color = Color(0xFFE76F51), fontSize = 12.sp) }
    }
}
