package app.dream2gether.android

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import app.dream2gether.core.models.InstalledModel
import app.dream2gether.core.models.ModelKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Soft = Color(0xFFD9D6E8)

/** Installed models and "Add model". Stateless, so UI tests can drive it. */
@Composable
fun ModelsList(models: List<InstalledModel>, inUse: Set<String>, busy: String?, onAdd: () -> Unit, onRemove: (InstalledModel) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (models.none { it.kind == ModelKind.SPEECH }) {
            Text("No speech model yet: copy a ggml-….bin onto the phone (e.g. from the Mac), then add it.", color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        if (models.none { it.kind == ModelKind.LANGUAGE }) {
            Text("No moment-picking model yet: add a ….gguf, e.g. gemma-3-1b-it-Q4_K_M.gguf.", color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        models.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                val label = m.known?.label ?: m.file
                val mark = if (m.file in inUse) " ✓ in use" else ""
                val kind = if (m.kind == ModelKind.SPEECH) "🎙️" else "🧠"
                Text("$kind $label · ${m.sizeBytes / 1_000_000} MB$mark", color = Soft, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { onRemove(m) }) { Text("Remove", fontSize = 12.sp) }
            }
        }
        if (busy != null) Text(busy, color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        else TextButton(onClick = onAdd) { Text("Add model") }
    }
}

/** [ModelsList] wired to the phone's model storage and the system file picker. */
@Composable
fun ModelsCard() {
    val context = LocalContext.current
    val store = remember { ModelStore(context) }
    var models by remember { mutableStateOf(store.installed()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        error = null
        busy = "Copying…"
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.import(uri) { copied, total ->
                        val text = if (total > 0) "Copying… ${copied * 100 / total}%" else "Copying… ${copied / 1_000_000} MB"
                        scope.launch { busy = text }
                    }
                }
            }.onFailure { e -> error = e.message ?: e.toString() }
            busy = null
            models = store.installed()
        }
    }

    ModelsList(
        models = models,
        inUse = setOfNotNull(store.speech()?.name, store.language()?.name),
        busy = busy,
        onAdd = { picker.launch(arrayOf("*/*")) },
        onRemove = { m -> store.remove(m); models = store.installed() },
    )
    error?.let { Text("⚠️ $it", color = Color(0xFFE76F51), fontSize = 13.sp) }
}
