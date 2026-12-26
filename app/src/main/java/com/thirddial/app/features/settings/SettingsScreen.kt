package com.thirddial.app.features.settings

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.telecom.Call
import android.telecom.TelecomManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.*
import com.thirddial.app.data.Choice
import com.thirddial.app.data.DECLINE_TEXT
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.CallManager
import com.thirddial.app.telecom.Ringer
import com.thirddial.app.telecom.SICNORP_TEXT
import com.thirddial.app.telecom.TimeMachine
import com.thirddial.app.telecom.minutesLabel
import com.thirddial.app.toast

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(vertical = 4.dp), color = LocalDialColors.current.textSecondary, fontSize = 12.sp)
}

@Composable
private fun Pick(title: String, options: List<String>, selected: String, onPick: (String) -> Unit) {
    Text(title, Modifier.padding(top = 8.dp))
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
private fun tonePicker(key: String): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) Prefs.set(key, uri.toString())
    }
    return {
        launcher.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(
                RingtoneManager.EXTRA_RINGTONE_TYPE,
                RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_NOTIFICATION,
            )
        )
    }
}

@Composable
fun SettingsScreen() {
    var section by rememberSaveable { mutableStateOf("") }
    BackHandler(section.isNotEmpty()) { section = "" }
    AnimatedContent(
        section,
        transitionSpec = {
            val side = if (targetState.isEmpty()) -1 else 1
            (slideInHorizontally { side * it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -side * it / 4 } + fadeOut())
        },
        label = "section",
    ) { current ->
        if (current.isEmpty()) {
            Menu { section = it }
        } else {
            Page(current, onBack = { section = "" }) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Glass {
                        when (current) {
                            "Calling" -> Calling()
                            "Sicnorp" -> Sicnorp()
                            "Call buttons" -> Buttons()
                            "Ringtone" -> Ringtone()
                            "Appearance" -> Appearance()
                            "Notifications" -> Alerts()
                            else -> About()
                        }
                    }
                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

@Composable
private fun Menu(open: (String) -> Unit) {
    Page("Settings") {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Glass {
                SettingRow(Icons.Filled.Call, CallGreen, "Calling", "SIM, speaker, floating card") { open("Calling") }
                SettingRow(Art.hourglass, SicnorpAmber, "Sicnorp", "Send calls to the future") { open("Sicnorp") }
                SettingRow(Art.ghost, ClineTeal, "Call buttons", "What Accept, Ac and Cline do") { open("Call buttons") }
                SettingRow(Icons.Filled.Notifications, AcIndigo, "Ringtone", "Choose how calls sound") { open("Ringtone") }
            }
            Glass {
                SettingRow(Glyphs.voicemail, EndRed, "Recordings", "Listen, share, delete") { Nav.go(Route.Recordings) }
                SettingRow(Glyphs.block, Color(0xFF6B7079), "Blocked numbers", "Real blocking, unlike Cline") { Nav.go(Route.Blocked) }
            }
            Glass {
                SettingRow(Art.palette, Color(0xFF7B5CFF), "Appearance", "Theme, accent, motion") { open("Appearance") }
                SettingRow(Icons.Filled.Info, MessageBlue, "Notifications", "Ongoing, missed, Sicnorp") { open("Notifications") }
                SettingRow(Icons.Filled.Lock, Color(0xFF2E8B57), "Privacy & about", "What stays on your phone") { open("Privacy & about") }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Calling() {
    val context = LocalContext.current
    val sim = Prefs.int("sim", -1)
    Pick("SIM for outgoing calls", listOf("Auto", "SIM 1", "SIM 2"), if (sim < 0) "Auto" else "SIM ${sim + 1}") {
        Prefs.set("sim", it.removePrefix("SIM ").toIntOrNull()?.minus(1) ?: -1)
    }
    SwitchRow("Start calls on speaker", "speakerStart", false)
    SwitchRow("Show SIM name on calls", "showSim")
    SwitchRow("Floating call card", "overlay")
    Chips(listOf("Carrier settings", "Setup & permissions"), "") {
        if (it == "Setup & permissions") Nav.go(Route.Setup)
        else runCatching { context.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }
            .onFailure { context.toast("Not available on this phone") }
    }
}

@Composable
private fun Sicnorp() {
    val pickTone = tonePicker("sicnorpTone")
    SwitchRow("Enable Sicnorp", "sicnorpOn")
    val minutes = Prefs.int("sicnorpMinutes", 5)
    val options = listOf(1, 5, 15, 30, 60)
    Pick("Travel time", options.map { minutesLabel(it) }, minutesLabel(minutes)) { label ->
        Prefs.set("sicnorpMinutes", options.first { minutesLabel(it) == label })
    }
    Input(Prefs.str("sicnorpText", SICNORP_TEXT), "Text to the caller") { Prefs.set("sicnorpText", it) }
    Note("They receive: ${TimeMachine.message(minutes)}")
    Note("Sent by your messaging app, at normal SMS rates. {time} becomes the travel time.")
    Chips(listOf("Future ringtone", "Default tone"), "") {
        if (it == "Default tone") Prefs.set("sicnorpTone", "") else pickTone()
    }
    SwitchRow("Vibrate on arrival", "sicnorpHaptics")
    SwitchRow("Auto call back", "sicnorpAuto", false, "After 10 s on the full-screen future call")
}

@Composable
private fun Buttons() {
    Note("Cline and Ac never block anyone. Blocking is separate.")
    Choice.entries.filter { it != Choice.SICNORP }.forEach { choice ->
        Pick(choice.label, choice.allowed.map { it.label }, Prefs.action(choice).label) { label ->
            Prefs.set("map_${choice.name}", choice.allowed.first { it.label == label }.name)
        }
    }
    Input(Prefs.str("declineText", DECLINE_TEXT), "Decline message") { Prefs.set("declineText", it) }
}

@Composable
private fun Ringtone() {
    val context = LocalContext.current
    val pick = tonePicker("ringtone")
    DisposableEffect(Unit) {
        onDispose { if (CallManager.primary()?.state != Call.STATE_RINGING) Ringer.stop(context) }
    }
    PrimaryButton("Choose ringtone", onClick = pick)
    Chips(listOf("Preview", "Stop", "Use default"), "") {
        when (it) {
            "Preview" -> Ringer.play(context, Prefs.str("ringtone"), Settings.System.DEFAULT_RINGTONE_URI, false)
            "Stop" -> Ringer.stop(context)
            else -> Prefs.set("ringtone", "")
        }
    }
}

@Composable
private fun Appearance() {
    Pick("Theme", listOf("System", "Light", "Dark"), Prefs.str("theme", "System")) { Prefs.set("theme", it) }
    Text("Accent", Modifier.padding(top = 8.dp))
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(Color(0xFF61DE86), Color(0xFFADC6FF), Color(0xFFB9A6FF), Color(0xFFFFB95F)).forEachIndexed { i, color ->
            val chosen = Prefs.int("accent", 0) == i
            Box(
                Modifier.pressable({ Prefs.set("accent", i) }).size(44.dp)
                    .border(3.dp, if (chosen) LocalDialColors.current.textPrimary else Color.Transparent, CircleShape)
                    .padding(6.dp).background(color, CircleShape)
            )
        }
    }
    Level("Gradient", "gradient", 60, 0, 100)
    Level("Animation", "motion", 100, 0, 100)
    Level("Text size", "textScale", 100, 85, 130)
    SwitchRow("Glass surfaces", "glass")
    SwitchRow("Haptic feedback", "haptics")
}

@Composable
private fun Alerts() {
    val context = LocalContext.current
    SwitchRow("Ongoing calls", "notifyOngoing")
    SwitchRow("Missed calls", "notifyMissed")
    Chips(listOf("Incoming-call channel settings"), "") {
        context.startActivity(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, "incoming")
        )
    }
}

@Composable
private fun About() {
    val context = LocalContext.current
    Note("Third Dial has no internet permission. Contacts and calls stay on this phone and your carrier.")
    Note("Recordings are saved in your Recordings/Third Dial folder.")
    Chips(listOf("Clear Third Option history"), "") {
        Prefs.set("choices", "[]")
        context.toast("History cleared")
    }
    Note("Third Dial: because two options aren't enough.")
}