package com.thirddial.app.features.setup

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.App
import com.thirddial.app.Nav
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.Prefs

private class Access(
    val title: String,
    val why: String,
    val granted: Boolean,
    val request: () -> Unit,
)

@Composable
private fun accessList(): List<Access> {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_VARIABLE")
    val refresh = rev + App.resumed
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { rev++ }
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { rev++ }
    val roles = context.getSystemService(RoleManager::class.java)

    fun role(title: String, why: String, name: String) =
        Access(title, why, roles.isRoleHeld(name)) { screen.launch(roles.createRequestRoleIntent(name)) }

    fun permission(title: String, why: String, vararg wanted: String) = Access(
        title, why,
        wanted.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED },
    ) { permissions.launch(arrayOf(*wanted)) }

    fun special(title: String, why: String, granted: Boolean, action: String) = Access(title, why, granted) {
        runCatching { screen.launch(Intent(action, Uri.parse("package:${context.packageName}"))) }
    }

    val list = mutableListOf(
        role("Default phone app", "Required to show incoming calls and control them.", RoleManager.ROLE_DIALER),
        permission("Phone", "Place calls and see your SIMs.", Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE),
        permission("Contacts", "Show, add, edit and delete contacts.", Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS),
        permission("Call history", "Show recents and delete entries.", Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG),
    )
    if (Build.VERSION.SDK_INT >= 33) {
        list.add(permission("Notifications", "Incoming, ongoing and missed call alerts.", Manifest.permission.POST_NOTIFICATIONS))
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val granted = context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        list.add(special("Full-screen calls", "Show the call screen when the phone is locked.", granted, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT))
    }
    list.add(special("Floating card (optional)", "Five choices and call controls over other apps.", Settings.canDrawOverlays(context), Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
    if (Build.VERSION.SDK_INT >= 31) {
        list.add(permission("Bluetooth (optional)", "Show headset names during calls.", Manifest.permission.BLUETOOTH_CONNECT))
    }
    list.add(permission("SMS access (optional)", "Read and send ordinary SMS.", Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS))
    list.add(role("Default SMS app (optional)", "Warning: Third Dial can't receive MMS or RCS chats. Skip this if you use them.", RoleManager.ROLE_SMS))
    list.add(role("Call screening (optional)", "An extra guard that rejects blocked numbers.", RoleManager.ROLE_CALL_SCREENING))
    return list
}

@Composable
private fun AccessCard(access: Access) {
    val colors = LocalDialColors.current
    Glass(Modifier.padding(vertical = 5.dp)) {
        Text(
            if (access.granted) "✓ ${access.title}" else access.title,
            fontWeight = FontWeight.SemiBold,
            color = if (access.granted) colors.accent else colors.textPrimary,
        )
        Text(access.why, color = colors.textSecondary, fontSize = 13.sp)
        if (!access.granted) Chips(listOf("Allow"), "") { access.request() }
    }
}

@Composable
private fun RestrictedHint() {
    val context = LocalContext.current
    Glass(Modifier.padding(vertical = 5.dp)) {
        Text("Seeing “Restricted setting”?", fontWeight = FontWeight.SemiBold)
        Text("Open App info, tap ⋮, choose Allow restricted settings, then try again.", fontSize = 13.sp)
        Chips(listOf("Open App info"), "") {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            )
        }
    }
}

@Composable
fun SetupScreen() {
    val access = accessList()
    Page("Setup & permissions", onBack = { Nav.back() }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            RestrictedHint()
            access.forEach { AccessCard(it) }
        }
    }
}

private val intro = listOf(
    "Welcome to Third Dial" to "A complete phone app with one unusual belief: two options simply aren't enough.",
    "Five choices" to "ACCEPT answers.\nDECLINE rejects.\nSICNORP pauses the ringing and decides later.\nAC answers with your mic muted, so you can screen the call.\nCLINE silences it and lets it ring out.",
    "Blocking is separate" to "Blocked numbers are rejected before they ring. Cline is not blocking. Please stop confusing the two.",
    "Contacts" to "Create, edit and delete your phone's real contacts here.",
    "Messages" to "Ordinary carrier SMS. Being the default SMS app is optional, and it gives up MMS and RCS chats.",
    "Call screening" to "Android can ask Third Dial to check a caller before ringing. That is how blocking is enforced.",
)

@Composable
fun Onboarding() {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val access = accessList()
    val total = intro.size + access.size

    Page {
        AnimatedContent(step, Modifier.weight(1f), label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                if (s < intro.size) {
                    Avatar("3", null, 96.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(intro[s].first, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Text(intro[s].second, fontSize = 16.sp)
                } else if (s < total) {
                    RestrictedHint()
                    AccessCard(access[s - intro.size])
                } else {
                    Text("Setup summary", fontSize = 28.sp)
                    access.forEach { Text("${if (it.granted) "✓" else "○"} ${it.title}", Modifier.padding(4.dp)) }
                }
            }
        }
        val next = if (step < total) "Continue" else "Start using Third Dial"
        Chips(if (step == 0) listOf(next) else listOf("Back", next), next) {
            when {
                it == "Back" -> step--
                step < total -> step++
                else -> Prefs.set("onboarded", true)
            }
        }
    }
}