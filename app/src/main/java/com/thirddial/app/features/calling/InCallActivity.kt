package com.thirddial.app.features.calling

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.MainActivity
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.*
import com.thirddial.app.data.*
import com.thirddial.app.features.keypad.DialKey
import com.thirddial.app.telecom.CallManager
import com.thirddial.app.telecom.Phone
import com.thirddial.app.telecom.Recorder
import com.thirddial.app.telecom.TimeMachine
import com.thirddial.app.telecom.minutesLabel
import com.thirddial.app.toast
import kotlinx.coroutines.delay

private val soft = Color(0xFFBDB9BE)
private val shade = Color(0x40000000)

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        setContent {
            ThirdDialTheme(forceDark = true) {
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
    CallManager.rev
    val call = CallManager.primary()
    var lastNumber by remember { mutableStateOf("") }
    if (call == null) {
        Ended(lastNumber, onDone)
        return
    }
    val number = CallManager.number(call)
    SideEffect { lastNumber = number }
    val person = load<Contact?>(null, number) { ContactsRepo.lookup(it, number) }
    val name = person?.name ?: number.ifEmpty { "Private number" }
    val state = call.state
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }
    val near = state == Call.STATE_ACTIVE && CallManager.audio?.route == CallAudioState.ROUTE_EARPIECE
    DisposableEffect(near) {
        val lock = context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "thirddial:near")
        if (near) lock.acquire(60 * 60 * 1000L)
        onDispose { if (lock.isHeld) lock.release() }
    }
    val hd = if (call.details.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO)) " · HD" else ""
    val sim = if (Prefs.bool("showSim")) {
        Phone.simLabel(context, call.details.accountHandle).ifEmpty { "SIM" } + hd
    } else {
        "Call$hd"
    }

    Aurora {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = maxHeight).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                when (state) {
                    Call.STATE_RINGING -> Incoming(call, name, number, person?.photo, sim)
                    Call.STATE_SELECT_PHONE_ACCOUNT -> {
                        Text("Choose a SIM", fontSize = 24.sp)
                        Phone.sims(context).forEachIndexed { i, handle ->
                            PrimaryButton(Phone.simLabel(context, handle).ifEmpty { "SIM ${i + 1}" }) {
                                call.phoneAccountSelected(handle, false)
                            }
                        }
                    }
                    else -> Ongoing(call, state, name, number, sim, now)
                }
            }
        }
    }
}

@Composable
private fun Aurora(content: @Composable () -> Unit) {
    val moving = Prefs.int("motion", 100) > 0
    val loop = rememberInfiniteTransition(label = "aurora")
    val drift by loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
    )
    Box(
        Modifier.fillMaxSize().drawBehind {
            val t = if (moving) drift else 0.5f
            drawRect(Brush.verticalGradient(listOf(Color(0xFF141824), Color(0xFF28202B), Color(0xFF382E29))))
            fun glow(color: Color, x: Float, y: Float) {
                val center = Offset(size.width * x, size.height * y)
                drawRect(Brush.radialGradient(listOf(color, Color.Transparent), center, size.width * 0.9f))
            }
            glow(Color(0x66583050), 0.6f + 0.4f * t, 0.36f)
            glow(Color(0x663A4C86), 0.05f + 0.25f * t, 0.62f)
            glow(Color(0x55A06A3C), 1f - 0.3f * t, 0.6f - 0.14f * t)
        }
    ) { content() }
}

@Composable
private fun Pill(text: String) {
    Text(text, Modifier.background(shade, CircleShape).padding(horizontal = 14.dp, vertical = 7.dp), color = soft, fontSize = 12.sp)
}

@Composable
private fun TextPill(label: String, icon: ImageVector, fill: Color = shade, onClick: () -> Unit) {
    Row(
        Modifier.pressable(onClick).background(fill, CircleShape).padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Orb(
    label: String,
    icon: ImageVector,
    color: Color,
    size: Dp,
    tint: Color = Color.White,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.pressable(onClick, onLongClick).size(size).background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(size * 0.44f), tint = tint) }
        Text(label, Modifier.padding(top = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Incoming(call: Call, name: String, number: String, photo: String?, sim: String) {
    var replies by remember { mutableStateOf(false) }
    var durations by remember { mutableStateOf(false) }
    val silenced = CallManager.silenced
    val trip = TimeMachine.pendingFor(number)
    val loop = rememberInfiniteTransition(label = "wiggle")
    val wiggle by loop.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes { durationMillis = 2800; 0f at 2200; -14f at 2320; 12f at 2440; -8f at 2560; 5f at 2680 }),
        label = "angle",
    )

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Pill("Incoming · $sim")
        Box(Modifier.padding(top = 20.dp).size(160.dp), contentAlignment = Alignment.Center) {
            PulseRing(Color(0x66FFFFFF), 108.dp)
            PulseRing(Color(0x66FFFFFF), 108.dp, 850)
            Drop(0) { Avatar(name, photo, 108.dp) }
        }
        Text(name, fontFamily = Headline, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 42.sp, textAlign = TextAlign.Center)
        if (name != number) Text(number, color = soft, fontSize = 17.sp)
        Text(
            when {
                trip != null -> "They already have a call in transit to the future."
                silenced -> "This call is experiencing a third state."
                else -> "Accept? Decline? Or something else entirely?"
            },
            Modifier.padding(top = 10.dp), color = soft, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (silenced) TextPill("Undo: ring again", Glyphs.speaker) { CallManager.unsilence() }
        else TextPill("Reply with text", Glyphs.chat) { replies = true }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(Color(0x66131315), RoundedCornerShape(32.dp)).padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            Drop(1) { Orb("Ac", Glyphs.bolt, AcIndigo, 62.dp) { CallManager.choose(Choice.AC) } }
            Drop(2) {
                Box(Modifier.graphicsLayer { rotationZ = wiggle }) {
                    Orb("Sicnorp", Art.hourglass, SicnorpAmber, 76.dp, OnSicnorp, onLongClick = { durations = true }) {
                        CallManager.choose(Choice.SICNORP)
                    }
                }
            }
            Drop(3) { Orb("Cline", Art.ghost, ClineTeal, 62.dp) { CallManager.choose(Choice.CLINE) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Drop(4) { Orb("Decline", Glyphs.callEnd, DeclineRed, 78.dp) { CallManager.choose(Choice.DECLINE) } }
            Drop(5) { Orb("Accept", Icons.Filled.Call, AcceptGreen, 78.dp) { CallManager.choose(Choice.ACCEPT) } }
        }
    }

    if (replies) {
        val texts = listOf(
            Prefs.str("declineText", DECLINE_TEXT), "Calling you back soon.",
            "I'm currently in a third state.",
        )
        AlertDialog(
            onDismissRequest = { replies = false },
            confirmButton = {},
            title = { Text("Decline with a text") },
            text = {
                Column {
                    texts.forEach { reply ->
                        TextButton({ replies = false; CallManager.silence(); call.reject(true, reply) }) { Text(reply) }
                    }
                }
            },
        )
    }
    if (durations) {
        AlertDialog(
            onDismissRequest = { durations = false },
            confirmButton = {},
            title = { Text("How far into the future?") },
            text = {
                Column {
                    listOf(1, 5, 15, 30, 60).forEach { minutes ->
                        TextButton({ durations = false; CallManager.sendToFuture(minutes) }) { Text(minutesLabel(minutes)) }
                    }
                }
            },
        )
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val fill by animateColorAsState(if (on) Color(0xFFF3F0F2) else shade, label = "fill")
    val corner by animateDpAsState(if (on) 35.dp else 26.dp, spring(dampingRatio = 0.4f), label = "corner")
    Column(
        Modifier.width(96.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.pressable({ if (enabled) onClick() }).size(70.dp)
                .background(fill, RoundedCornerShape(corner.coerceIn(0.dp, 35.dp))),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, Modifier.size(28.dp), tint = if (on) Color(0xFF0E0E10) else Color.White) }
        Text(label, Modifier.padding(top = 8.dp), fontSize = 13.sp)
    }
}

@Composable
private fun Ongoing(call: Call, state: Int, name: String, number: String, sim: String, now: Long) {
    val context = LocalContext.current
    CallManager.rev
    var pad by remember { mutableStateOf(false) }
    var routes by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }
    val audio = CallManager.audio
    val muted = audio?.isMuted == true
    val route = audio?.route
    val holding = state == Call.STATE_HOLDING
    val live = state == Call.STATE_ACTIVE || holding
    val recording = Recorder.startedAt > 0

    fun record() {
        // The speaker is the only way the microphone can hear the other side.
        CallManager.route(CallAudioState.ROUTE_SPEAKER)
        Recorder.start(context, name)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Pill(
            when (state) {
                Call.STATE_ACTIVE -> DateUtils.formatElapsedTime((now - call.details.connectTimeMillis).coerceAtLeast(0) / 1000)
                Call.STATE_HOLDING -> "On hold"
                Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
                else -> "Ending…"
            }
        )
        Text(
            name, Modifier.padding(top = 22.dp), fontFamily = Headline, fontWeight = FontWeight.Bold,
            fontSize = 36.sp, lineHeight = 44.sp, textAlign = TextAlign.Center,
        )
        if (name != number) Text(number, color = soft, fontSize = 16.sp)
        Text(sim, color = soft, fontSize = 12.sp)
        if (Recorder.problem.isNotEmpty()) {
            Text(Recorder.problem, Modifier.padding(top = 10.dp), color = SicnorpAmber, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        CallManager.held()?.let { other ->
            Chips(listOf("Swap to ${CallManager.number(other)} (on hold)"), "") { other.unhold() }
        }
    }

    AnimatedContent(pad, label = "pad") { showPad ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showPad) {
                "123456789*0#".chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { digit ->
                            DialKey(digit.toString(), "", Modifier.weight(1f).height(64.dp), {
                                call.playDtmfTone(digit)
                                Handler(Looper.getMainLooper()).postDelayed({ call.stopDtmfTone() }, 150)
                            })
                        }
                    }
                }
                Chips(listOf("Hide keypad"), "") { pad = false }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextPill("Send a text", Glyphs.chat) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
                        }.onFailure { context.toast("No SMS app found") }
                    }
                    TextPill(
                        if (recording) "● " + DateUtils.formatElapsedTime((now - Recorder.startedAt).coerceAtLeast(0) / 1000)
                        else "Record",
                        Glyphs.voicemail,
                        if (recording) EndRed else shade,
                    ) {
                        when {
                            recording -> Recorder.stop(context)
                            !live -> context.toast("Wait until the call connects")
                            Prefs.bool("recordConsent", false) -> record()
                            else -> consent = true
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Tile("Add call", Icons.Filled.Add, enabled = live) {
                        Nav.tab(Route.Keypad)
                        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    Tile(if (muted) "Unmute" else "Mute", Glyphs.micOff, on = muted, enabled = live) { CallManager.toggleMute() }
                    Tile("Bluetooth", Glyphs.bluetooth, on = route == CallAudioState.ROUTE_BLUETOOTH) { routes = true }
                }
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Tile("Speaker", Glyphs.speaker, on = route == CallAudioState.ROUTE_SPEAKER) { CallManager.toggleSpeaker() }
                    Tile("Keypad", Glyphs.dialpad) { pad = true }
                    Box {
                        Tile("More", Icons.Filled.MoreVert, on = holding) { more = true }
                        DropdownMenu(more, { more = false }) {
                            if (call.details.can(Call.Details.CAPABILITY_HOLD)) {
                                DropdownMenuItem(
                                    text = { Text(if (holding) "Resume call" else "Hold call") },
                                    onClick = { more = false; CallManager.toggleHold(call) },
                                )
                            }
                            if (CallManager.canMerge(call)) {
                                DropdownMenuItem(text = { Text("Merge calls") }, onClick = { more = false; CallManager.merge(call) })
                            }
                            DropdownMenuItem(text = { Text("Audio output") }, onClick = { more = false; routes = true })
                        }
                    }
                }
            }
        }
    }

    Box(Modifier.padding(bottom = 8.dp)) {
        RoundButton("End", EndRed, Glyphs.callEnd, 74.dp, caption = false) { CallManager.end(call) }
    }

    if (consent) {
        AlertDialog(
            onDismissRequest = { consent = false },
            title = { Text("Tell everyone first") },
            text = { Text("Let everyone on the call know you're recording. In some places it's illegal not to.") },
            confirmButton = {
                TextButton({ consent = false; Prefs.set("recordConsent", true); record() }) { Text("I'll tell them") }
            },
            dismissButton = { TextButton({ consent = false }) { Text("Cancel") } },
        )
    }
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
                    ).filter { (audio.supportedRouteMask and it.first) != 0 }.forEach { (id, label) ->
                        TextButton({ CallManager.route(id); routes = false }) { Text(label) }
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

@Composable
private fun Ended(number: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    val person = load<Contact?>(null, number) { ContactsRepo.lookup(it, number) }
    val trip = TimeMachine.pendingFor(number).takeIf { number.isNotEmpty() }
    LaunchedEffect(number) {
        delay(if (number.isEmpty()) 800 else 6000)
        onDone()
    }
    fun openApp(route: Route) {
        Nav.go(route)
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        onDone()
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0E0E10)).safeDrawingPadding().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            if (trip != null) "Launched into the future" else "Call ended",
            color = if (trip != null) SicnorpAmber else EndRed, fontSize = 17.sp,
        )
        Text(
            person?.name ?: number, Modifier.padding(top = 32.dp), fontFamily = Headline,
            fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp, textAlign = TextAlign.Center,
        )
        if (trip != null) {
            Box(Modifier.padding(top = 40.dp).size(150.dp), contentAlignment = Alignment.Center) {
                PulseRing(SicnorpAmber, 100.dp)
                PulseRing(SicnorpAmber, 100.dp, 850)
                Drop(0) { Icon(Art.hourglass, null, Modifier.size(64.dp), tint = SicnorpAmber) }
            }
            Text(
                "It comes back in ${DateUtils.formatElapsedTime(((trip.due - System.currentTimeMillis()) / 1000).coerceAtLeast(0))}",
                color = soft,
            )
        }
        Spacer(Modifier.weight(1f))
        if (number.isNotEmpty() && trip == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Drop(0) {
                    RoundButton("Block", colors.card, Glyphs.block, 56.dp) {
                        Blocked.add(context, number, person?.name.orEmpty())
                        context.toast("Blocked properly, not Cline.")
                        onDone()
                    }
                }
                Drop(1) {
                    RoundButton(if (person == null) "Add to contacts" else "View contact", colors.card, Glyphs.addPerson, 56.dp) {
                        openApp(if (person == null) Route.Edit(number = number) else Route.Person(person.id))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Drop(2) {
                    RoundButton("Call", CallGreen, Icons.Filled.Call, 72.dp, caption = false) { Phone.call(context, number) }
                }
                Drop(3) {
                    RoundButton("Message", MessageBlue, Glyphs.chat, 72.dp, caption = false) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
                        }
                        onDone()
                    }
                }
            }
        }
        Text("Close", Modifier.padding(top = 32.dp).pressable(onDone).padding(16.dp), color = colors.textSecondary)
    }
}