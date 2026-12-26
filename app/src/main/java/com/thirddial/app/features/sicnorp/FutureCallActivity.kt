package com.thirddial.app.features.sicnorp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.Headline
import com.thirddial.app.core.theme.SicnorpAmber
import com.thirddial.app.core.theme.ThirdDialTheme
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.TimeMachine
import com.thirddial.app.telecom.Trip
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

class FutureCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    private fun show(i: Intent) {
        val parts = i.data?.pathSegments
        val trip = parts?.getOrNull(0)?.toLongOrNull()?.let { TimeMachine.find(it) }
        if (trip == null) {
            finish()
            return
        }
        fun callBack() {
            TimeMachine.callNow(this, trip)
            finish()
        }
        if (parts.getOrNull(1) == "true") {
            callBack()
            return
        }
        setContent {
            ThirdDialTheme(forceDark = true) {
                FutureScreen(
                    trip,
                    onAnswer = { callBack() },
                    onAgain = { TimeMachine.again(this, trip); finish() },
                    onDismiss = { TimeMachine.cancel(this, trip); finish() },
                )
            }
        }
    }
}

@Composable
private fun FutureScreen(trip: Trip, onAnswer: () -> Unit, onAgain: () -> Unit, onDismiss: () -> Unit) {
    val loop = rememberInfiniteTransition(label = "warp")
    val warp by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "w")
    val stars = remember { List(80) { Triple(Random.nextFloat() * 6.283f, Random.nextFloat(), 1 + Random.nextInt(2)) } }
    var countdown by remember { mutableIntStateOf(if (Prefs.bool("sicnorpAuto", false)) 10 else -1) }
    LaunchedEffect(Unit) {
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
        if (countdown == 0) onAnswer()
    }
    val minutes = remember { ((System.currentTimeMillis() - trip.sent) / 60_000).coerceAtLeast(1) }
    val line = remember {
        listOf(
            "They're calling from $minutes min in the past. Physics is confused.",
            "This call was Sicnorped. Time has been consulted.",
            "Temporal delivery complete. No paradoxes detected, yet.",
        ).random()
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF07060F)).drawBehind {
            val center = Offset(size.width / 2, size.height * 0.34f)
            stars.forEach { (angle, phase, speed) ->
                val p = (warp * speed + phase) % 1f
                val direction = Offset(cos(angle), sin(angle))
                val from = center + direction * (p * size.height * 0.75f)
                drawLine(
                    Color(0xFFCFC2FF), from, from + direction * (60f * p),
                    strokeWidth = 1f + 4f * p, cap = StrokeCap.Round, alpha = p,
                )
            }
        }
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "CALL FROM THE FUTURE",
                Modifier.background(SicnorpAmber, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color(0xFF1A0E00), fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
            Box(Modifier.padding(top = 56.dp).size(180.dp), contentAlignment = Alignment.Center) {
                PulseRing(SicnorpAmber, 112.dp)
                PulseRing(Color(0xFF7B5CFF), 112.dp, 850)
                Drop(0) { Avatar(trip.name, null, 112.dp) }
            }
            Text(
                trip.name, color = Color.White, fontFamily = Headline, fontWeight = FontWeight.Bold,
                fontSize = 34.sp, lineHeight = 42.sp, textAlign = TextAlign.Center,
            )
            Text(line, Modifier.padding(top = 12.dp), color = Color(0xFFD9CFF5), textAlign = TextAlign.Center)
            if (countdown > 0) Text("Calling back in $countdown…", Modifier.padding(top = 12.dp), color = SicnorpAmber)
            Spacer(Modifier.weight(1f))
            PrimaryButton("Answer and call back", onClick = onAnswer)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onAgain) { Text("Send further", color = SicnorpAmber) }
                TextButton(onDismiss) { Text("Dismiss", color = Color(0xFFBDB9BE)) }
            }
        }
    }
}