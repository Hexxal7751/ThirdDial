package com.thirddial.app.features.settings

import android.app.role.RoleManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.telecom.Call
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.Choice
import com.thirddial.app.data.DECLINE_TEXT
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.CallManager
import com.thirddial.app.telecom.Ringer
import com.thirddial.app.toast

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title, Modifier.padding(start = 10.dp, top = 18.dp, bottom = 6.dp),
        color = LocalDialColors.current.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
    )
    Glass(content = content)
}

@Composable
private fun Note(text: String) {
    Text(text, color = LocalDialColors.current.textSecondary, fontSize = 12.sp)
}

@Composable
private fun Toggle(title: String, key: String, default: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(Prefs.bool(key, default), { Prefs.set(key, it) })
    }
}

@Composable
private fun Pick(title: String, options: List<String>, selected: String, onPick: (String) -> Unit) {
    Text(title, Modifier.padding(top = 6.dp))
    Chips(options, selected, onPick)
}

@Composable
private fun Level(title: String, key: String, default: Int, min: Int, max: Int) {
    Text("$title: ${Prefs.int(key, default)}%")
    Slider(
        value = Prefs.int(key, default).toFloat(),
        onValueChange = { Prefs.set(key, it.toInt()) },
        valueRange = min.toFloat()..max.toFloat(),
    )
}

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    var target by rememberSaveable { mutableStateOf("ringtone") }
    val system = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) Prefs.set(target, uri.toString())
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Prefs.set(target, uri.toString())
        }
    }
    DisposableEffect(Unit) {
        onDispose { if (CallManager.primary()?.state != Call.STATE_RINGING) Ringer.stop(context) }
    }
    fun tone(key: String, choice: String, fallback: Uri, volume: Float) {
        target = key
        when (choice) {
            "Phone sounds" -> system.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_NOTIFICATION,
                )
            )
            "Audio file" -> file.launch(arrayOf("audio/*"))
            "Preview" -> Ringer.play(context, Prefs.str(key), fallback, volume, false)
            "Stop" -> Ringer.stop(context)
            else -> Prefs.set(key, "")
        }
    }
    val tones = listOf("Phone sounds", "Audio file", "Preview", "Stop", "Default")
    fun open(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure { context.toast("Not available on this phone") }
    }

    Page("Settings") {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Section("CALLING") {
                val held = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
                Text(if (held) "Third Dial is your phone app ✓" else "Third Dial is not your phone app")
                Chips(listOf("Setup & permissions", "Carrier call settings"), "") {
                    if (it == "Setup & permissions") Nav.go(Route.Setup)
                    else open(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS))
                }
                Note("Call waiting and forwarding live in carrier call settings.")
                val sim = Prefs.int("sim", -1)
                Pick("SIM for outgoing calls", listOf("Auto", "SIM 1", "SIM 2"), if (sim < 0) "Auto" else "SIM ${sim + 1}") {
                    Prefs.set("sim", it.removePrefix("SIM ").toIntOrNull()?.minus(1) ?: -1)
                }
                Toggle("Start calls on speaker", "speakerStart", false)
                Toggle("Show SIM name on call screen", "showSim")
                Toggle("Floating call card", "overlay")
            }
            Section("RINGTONE") {
                Chips(tones, "") { tone("ringtone", it, Settings.System.DEFAULT_RINGTONE_URI, 1f) }
            }
            Section("SICNORP") {
                Toggle("Enable Sicnorp", "sicnorpOn")
                Text("Sicnorp ringtone")
                Chips(tones, "") {
                    tone("sicnorpTone", it, Settings.System.DEFAULT_NOTIFICATION_URI, Prefs.int("sicnorpVolume", 80) / 100f)
                }
                Level("Ringtone volume", "sicnorpVolume", 80, 0, 100)
                Pick("Delay", listOf("5 s", "10 s", "15 s", "20 s", "30 s"), "${Prefs.int("sicnorpDelay", 10)} s") {
                    Prefs.set("sicnorpDelay", it.removeSuffix(" s").toInt())
                }
                Note("Callers can give up or be cut off by the network, often after 30 to 45 s.")
                Pick("After the delay", listOf("Ring again", "Answer", "Decline", "Stay quiet"), Prefs.str("sicnorpAfter", "Ring again")) {
                    Prefs.set("sicnorpAfter", it)
                }
                val ring = Prefs.int("sicnorpRing", 0)
                Pick("Sicnorp ring duration", listOf("Until it ends", "5 s", "10 s", "20 s"), if (ring == 0) "Until it ends" else "$ring s") {
                    Prefs.set("sicnorpRing", it.removeSuffix(" s").toIntOrNull() ?: 0)
                }
                Pick("Countdown style", listOf("Orbit", "Pulse", "Minimal"), Prefs.str("sicnorpVisual", "Orbit")) {
                    Prefs.set("sicnorpVisual", it)
                }
                Toggle("Vibrate on Sicnorp ring", "sicnorpHaptics")
            }
            Section("THE OTHER CHOICES") {
                Note("Decline rejects this call. AC and Cline do what you map below. None of them block; blocking is separate.")
                Choice.entries.filter { it != Choice.SICNORP }.forEach { choice ->
                    Pick(choice.label, choice.allowed.map { it.label }, Prefs.action(choice).label) { label ->
                        Prefs.set("map_${choice.name}", choice.allowed.first { it.label == label }.name)
                    }
                }
                Input(Prefs.str("declineText", DECLINE_TEXT), "Decline message") { Prefs.set("declineText", it) }
            }
            Section("APPEARANCE") {
                Pick("Theme", listOf("System", "Light", "Dark"), Prefs.str("theme", "System")) { Prefs.set("theme", it) }
                val accentNames = listOf("Green", "Blue", "Violet", "Amber")
                Pick("Accent", accentNames, accentNames[Prefs.int("accent", 0).coerceIn(0, 3)]) {
                    Prefs.set("accent", accentNames.indexOf(it))
                }
                Level("Gradient", "gradient", 60, 0, 100)
                Level("Animation", "motion", 100, 0, 100)
                Level("Text size", "textScale", 100, 85, 130)
                Toggle("Glass surfaces", "glass")
                Toggle("Haptic feedback", "haptics")
            }
            Section("NOTIFICATIONS") {
                Toggle("Ongoing calls", "notifyOngoing")
                Toggle("Missed calls", "notifyMissed")
                Toggle("Sicnorp", "notifySicnorp")
                Toggle("Messages", "notifySms")
                Chips(listOf("Incoming-call notification settings"), "") {
                    open(
                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, "incoming")
                    )
                }
            }
            Section("PRIVACY & ABOUT") {
                Note("Third Dial has no internet permission. Contacts, calls and messages stay on your phone and carrier.")
                Chips(listOf("Blocked numbers", "Messages", "Clear Third Option history"), "") {
                    when (it) {
                        "Blocked numbers" -> Nav.go(Route.Blocked)
                        "Messages" -> Nav.go(Route.Messages)
                        else -> {
                            Prefs.set("choices", "[]")
                            context.toast("History cleared")
                        }
                    }
                }
                Note("Third Dial: two options simply aren't enough.")
            }
        }
    }
}