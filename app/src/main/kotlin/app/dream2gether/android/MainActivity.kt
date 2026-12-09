package app.dream2gether.android

import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.datetime.toKotlinLocalDateTime
import app.dream2gether.core.lock.AppLock
import app.dream2gether.core.questions.EveningQuestion
import app.dream2gether.core.extract.DateRef
import app.dream2gether.core.backup.BackupReminder
import app.dream2gether.core.model.MomentId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /** The optional app lock (B-503): locked on a cold start and after [AppLock.GRACE_MS] away. */
    private val locked = mutableStateOf(false)
    private var awaySince: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = SpaceSession(applicationContext)
        // A rotation recreates the activity: carry the lock state over instead of asking again.
        awaySince = savedInstanceState?.getLong(AWAY_SINCE, -1L)?.takeIf { it >= 0 }
        locked.value = session.prefs.lockOn && (savedInstanceState?.getBoolean(LOCKED, true) ?: true)
        hideFromRecents(session.prefs.lockOn)
        setContent {
            if (locked.value) LockGate(onUnlocked = { locked.value = false })
            else App(session, onLockChanged = ::hideFromRecents)
        }
    }

    override fun onStart() {
        super.onStart()
        val away = awaySince
        if (away != null && SpacePrefs(this).lockOn && AppLock.locksAgain(away, SystemClock.elapsedRealtime())) locked.value = true
        awaySince = null
    }

    override fun onStop() {
        super.onStop()
        awaySince = SystemClock.elapsedRealtime()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(LOCKED, locked.value)
        awaySince?.let { outState.putLong(AWAY_SINCE, it) }
    }

    /** With the lock on, the recent-apps view shows no picture of the app (Android 13+). */
    private fun hideFromRecents(lockOn: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(!lockOn)
    }

    private companion object {
        const val LOCKED = "locked"
        const val AWAY_SINCE = "away_since"
    }
}

/** Dark and dim: this app is used in bed with the lights off. */
private val Night = darkColorScheme(
    background = Color(0xFF0E1020),
    surface = Color(0xFF15182B),
    primary = Color(0xFFE9C46A),
    onPrimary = Color(0xFF1B1B1F),
    onBackground = Color(0xFFD9D6E8),
    onSurface = Color(0xFFD9D6E8),
)

@Composable
fun App(session: SpaceSession, onLockChanged: (Boolean) -> Unit = {}) {
    var state by remember { mutableStateOf<SpaceSession.State?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun run(block: () -> SpaceSession.State) {
        scope.launch {
            error = null
            state = runCatching { withContext(Dispatchers.IO) { block() } }
                .getOrElse { e -> error = e.message ?: e.toString(); state }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) run { session.choose(uri) }
    }
    // Every time the app comes back to the screen: save waiting recordings, then re-read the
    // folder, which may have changed (copied over from the Mac, edited in Obsidian).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            withContext(Dispatchers.IO) { PendingRecordings.saveAll(session.context) }
            NightProcessingJob.schedule(session.context)
            Bedtime.schedule(session.context)
            run { session.load() }
        }
    }

    MaterialTheme(colorScheme = Night) {
        Column(
            modifier = Modifier.fillMaxSize().background(Night.background).padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = if (state is SpaceSession.State.Open) Arrangement.Top else Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🌙", fontSize = if (state is SpaceSession.State.Open) 36.sp else 56.sp)
            Spacer(Modifier.height(12.dp))
            when (val s = state) {
                null -> Text("…", color = Night.onBackground)
                SpaceSession.State.NoFolder -> ChooseFolder { picker.launch(null) }
                is SpaceSession.State.NeedsSpace -> {
                    CreateSpace(s, onCreate = { name, me, partner ->
                        run { session.create(s.folder, name, me, partner) }
                    }, onOtherFolder = { picker.launch(null) })
                    if (!s.notEmpty) {
                        Spacer(Modifier.height(24.dp))
                        RestoreFromBackup(session, s.folder, onRestored = { state = it })
                    }
                }
                is SpaceSession.State.Open -> SpaceHome(s.summary, session.prefs.me, onPickMe = { id ->
                    session.prefs.me = id
                    run { session.load() }
                }, onOtherFolder = {
                    session.forget()
                    picker.launch(null)
                }, onSaved = { run { session.load() } }, session = session, onLockChanged = onLockChanged)
            }
            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(it, color = Color(0xFFE76F51), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ChooseFolder(onChoose: () -> Unit) {
    Title("Welcome to dream2gether")
    Body(
        "Pick the folder for your shared space, for example Documents/dream2gether-space. " +
            "Everything stays in that folder on this phone.",
    )
    Spacer(Modifier.height(24.dp))
    Button(onClick = onChoose) { Text("Choose folder") }
}

@Composable
private fun CreateSpace(
    s: SpaceSession.State.NeedsSpace,
    onCreate: (name: String, me: String, partner: String?) -> Unit,
    onOtherFolder: () -> Unit,
) {
    var me by remember { mutableStateOf("") }
    var partner by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    Title("New space in “${s.folderName}”")
    if (s.notEmpty) Body("This folder already has files but no space.md. The space is added next to them.")
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(me, { me = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(partner, { partner = it }, label = { Text("Partner's name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(
        name, { name = it },
        label = { Text("Space name") },
        placeholder = { Text(listOf(me, partner).filter { it.isNotBlank() }.joinToString(" & ").ifEmpty { "Noah & Kim" }) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(16.dp))
    Button(enabled = me.isNotBlank(), onClick = {
        val spaceName = name.ifBlank { listOf(me, partner).filter { it.isNotBlank() }.joinToString(" & ") }
        onCreate(spaceName, me, partner.ifBlank { null })
    }) { Text("Create space") }
    TextButton(onClick = onOtherFolder) { Text("Choose another folder") }
}

@Composable
private fun ColumnScope.SpaceHome(
    summary: SpaceSummary,
    me: String?,
    onPickMe: (String) -> Unit,
    onOtherFolder: () -> Unit,
    onSaved: () -> Unit,
    session: SpaceSession,
    onLockChanged: (Boolean) -> Unit,
) {
    val member = summary.space.members.firstOrNull { it.id == me }
    var openMoment by rememberSaveable { mutableStateOf<String?>(null) }
    var showCollections by rememberSaveable { mutableStateOf(false) }
    var showConflicts by rememberSaveable { mutableStateOf(false) }
    var showWrapped by rememberSaveable { mutableStateOf(false) }
    var showBackup by rememberSaveable { mutableStateOf(false) }
    var showSpecials by rememberSaveable { mutableStateOf(false) }
    val momentId = openMoment
    if (momentId != null) {
        MomentScreen(session, MomentId(momentId), me = member?.name ?: "Me", onBack = { openMoment = null; onSaved() })
        return
    }
    if (showWrapped) {
        WrappedScreen(session, onBack = { showWrapped = false })
        return
    }
    if (showBackup) {
        BackupScreen(session, onBack = { showBackup = false })
        return
    }
    if (showSpecials) {
        SpecialDaysScreen(session, onBack = { showSpecials = false; onSaved() })
        return
    }
    if (showConflicts) {
        ConflictsScreen(session, onBack = { showConflicts = false; onSaved() })
        return
    }
    if (showCollections) {
        CollectionsScreen(session, onOpenMoment = { openMoment = it.value }, onBack = { showCollections = false })
        return
    }
    Title(summary.space.name)
    Body("${summary.nights.size} nights · ${summary.moments} moments")
    Spacer(Modifier.height(20.dp))
    if (member == null) {
        Body("Who's holding this phone?")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.Center) {
            summary.space.members.forEach { m ->
                OutlinedButton(onClick = { onPickMe(m.id) }) { Text(m.name) }
                Spacer(Modifier.width(8.dp))
            }
        }
    } else {
        Body("Hi ${member.name} 👋")
        Spacer(Modifier.height(24.dp))
        val tonight = remember(summary.space) {
            EveningQuestion.forEvening(DateRef.eveningOf(java.time.LocalDateTime.now().toKotlinLocalDateTime()), summary.space.specials).text
        }
        var asked by rememberSaveable(tonight) { mutableStateOf(tonight) }
        RecordPanel(member.id, question = asked, onAnother = { asked = EveningQuestion.another(asked) }, onSaved = onSaved)
    }
    Spacer(Modifier.height(24.dp))
    val context = LocalContext.current
    val player = remember { NightPlayer(context) }
    var playing by remember { mutableStateOf<String?>(null) }
    var playError by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    val jobs by NightJobs.state.collectAsState()
    val changes by NightJobs.changes.collectAsState()
    LaunchedEffect(changes) { if (changes > 0) onSaved() }
    if (summary.conflicts > 0) {
        val n = summary.conflicts
        TextButton(onClick = { showConflicts = true }) {
            Text("⚠️ ${if (n == 1) "1 note was" else "$n notes were"} changed on both phones: pick which to keep", color = Color(0xFFE9C46A))
        }
    }
    var remindLater by remember { mutableStateOf(false) }
    val prefs = session.prefs
    if (!remindLater && BackupReminder.due(prefs.lastBackup, prefs.backupSnoozedUntil, summary.nights.size, today())) {
        BackupReminderCard(
            label = BackupReminder.label(prefs.lastBackup, today()),
            onBackup = { showBackup = true },
            onLater = { prefs.backupSnoozedUntil = BackupReminder.snoozeUntil(today()); remindLater = true },
            onAlreadyDid = { prefs.lastBackup = today(); remindLater = true },
        )
    }
    summary.lastNight?.let {
        LastNightCard(it)
        Spacer(Modifier.height(12.dp))
    }
    if (summary.pending > 0 && jobs.values.none { it.running }) {
        val n = summary.pending
        TextButton(onClick = { NightJobs.processAll(context, session) }) {
            Text("Process ${if (n == 1) "1 night" else "$n nights"} now · or leave it for tonight's charge", fontSize = 13.sp)
        }
    }
    NightsList(
        nights = summary.nights,
        playing = playing,
        jobs = jobs,
        onTranscribe = { night -> NightJobs.transcribe(context, session, night.id) },
        onPickMoments = { night -> NightJobs.pickMoments(context, session, night.id) },
        onOpenMoment = { id -> openMoment = id.value },
        onPlay = { night ->
            playError = null
            val uri = night.audioPath?.let(session::uriOf)
            playing = if (uri == null) null.also { playError = "Recording not found in the folder." }
            else runCatching { player.toggle(night.id.value, uri) { playing = null } }
                .getOrElse { e -> playError = "Can't play it: ${e.message}"; null }
        },
        modifier = Modifier.weight(1f).fillMaxWidth(),
    )
    playError?.let { Text(it, color = Color(0xFFE76F51)) }
    var showModels by remember { mutableStateOf(false) }
    var showNudge by remember { mutableStateOf(false) }
    var showLock by remember { mutableStateOf(false) }
    if (showModels) ModelsCard()
    if (showNudge) BedtimeCard(session)
    if (showLock) LockCard(session, onChanged = onLockChanged)
    Row(horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { showWrapped = true }) { Text("🎁 Wrapped") }
        TextButton(onClick = { showCollections = true }) { Text("📚 Collections") }
    }
    Row(horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { showBackup = true }) { Text("🔐 Backup") }
        TextButton(onClick = { showNudge = !showNudge }) { Text("⏰ Nudge") }
        TextButton(onClick = { showModels = !showModels }) { Text(if (showModels) "Hide models" else "Models") }
    }
    Row(horizontalArrangement = Arrangement.Center) {
        TextButton(onClick = { showSpecials = true }) { Text("🎉 Special days") }
        TextButton(onClick = { showLock = !showLock }) { Text("🔒 Lock") }
        TextButton(onClick = onOtherFolder) { Text("Use another folder") }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, color = Night.onBackground, textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() })

@Composable
private fun Body(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyLarge,
    color = Night.onBackground.copy(alpha = 0.75f),
    textAlign = TextAlign.Center,
)
