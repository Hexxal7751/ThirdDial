package com.thirddial.app.core.components

import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.theme.CallGreen
import com.thirddial.app.core.theme.SicnorpAmber
import com.thirddial.app.telecom.TimeMachine
import kotlinx.coroutines.delay

private fun clock(millis: Long): String = DateUtils.formatElapsedTime((millis / 1000).coerceAtLeast(0))

/** Calls on their way to the future. Lives only on the receiver's phone. */
@Composable
fun TransitBar() {
    val trips = TimeMachine.trips
    if (trips.isEmpty()) return
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }
    val arrow by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    val loop = rememberInfiniteTransition(label = "hourglass")
    val flip by loop.animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes { durationMillis = 3000; 0f at 2200; 180f at 2700; 180f at 2999 }),
        label = "flip",
    )
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF4A3310), Color(0xFF2A2056))))
            .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 450f))
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Art.hourglass, null, Modifier.size(22.dp).graphicsLayer { rotationZ = flip }, tint = SicnorpAmber)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    if (trips.size == 1) "1 call in transit to the future" else "${trips.size} calls in transit to the future",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
                val next = trips.firstOrNull { !it.arrived }
                Text(
                    if (next == null) "Arrived and waiting for you" else "Next arrives in ${clock(next.due - now)}",
                    color = Color(0xFFD9CFF5), fontSize = 12.sp,
                )
            }
            Icon(Icons.Filled.KeyboardArrowDown, "Expand", Modifier.graphicsLayer { rotationZ = arrow }, tint = Color.White)
        }
        if (open) {
            trips.forEach { trip ->
                Row(
                    Modifier.padding(start = 16.dp, end = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(trip.name, null, 36.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Text(trip.name, color = Color.White, fontSize = 14.sp, maxLines = 1)
                        if (trip.arrived) {
                            Text("Arrived from the past", color = SicnorpAmber, fontSize = 12.sp)
                        } else {
                            val done = ((now - trip.sent).toFloat() / (trip.due - trip.sent).coerceAtLeast(1)).coerceIn(0f, 1f)
                            Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(3.dp).background(Color(0x33FFFFFF))) {
                                Box(Modifier.fillMaxWidth(done).height(3.dp).background(SicnorpAmber))
                            }
                            Text(clock(trip.due - now), color = Color(0xFFD9CFF5), fontSize = 12.sp)
                        }
                    }
                    Text(
                        "Call now",
                        Modifier.pressable({ TimeMachine.callNow(context, trip) })
                            .background(CallGreen, CircleShape).padding(horizontal = 14.dp, vertical = 9.dp),
                        color = Color.White, fontSize = 13.sp,
                    )
                    IconBtn(Icons.Filled.Close, "Cancel", Color.White) { TimeMachine.cancel(context, trip) }
                }
            }
        }
    }
}