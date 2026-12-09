package app.dream2gether.android

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import app.dream2gether.core.backup.Backup
import app.dream2gether.core.backup.BackupReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate as JavaDate

private val Soft = Color(0xFFD9D6E8)
private val Gold = Color(0xFFE9C46A)
private val Warn = Color(0xFFE76F51)
private val Card = Color(0xFF1D2140)

/** Today on this phone, for the backup date and the reminder. */
internal fun today() = kotlinx.datetime.LocalDate.parse(JavaDate.now().toString())

/** What the backup screen shows. */
sealed interface BackupState {
    data object Idle : BackupState
    data class Working(val done: Int, val total: Int) : BackupState
    /** [cloud]: the place, when it's off the phone (B-505). */
    data class Done(val files: Int, val name: String, val cloud: String? = null) : BackupState
    data class Failed(val message: String) : BackupState
}

/** Why a passphrase can't be used yet, or null when it's fine. */
fun passphraseProblem(first: String, again: String?): String? = when {
    first.length < Backup.MIN_PASSPHRASE -> "At least ${Backup.MIN_PASSPHRASE} characters"
    again != null && again != first -> "The two passphrases differ"
    else -> null
}

/** 🔐 Backup (B-405b): passphrase twice, then pick where the `.d2g` file goes. */
@Composable
fun ColumnScope.BackupScreen(session: SpaceSession, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<BackupState>(BackupState.Idle) }
    var last by remember { mutableStateOf(session.prefs.lastBackup) }
    var pending by remember { mutableStateOf<CharArray?>(null) }
    val target = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val pass = pending
        pending = null
        if (uri == null || pass == null) {
            pass?.fill(' ')
            state = BackupState.Idle
            return@rememberLauncherForActivityResult
        }
        state = BackupState.Working(0, 1)
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val store = session.store() ?: error("Choose the space folder again")
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Can't write there")
                    val summary = try {
                        out.buffered().use { Backup.write(store, it, pass) { d, t -> scope.launch { if (state is BackupState.Working) state = BackupState.Working(d, t) } } }
                    } finally {
                        pass.fill(' ')
                    }
                    summary to (DocumentFile.fromSingleUri(context, uri)?.name ?: Backup.fileName(today()))
                }
            }.onSuccess { (s, name) ->
                session.prefs.lastBackup = today()
                last = session.prefs.lastBackup
                state = BackupState.Done(s.files, name, CloudPlaces.cloudName(uri.authority))
            }.onFailure { e -> state = BackupState.Failed(e.message ?: e.toString()) }
        }
    }
    TextButton(onClick = onBack) { Text("← Back") }
    BackupView(
        lastLabel = BackupReminder.label(last, today()),
        state = state,
        onBackup = { pass ->
            pending = pass
            target.launch(Backup.fileName(today()))
        },
    )
}

@Composable
fun BackupView(lastLabel: String, state: BackupState, onBackup: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("🔐 Encrypted backup", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Text(lastLabel, color = Soft.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Text(
            "The whole space (notes, recordings, photos) in one file, locked with a passphrase. " +
                "Save it to a USB stick or a computer. Without the passphrase nobody can open it, not even you.",
            color = Soft,
        )
        Spacer(Modifier.height(12.dp))
        when (state) {
            is BackupState.Working -> Text("Sealing… ${state.done} / ${state.total} files", color = Soft)
            is BackupState.Done -> {
                Text("✅ Backed up ${state.files} files to ${state.name}", color = Gold)
                state.cloud?.let { Text("It's on $it. It's encrypted, so only your passphrase opens it. Keep a copy off the cloud too.", color = Soft, fontSize = 13.sp) }
            }
            else -> {
                OutlinedTextField(first, { first = it }, label = { Text("Passphrase") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(again, { again = it }, label = { Text("Same passphrase again") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                val problem = passphraseProblem(first, again.ifEmpty { null })
                if (first.isNotEmpty() && problem != null) Text(problem, color = Warn, fontSize = 13.sp)
                if (state is BackupState.Failed) Text("Backup failed: ${state.message}", color = Warn, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Button(enabled = again.isNotEmpty() && problem == null, onClick = {
                    onBackup(first.toCharArray())
                    first = ""
                    again = ""
                }) { Text("Save backup to…") }
            }
        }
    }
}

/** The gentle monthly nudge on Home (B-405b). */
@Composable
fun BackupReminderCard(label: String, onBackup: () -> Unit, onLater: () -> Unit, onAlreadyDid: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Card, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text("🔐 Time for a backup? $label.", color = Soft, fontSize = 14.sp)
        Row {
            TextButton(onClick = onBackup) { Text("Back up") }
            TextButton(onClick = onLater) { Text("Later") }
            TextButton(onClick = onAlreadyDid) { Text("Already did") }
        }
    }
}

/** On a new phone: open a backup into the empty folder you just picked (B-405b). */
@Composable
fun RestoreFromBackup(session: SpaceSession, folder: Uri, onRestored: (SpaceSession.State) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf<Int?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            file = uri
            fileName = DocumentFile.fromSingleUri(context, uri)?.name ?: "backup"
        }
    }
    RestoreView(
        fileName = fileName,
        working = working,
        problem = problem,
        onPick = { pick.launch(arrayOf("*/*")) },
        onRestore = { pass ->
            val backup = file ?: return@RestoreView
            problem = null
            working = 0
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        try {
                            session.restore(folder, backup, pass) { n -> scope.launch { if (working != null) working = n } }
                        } finally {
                            pass.fill(' ')
                        }
                    }
                }.onSuccess { s -> working = null; onRestored(s) }
                    .onFailure { e ->
                        working = null
                        problem = when (e) {
                            is Backup.WrongPassphrase, is Backup.NotABackup -> e.message
                            else -> "Restore stopped: ${e.message}. Empty the folder before trying again."
                        }
                    }
            }
        },
    )
}

@Composable
fun RestoreView(fileName: String?, working: Int?, problem: String?, onPick: () -> Unit, onRestore: (CharArray) -> Unit) {
    var pass by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text("📂 Or restore a backup here", color = Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        when {
            working != null -> Text("Opening… $working files", color = Soft)
            fileName == null -> TextButton(onClick = onPick) { Text("Pick a .d2g backup") }
            else -> {
                Text(fileName, color = Soft, fontSize = 13.sp)
                OutlinedTextField(pass, { pass = it }, label = { Text("Passphrase") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                Row {
                    Button(enabled = pass.isNotEmpty(), onClick = { onRestore(pass.toCharArray()); pass = "" }) { Text("Restore") }
                    TextButton(onClick = onPick) { Text("Other file") }
                }
            }
        }
        problem?.let { Text(it, color = Warn, fontSize = 13.sp) }
    }
}
