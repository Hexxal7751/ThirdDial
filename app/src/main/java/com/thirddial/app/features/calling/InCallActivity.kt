package com.thirddial.app.features.calling

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.MainActivity
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.SystemBars
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.core.theme.ThirdDialTheme
import com.thirddial.app.data.Choice
import com.thirddial.app.data.Contact
import com.thirddial.app.data.ContactsRepo
import com.thirddial.app.data.Prefs
import com.thirddial.app.features.keypad.DialKey
import com.thirddial.app.telecom.CallManager
import com.thirddial.app.telecom.Phone
import kotlinx.coroutines.delay

private val red = Color(0xFFE04848)
private val violet = Color(0xFF7B5CFF)
private val grey = Color(0xFF6B7079)

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        setContent {
            ThirdDialTheme {
                SystemBars(this@InCallActivity)
                CallScreen { finish() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        CallManager.uiVisible = true
        CallManager.refresh()
    }

    override fun onStop() {
        super.onStop()
        CallManager.uiVisible = false
        CallManager.refresh()
    }
}

@Composable
private fun CallScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    val rev = CallManager.rev
    val call = CallManager.primary()
    if (call == null) {
        LaunchedEffect(Unit) {
            delay(700)
            onDone()
        }
        Page { Empty("Call ended.") }
        return
    }
    var pad by remember { mutableStateOf(false) }
    val number = CallManager.number(call)
    val person = load<Contact?>(null, number) { ContactsRepo.lookup(it, number) }
    val name = person?.name ?: number.ifEmpty { "Private number" }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }
    val near = call.state == Call.STATE_ACTIVE && CallManager.audio?.route == CallAudioState.ROUTE_EARPIECE
    DisposableEffect(near) {
        val lock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "thirddial:near")
        if (near) lock.acquire(60 * 60 * 1000L)
        onDispose { if (lock.isHeld) lock.release() }
    }

    // A Call object changes in place, so rebuild the screen when the manager reports a change.
    key(rev) {
        Page {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(30.dp))
                Box(contentAlignment = Alignment.Center) {
                    if (Prefs.bool("glass")) {
                        Box(
                            Modifier.size(140.dp).blur(48.dp, BlurredEdgeTreatment.Unbounded)
                                .background(colors.accent.copy(alpha = 0.4f), CircleShape)
                        )
                    }
                    Avatar(name, person?.photo, 116.dp)
                }
                Spacer(Modifier.height(14.dp))
                Text(name, fontSize = 30.sp, lineHeight = 36.sp, textAlign = TextAlign.Center)
                if (person != null) Text(number, color = colors.textSecondary)
                if (Prefs.bool("showSim")) {
                    Text(Phone.simLabel(context, call.details.accountHandle), color = colors.textSecondary, fontSize = 12.sp)
                }
                when (call.state) {
                    Call.STATE_RINGING -> Incoming()
                    Call.STATE_SELECT_PHONE_ACCOUNT -> {
                        Text("Choose a SIM")
                        Phone.sims(context).forEachIndexed { i, handle ->
                            Chips(listOf(Phone.simLabel(context, handle).ifEmpty { "SIM ${i + 1}" }), "") {
                                call.phoneAccountSelected(handle, false)
                            }
                        }
                    }
                    else -> Ongoing(call, now, pad) { pad = !pad }
                }
            }
        }
    }
}

@Composable
private fun Incoming() {
    val colors = LocalDialColors.current
    val left = CallManager.sicnorpLeft
    val silenced = CallManager.silenced
    Text(
        when {
            left > 0 -> "Sicnorp has entered the conversation."
            silenced -> "This call is experiencing a third state."
            else -> "A call has entered the pleccative zone."
        },
        color = colors.textSecondary, textAlign = TextAlign.Center,
    )
    Box(Modifier.height(124.dp), contentAlignment = Alignment.Center) {
        if (left > 0) SicnorpClock(left)
        else if (silenced) Chips(listOf("Undo: ring again"), "") { CallManager.unsilence() }
        else Text("Accept? Decline? Or something else entirely?", color = colors.textSecondary, fontSize = 13.sp)
    }
    Row(
        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton("AC", Color(0xFFC98400)) { CallManager.choose(Choice.AC) }
        RoundButton("SICNORP", violet, size = 96.dp) { CallManager.choose(Choice.SICNORP) }
        RoundButton("CLINE", Color(0xFF00849A)) { CallManager.choose(Choice.CLINE) }
    }
    Spacer(Modifier.height(28.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RoundButton("DECLINE", red, size = 82.dp) { CallManager.choose(Choice.DECLINE) }
        RoundButton("ACCEPT", colors.callEnd, size = 82.dp) { CallManager.choose(Choice.ACCEPT) }
    }
}

@Composable
private fun SicnorpClock(left: Int) {
    val style = Prefs.str("sicnorpVisual", "Orbit")
    val total = Prefs.int("sicnorpDelay", 10).coerceAtLeast(1)
    val moving = Prefs.int("motion", 100) > 0
    val transition = rememberInfiniteTransition(label = "sicnorp")
    val angle by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "angle",
    )
    Box(Modifier.size(108.dp), contentAlignment = Alignment.Center) {
        if (style != "Minimal") {
            Canvas(Modifier.fillMaxSize()) {
                val turn = if (moving) angle else 0f
                val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                if (style == "Pulse") {
                    val grow = turn / 360f
                    drawCircle(violet.copy(alpha = 0.35f - 0.2f * grow), radius = size.minDimension / 2 * (0.7f + 0.3f * grow))
                } else {
                    drawArc(violet, -90f, 360f * left / total, false, style = line)
                    drawArc(violet.copy(alpha = 0.35f), turn, 50f, false, style = line)
                }
            }
        }
        Text("$left", fontSize = 34.sp)
    }
}

@Composable
private fun Ongoing(call: Call, now: Long, pad: Boolean, togglePad: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var routes by remember { mutableStateOf(false) }
    val audio = CallManager.audio
    val muted = audio?.isMuted == true
    val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
    val holding = call.state == Call.STATE_HOLDING

    Text(
        when (call.state) {
            Call.STATE_ACTIVE -> DateUtils.formatElapsedTime((now - call.details.connectTimeMillis).coerceAtLeast(0) / 1000)
            Call.STATE_HOLDING -> "On hold, in a state of uncertainty"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
            else -> "Ending…"
        },
        fontSize = 18.sp,
    )
    CallManager.held()?.let { other ->
        Chips(listOf("Swap to ${CallManager.number(other)} (on hold)"), "") { other.unhold() }
    }
    Spacer(Modifier.height(24.dp))
    if (pad) {
        "123456789*0#".chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(3.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { digit ->
                    DialKey(digit.toString(), "", 62.dp, onClick = {
                        call.playDtmfTone(digit)
                        Handler(Looper.getMainLooper()).postDelayed({ call.stopDtmfTone() }, 150)
                    })
                }
            }
        }
        Chips(listOf("Hide keypad"), "") { togglePad() }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundButton(if (muted) "Unmute" else "Mute", if (muted) colors.accent else grey, if (muted) Glyphs.micOff else Glyphs.mic) {
                CallManager.toggleMute()
            }
            RoundButton("Keypad", grey, Glyphs.dialpad) { togglePad() }
            RoundButton("Speaker", if (speaker) colors.accent else grey, Glyphs.speaker) { CallManager.toggleSpeaker() }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundButton("Audio", grey, Glyphs.bluetooth) { routes = true }
            if (call.details.can(Call.Details.CAPABILITY_HOLD)) {
                RoundButton(if (holding) "Resume" else "Hold", if (holding) colors.accent else grey, Glyphs.pause) {
                    CallManager.toggleHold(call)
                }
            }
            RoundButton("Add call", grey, Icons.Filled.Add) {
                Nav.tab(Route.Keypad)
                context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (CallManager.canMerge(call)) {
                RoundButton("Merge", grey, Glyphs.merge) { CallManager.merge(call) }
            }
        }
    }
    Spacer(Modifier.height(28.dp))
    RoundButton("End", red, Glyphs.callEnd, 76.dp) { CallManager.end(call) }

    if (routes && audio != null) {
        AlertDialog(
            onDismissRequest = { routes = false },
            confirmButton = {},
            title = { Text("Audio output") },
            text = {
                Column {
                    listOf(
                        CallAudioState.ROUTE_EARPIECE to "Phone",
                        CallAudioState.ROUTE_SPEAKER to "Speaker",
                        CallAudioState.ROUTE_WIRED_HEADSET to "Wired headset",
                    ).filter { (audio.supportedRouteMask and it.first) != 0 }.forEach { (route, label) ->
                        TextButton({ CallManager.route(route); routes = false }) { Text(label) }
                    }
                    audio.supportedBluetoothDevices.forEach { device ->
                        TextButton({ CallManager.service?.requestBluetoothAudio(device); routes = false }) {
                            Text(runCatching { device.name }.getOrNull() ?: "Bluetooth device")
                        }
                    }
                }
            },
        )
    }
}