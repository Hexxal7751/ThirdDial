package com.thirddial.app.features.setup

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.thirddial.app.App
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.*
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.Phone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

class Requirement(
    val title: String,
    val why: String,
    val icon: ImageVector,
    val granted: Boolean,
    val request: () -> Unit,
)

private fun appInfo(c: Context) {
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
}

@Composable
fun requirements(): List<Requirement> {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE")
    val stamp = rev + App.resumed
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        rev++
        val stuck = result.any { (name, ok) ->
            !ok && (context as? Activity)?.shouldShowRequestPermissionRationale(name) == false
        }
        if (stuck) appInfo(context)
    }
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { rev++ }
    val roles = context.getSystemService(RoleManager::class.java)

    fun permission(title: String, why: String, icon: ImageVector, vararg wanted: String) = Requirement(
        title, why, icon,
        wanted.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED },
    ) { permissions.launch(arrayOf(*wanted)) }

    fun special(title: String, why: String, icon: ImageVector, granted: Boolean, action: String) =
        Requirement(title, why, icon, granted) {
            runCatching { screen.launch(Intent(action, Uri.parse("package:${context.packageName}"))) }
        }

    val list = mutableListOf(
        Requirement("Default phone app", "Without this, calls go elsewhere.", Icons.Filled.Call, roles.isRoleHeld(RoleManager.ROLE_DIALER)) {
            screen.launch(roles.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        },
        permission("Phone", "Place calls and see your SIMs.", Icons.Filled.Phone, Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE),
        permission("Contacts", "Names, photos and editing.", Icons.Filled.Person, Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        permission("Call history", "Recents and call details.", Glyphs.history, Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
        permission("Microphone", "For the Record button.", Glyphs.mic, Manifest.permission.RECORD_AUDIO),
    )
    if (Build.VERSION.SDK_INT >= 33) {
        list.add(permission("Notifications", "Calls, and calls from the future.", Icons.Filled.Notifications, Manifest.permission.POST_NOTIFICATIONS))
    }
    if (Build.VERSION.SDK_INT >= 31) {
        list.add(permission("Nearby devices", "Bluetooth headsets during calls.", Glyphs.bluetooth, Manifest.permission.BLUETOOTH_CONNECT))
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val allowed = context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        list.add(special("Full-screen calls", "Show calls on the lock screen.", Icons.Filled.Lock, allowed, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT))
    }
    list.add(special("Display over apps", "The floating call card.", Icons.Filled.Share, Settings.canDrawOverlays(context), Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    return list
}

@Composable
private fun Checklist(needs: List<Requirement>) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    val done = needs.count { it.granted }
    val progress by animateFloatAsState(done / needs.size.toFloat(), spring(dampingRatio = 0.6f), label = "progress")

    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
                drawArc(colors.outline, 0f, 360f, false, style = line)
                drawArc(CallGreen, -90f, 360f * progress, false, style = line)
            }
            Text("$done/${needs.size}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            if (done == needs.size) "All set. No binary decisions detected." else "${needs.size - done} to go",
            Modifier.padding(start = 16.dp), color = colors.textSecondary,
        )
    }
    needs.forEach { need ->
        Glass(Modifier.padding(vertical = 4.dp), onClick = if (need.granted) null else need.request) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(need.icon, if (need.granted) CallGreen else Color(0xFF6B7079))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(need.title, fontWeight = FontWeight.SemiBold)
                    Text(need.why, color = colors.textSecondary, fontSize = 12.sp)
                }
                if (need.granted) Icon(Icons.Filled.CheckCircle, "Done", tint = CallGreen)
                else Text("Allow", color = colors.accent, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (done < needs.size) {
        Glass(Modifier.padding(vertical = 4.dp)) {
            Text("Seeing “Restricted setting”?", fontWeight = FontWeight.SemiBold)
            Text("Open App info, tap ⋮, choose Allow restricted settings, then come back.", color = colors.textSecondary, fontSize = 13.sp)
            TextButton({ appInfo(context) }) { Text("Open App info") }
        }
    }
}

@Composable
fun GateScreen(needs: List<Requirement>) {
    val context = LocalContext.current
    val isDefault = needs.first().granted
    Page {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                if (isDefault) "A few keys are missing" else "Third Dial isn't your phone app",
                Modifier.padding(top = 40.dp), fontFamily = Headline, fontWeight = FontWeight.Bold,
                fontSize = 32.sp, lineHeight = 40.sp,
            )
            Text(
                "Everything stays locked until each item below is allowed.",
                Modifier.padding(top = 8.dp), color = if (isDefault) LocalDialColors.current.textSecondary else EndRed,
            )
            Checklist(needs)
        }
        needs.firstOrNull { !it.granted }?.let { next ->
            PrimaryButton(if (next.title == "Default phone app") "Make default" else "Allow ${next.title}", onClick = next.request)
        }
        TextButton(
            onClick = {
                runCatching { context.startActivity(Intent("com.android.phone.EmergencyDialer.DIAL")) }
                    .onFailure { Phone.call(context, "112") }
            },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text("Emergency call", color = EndRed) }
    }
}

@Composable
fun SetupScreen() {
    val needs = requirements()
    Page("Setup") {
        Column(Modifier.verticalScroll(rememberScrollState())) { Checklist(needs) }
    }
}

private val story = listOf(
    "Meet Third Dial" to "A phone app with one unusual belief: two options are never enough.",
    "Five ways to answer" to "Accept. Decline. Sicnorp. Ac. Cline. Each does something different, and you can remap most of them.",
    "Send calls to the future" to "Sicnorp hangs up, texts the caller, and brings the call back to you later. Only you see what's in transit.",
    "Yours alone" to "No internet permission. Calls and contacts stay on this phone. Recording is always visible.",
)

@Composable
fun Onboarding(needs: List<Requirement>) {
    val pager = rememberPagerState { story.size + 1 }
    val scope = rememberCoroutineScope()
    val colors = LocalDialColors.current
    val last = pager.currentPage == story.size
    val left = needs.count { !it.granted }

    Page {
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            if (page < story.size) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(260.dp).graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            translationX = offset * size.width * 0.5f
                            alpha = (1f - abs(offset)).coerceIn(0f, 1f)
                        },
                        contentAlignment = Alignment.Center,
                    ) { Hero(page) }
                    Text(
                        story[page].first, Modifier.padding(top = 36.dp), fontFamily = Headline,
                        fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp, textAlign = TextAlign.Center,
                    )
                    Text(
                        story[page].second, Modifier.padding(top = 14.dp), color = colors.textSecondary,
                        textAlign = TextAlign.Center, lineHeight = 24.sp,
                    )
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("Hand me the keys", Modifier.padding(top = 28.dp), fontFamily = Headline, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                    Checklist(needs)
                }
            }
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(story.size + 1) { i ->
                val width by animateDpAsState(if (i == pager.currentPage) 26.dp else 8.dp, spring(dampingRatio = 0.5f), label = "dot")
                Box(Modifier.size(width, 8.dp).background(if (i == pager.currentPage) CallGreen else colors.outline, CircleShape))
            }
        }
        PrimaryButton(
            if (!last) "Continue" else if (left > 0) "$left left to allow" else "Start calling",
            Modifier.padding(bottom = 12.dp),
            enabled = !last || left == 0,
        ) {
            if (last) Prefs.set("onboarded", true)
            else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }
    }
}

@Composable
private fun Hero(page: Int) {
    val loop = rememberInfiniteTransition(label = "hero")
    val turn by loop.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "turn")

    @Composable
    fun Core(icon: ImageVector, colors: List<Color>) {
        Box(Modifier.size(128.dp).background(Brush.linearGradient(colors), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(60.dp), tint = Color.White)
        }
    }

    when (page) {
        0 -> {
            PulseRing(CallGreen, 140.dp)
            PulseRing(CallGreen, 140.dp, 850)
            Core(Icons.Filled.Call, listOf(Color(0xFF3FD58A), Color(0xFF0E7C45)))
        }
        1 -> {
            Text("5", fontFamily = Headline, fontWeight = FontWeight.Bold, fontSize = 84.sp)
            listOf(
                Icons.Filled.Call to AcceptGreen, Glyphs.callEnd to DeclineRed, Art.hourglass to SicnorpAmber,
                Glyphs.bolt to AcIndigo, Art.ghost to ClineTeal,
            ).forEachIndexed { i, (icon, color) ->
                Box(
                    Modifier.graphicsLayer {
                        val angle = Math.toRadians((turn + i * 72f).toDouble()).toFloat()
                        translationX = cos(angle) * 100.dp.toPx()
                        translationY = sin(angle) * 100.dp.toPx()
                    }.size(56.dp).background(color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(icon, null, Modifier.size(26.dp), tint = Color.White) }
            }
        }
        2 -> {
            Canvas(Modifier.size(230.dp)) {
                drawCircle(SicnorpAmber.copy(alpha = 0.25f), style = Stroke(10.dp.toPx()))
                fun hand(degrees: Float, length: Float) {
                    val angle = Math.toRadians(degrees.toDouble()).toFloat()
                    drawLine(
                        SicnorpAmber, center, center + Offset(cos(angle), sin(angle)) * (size.width * length),
                        strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
                hand(turn * 12, 0.42f)
                hand(turn * 2, 0.3f)
            }
            Core(Art.hourglass, listOf(Color(0xFF7B5CFF), Color(0xFF3A2A80)))
        }
        else -> {
            PulseRing(Color(0xFF7B5CFF), 140.dp)
            Core(Icons.Filled.Lock, listOf(Color(0xFF5AA7FF), Color(0xFF2A4FB0)))
        }
    }
}