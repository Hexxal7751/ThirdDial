package com.thirddial.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.Glyphs
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.core.theme.ThirdDialTheme
import com.thirddial.app.core.theme.isDark
import com.thirddial.app.data.Prefs
import com.thirddial.app.features.blocked.BlockedScreen
import com.thirddial.app.features.contacts.ContactsScreen
import com.thirddial.app.features.contacts.EditScreen
import com.thirddial.app.features.contacts.PersonScreen
import com.thirddial.app.features.keypad.KeypadScreen
import com.thirddial.app.features.messages.ChatScreen
import com.thirddial.app.features.messages.MessagesScreen
import com.thirddial.app.features.recents.CallDetailScreen
import com.thirddial.app.features.recents.RecentsScreen
import com.thirddial.app.features.settings.SettingsScreen
import com.thirddial.app.features.setup.Onboarding
import com.thirddial.app.features.setup.SetupScreen

sealed interface Route {
    data object Keypad : Route
    data object Recents : Route
    data object Contacts : Route
    data object Settings : Route
    data object Blocked : Route
    data object Messages : Route
    data object Setup : Route
    data class Person(val id: Long) : Route
    data class Edit(val id: Long = 0, val number: String = "") : Route
    data class CallDetail(val number: String) : Route
    data class Chat(val number: String) : Route
}

object Nav {
    val stack = mutableStateListOf<Route>(Route.Keypad)
    var number by mutableStateOf("")
    fun go(route: Route) { stack.add(route) }
    fun tab(route: Route) { stack.clear(); stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) open(intent)
        setContent {
            ThirdDialTheme {
                SystemBars(this@MainActivity)
                Root()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    override fun onResume() {
        super.onResume()
        App.visible = true
        App.resumed++
    }

    override fun onPause() {
        super.onPause()
        App.visible = false
    }

    private fun open(i: Intent) {
        val target = i.data?.schemeSpecificPart.orEmpty().substringBefore('?')
        when {
            i.type == "vnd.android.cursor.dir/calls" -> Nav.tab(Route.Recents)
            i.data?.scheme in listOf("sms", "smsto", "mms", "mmsto") -> {
                Nav.tab(Route.Messages)
                if (target.isNotBlank()) Nav.go(Route.Chat(target))
            }
            i.action == Intent.ACTION_SEND -> Nav.tab(Route.Messages)
            i.data?.scheme == "tel" -> {
                Nav.tab(Route.Keypad)
                Nav.number = target
            }
        }
    }
}

@Composable
fun SystemBars(activity: ComponentActivity) {
    val dark = isDark()
    LaunchedEffect(dark) {
        val style = SystemBarStyle.auto(0, 0) { dark }
        activity.enableEdgeToEdge(style, style)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Root() {
    if (!Prefs.bool("onboarded", false)) {
        Onboarding()
        return
    }
    val route = Nav.stack.last()
    val tab = route in listOf(Route.Keypad, Route.Recents, Route.Contacts, Route.Settings)
    val ms = 220 * Prefs.int("motion", 100) / 100
    BackHandler(Nav.stack.size > 1) { Nav.back() }
    Column(Modifier.fillMaxSize().background(LocalDialColors.current.backgroundBottom)) {
        val inset = if (tab) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier
        Box(Modifier.weight(1f).then(inset)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = { fadeIn(tween(ms)) togetherWith fadeOut(tween(ms)) },
                label = "route",
            ) { r ->
                when (r) {
                    Route.Keypad -> KeypadScreen()
                    Route.Recents -> RecentsScreen()
                    Route.Contacts -> ContactsScreen()
                    Route.Settings -> SettingsScreen()
                    Route.Blocked -> BlockedScreen()
                    Route.Messages -> MessagesScreen()
                    Route.Setup -> SetupScreen()
                    is Route.Person -> PersonScreen(r.id)
                    is Route.Edit -> EditScreen(r.id, r.number)
                    is Route.CallDetail -> CallDetailScreen(r.number)
                    is Route.Chat -> ChatScreen(r.number)
                }
            }
        }
        if (tab) FloatingNav(route)
    }
}

@Composable
private fun FloatingNav(route: Route) {
    val c = LocalDialColors.current
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .shadow(10.dp, CircleShape).background(c.keyTop, CircleShape).padding(5.dp)
    ) {
        listOf(
            Triple(Route.Keypad, "Keypad", Glyphs.dialpad),
            Triple(Route.Recents, "Recents", Glyphs.history),
            Triple(Route.Contacts, "Contacts", Icons.Filled.Person),
            Triple(Route.Settings, "Settings", Icons.Filled.Settings),
        ).forEach { (target, label, icon) ->
            val on = route == target
            val fill by animateColorAsState(
                if (on) c.accent.copy(alpha = 0.16f) else Color.Transparent, label = "tab",
            )
            Column(
                Modifier.weight(1f).clip(CircleShape).background(fill)
                    .clickable { Nav.tab(target) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val tint = if (on) c.accent else c.textSecondary
                Icon(icon, label, Modifier.size(22.dp), tint = tint)
                Text(label, color = tint, fontSize = 11.sp, lineHeight = 13.sp)
            }
        }
    }
}