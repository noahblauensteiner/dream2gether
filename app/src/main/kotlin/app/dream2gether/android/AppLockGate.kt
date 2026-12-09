package app.dream2gether.android

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Soft = Color(0xFFD9D6E8)
private val Card = Color(0xFF1D2140)
private val Warn = Color(0xFFE76F51)

/**
 * The optional app lock (B-503): the system's own fingerprint / face / PIN prompt. Nothing about
 * your fingerprint ever reaches the app; it only hears "yes" or "no".
 */
object Unlock {
    /** Only with a screen lock set: otherwise there's nothing to unlock with. */
    fun available(context: Context): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    fun prompt(activity: Activity, title: String, onOk: () -> Unit, onNo: (String) -> Unit) {
        val builder = BiometricPrompt.Builder(activity).setTitle(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        builder.build().authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onNo(errString.toString())
            },
        )
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Shown instead of the app while it's locked; asks once by itself, then on the button. */
@Composable
fun LockGate(onUnlocked: () -> Unit) {
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    fun ask() {
        val activity = context.findActivity() ?: return
        problem = null
        Unlock.prompt(activity, "Unlock dream2gether", onOk = onUnlocked, onNo = { problem = it })
    }
    LaunchedEffect(Unit) { ask() }
    LockedView(problem = problem, onUnlock = ::ask)
}

@Composable
fun LockedView(problem: String?, onUnlock: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0E1020)).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🔒", fontSize = 56.sp)
        Spacer(Modifier.height(12.dp))
        Text("dream2gether is locked", color = Soft, fontSize = 20.sp)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onUnlock) { Text("Unlock") }
        problem?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Warn, textAlign = TextAlign.Center)
        }
    }
}

/** 🔒 App lock switch on Home. Switching on asks to unlock once, so you know it works. */
@Composable
fun LockCard(session: SpaceSession, onChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(session.prefs.lockOn) }
    var note by remember { mutableStateOf<String?>(null) }
    LockCardView(on, note, onToggle = { want ->
        note = null
        if (!want) {
            on = false; session.prefs.lockOn = false; onChanged(false)
        } else if (!Unlock.available(context)) {
            note = "Set a screen lock (PIN, pattern or fingerprint) on the phone first."
        } else {
            val activity = context.findActivity()
            if (activity == null) note = "Can't ask to unlock here." else Unlock.prompt(
                activity, "Lock dream2gether",
                onOk = { on = true; session.prefs.lockOn = true; onChanged(true) },
                onNo = { note = it },
            )
        }
    })
}

@Composable
fun LockCardView(on: Boolean, note: String?, onToggle: (Boolean) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).background(Card, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("🔒 App lock", color = Soft, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = onToggle)
        }
        Text(
            if (on) "Asks for your fingerprint, face or PIN when the app opens, and after 30 seconds away."
            else "Off. Anyone holding the unlocked phone can open the app.",
            color = Soft.copy(alpha = 0.6f), fontSize = 12.sp,
        )
        note?.let { Text(it, color = Warn, fontSize = 12.sp) }
    }
}
