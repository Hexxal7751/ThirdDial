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
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.thirddial.app.toast
import kotlinx.coroutines.delay

private val soft = Color(0xFFBDB9BE)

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
                            Chips(listOf(Phone.simLabel(context, handle).ifEmpty { "SIM ${i + 1}" }), "") {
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
    Text(text, Modifier.background(Color(0x40000000), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), color = soft, fontSize = 12.sp)
}

@Composable
private fun TextPill(label: String, onClick: () -> Unit) {
    Row(
        Modifier.pressable(onClick).background(Color(0x40000000), CircleShape).padding(horizontal = 30.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Glyphs.chat, null, Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 14.dp), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Incoming(call: Call, name: String, number: String, photo: String?, sim: String) {
    var picked by remember { mutableStateOf<String?>(null) }
    var replies by remember { mutableStateOf(false) }
    val left = CallManager.sicnorpLeft
    val silenced = CallManager.silenced
    val loop = rememberInfiniteTransition(label = "wiggle")
    val wiggle by loop.animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes {
                durationMillis = 2800
                0f at 2200
                -14f at 2320
                12f at 2440
                -8f at 2560
                5f at 2680
            }
        ),
        label = "angle",
    )
    fun pick(choice: Choice, label: String) {
        picked = label
        CallManager.choose(choice)
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Pill(sim)
            AnimatedContent(picked?.let { "$it selected" } ?: "Incoming call", label = "status") { Text(it, fontSize = 14.sp) }
            Pill("Third Dial")
        }
        Box(Modifier.padding(top = 24.dp).size(140.dp), contentAlignment = Alignment.Center) {
            if (left > 0) {
                SicnorpRing(left)
            } else {
                PulseRing(Color(0x66FFFFFF), 92.dp)
                PulseRing(Color(0x66FFFFFF), 92.dp, 850)
            }
            Avatar(name, photo, 92.dp)
            if (left > 0) {
                Text(
                    "$left s",
                    Modifier.align(Alignment.BottomCenter).background(SicnorpAmber, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
                    color = OnSicnorp, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                )
            }
        }
        Text(name, fontFamily = Headline, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
        if (name != number) Text(number, color = soft, fontSize = 18.sp)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TextPill("Decline with text") { replies = true }
        AnimatedContent(
            when {
                left > 0 -> "Sicnorp has entered the conversation."
                silenced -> "This call is experiencing a third state."
                else -> "Choose 1 of 5 call options"
            },
            label = "feedback",
        ) { Text(it, Modifier.padding(top = 12.dp), color = soft, fontSize = 12.sp) }
        if (silenced && left == 0) Chips(listOf("Undo: ring again"), "") { picked = null; CallManager.unsilence() }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().background(Color(0x66131315), RoundedCornerShape(24.dp)).padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Drop(0) {
                Box(Modifier.graphicsLayer { rotationZ = wiggle }) {
                    RoundButton("Sicnorp", SicnorpAmber, Glyphs.pauseCircle, tint = OnSicnorp) { pick(Choice.SICNORP, "Sicnorp") }
                }
            }
            Drop(1) { RoundButton("Ac", AcIndigo, Glyphs.bolt) { pick(Choice.AC, "Ac") } }
            Drop(2) { RoundButton("Cline", ClineTeal, Glyphs.voicemail) { pick(Choice.CLINE, "Cline") } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Drop(3) { RoundButton("Accept", AcceptGreen, Icons.Filled.Call, 72.dp) { pick(Choice.ACCEPT, "Accept") } }
            Drop(4) { RoundButton("Decline", DeclineRed, Glyphs.callEnd, 72.dp) { pick(Choice.DECLINE, "Decline") } }
        }
    }

    if (replies) {
        val texts = listOf(
            Prefs.str("declineText", DECLINE_TEXT), "Calling you back soon.",
            "I'm currently in a third state.", "Can't talk. Sicnorp has me.",
        )
        AlertDialog(
            onDismissRequest = { replies = false },
            confirmButton = {},
            title = { Text("Decline with a text") },
            text = {
                Column {
                    texts.forEach { reply ->
                        TextButton({ replies = false; picked = "Decline"; call.reject(true, reply) }) { Text(reply) }
                    }
                }
            },
        )
    }
}

@Composable
private fun SicnorpRing(left: Int) {
    val style = Prefs.str("sicnorpVisual", "Orbit")
    val total = Prefs.int("sicnorpDelay", 10).coerceAtLeast(1)
    val loop = rememberInfiniteTransition(label = "sicnorp")
    val angle by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "angle")
    val sweep by animateFloatAsState(360f * left / total, tween(1000, easing = LinearEasing), label = "sweep")
    if (style == "Pulse") {
        PulseRing(SicnorpAmber, 92.dp)
        PulseRing(SicnorpAmber, 92.dp, 600)
    } else if (style != "Minimal") {
        Canvas(Modifier.size(116.dp)) {
            val line = Stroke(6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(SicnorpAmber, -90f, sweep, false, style = line)
            drawArc(SicnorpAmber.copy(alpha = 0.35f), angle, 60f, false, style = line)
        }
    }
}

@Composable
private fun Tile(label: String, icon: ImageVector, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val fill by animateColorAsState(if (on) Color(0xFFF3F0F2) else Color(0x40000000), label = "fill")
    val corner by animateDpAsState(if (on) 35.dp else 26.dp, spring(dampingRatio = 0.4f), label = "corner")
    Column(
        Modifier.width(96.dp).graphicsLayer { alpha = if (enabled) 1f else 0.35f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.pressable({ if (enabled) onClick() }).size(70.dp)
                .background(fill, RoundedCornerShape(corner.coerceIn(0.dp, 35.dp))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, Modifier.size(28.dp), tint = if (on) Color(0xFF0E0E10) else Color.White)
        }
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
    val audio = CallManager.audio
    val muted = audio?.isMuted == true
    val route = audio?.route
    val holding = state == Call.STATE_HOLDING
    val live = state == Call.STATE_ACTIVE || holding

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when (state) {
                Call.STATE_ACTIVE -> DateUtils.formatElapsedTime((now - call.details.connectTimeMillis).coerceAtLeast(0) / 1000)
                Call.STATE_HOLDING -> "On hold, in a state of uncertainty"
                Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
                else -> "Ending…"
            },
            fontSize = 16.sp,
        )
        Text(
            name, Modifier.padding(top = 24.dp), fontFamily = Headline, fontWeight = FontWeight.SemiBold,
            fontSize = 36.sp, lineHeight = 44.sp, textAlign = TextAlign.Center,
        )
        if (name != number) Text(number, color = soft, fontSize = 16.sp)
        Text(sim, color = soft, fontSize = 12.sp)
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
                TextPill("Send a text") {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
                    }.onFailure { context.toast("No SMS app found") }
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
                                DropdownMenuItem(
                                    text = { Text("Merge calls") },
                                    onClick = { more = false; CallManager.merge(call) },
                                )
                            }
                            DropdownMenuItem(text = { Text("Audio output") }, onClick = { more = false; routes = true })
                        }
                    }
                }
            }
        }
    }

    Box(Modifier.padding(bottom = 8.dp)) {
        RoundButton("End", EndRed, Glyphs.callEnd, 72.dp, caption = false) { CallManager.end(call) }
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyphs.callEnd, null, Modifier.size(20.dp), tint = EndRed)
            Text("Call ended", Modifier.padding(start = 10.dp), color = EndRed, fontSize = 17.sp)
        }
        Text(
            person?.name ?: number, Modifier.padding(top = 36.dp), fontFamily = Headline,
            fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.weight(1f))
        if (number.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Drop(0) {
                    RoundButton("Block", colors.card, Glyphs.block, 56.dp) {
                        Blocked.add(context, number, person?.name.orEmpty())
                        context.toast("Blocked. Properly, not Cline.")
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
        Spacer(Modifier.height(48.dp))
        Text("Close", Modifier.pressable(onDone).padding(16.dp), color = colors.textSecondary)
    }
}