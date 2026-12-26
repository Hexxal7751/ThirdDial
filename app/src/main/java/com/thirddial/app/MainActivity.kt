package com.thirddial.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.Glyphs
import com.thirddial.app.core.components.pressable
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
import com.thirddial.app.features.recordings.RecordingsScreen
import com.thirddial.app.features.settings.SettingsScreen
import com.thirddial.app.features.setup.GateScreen
import com.thirddial.app.features.setup.Onboarding
import com.thirddial.app.features.setup.SetupScreen
import com.thirddial.app.features.setup.requirements

sealed interface Route {
    data object Keypad : Route
    data object Recents : Route
    data object Contacts : Route
    data object Settings : Route
    data object Blocked : Route
    data object Messages : Route
    data object Setup : Route
    data object Recordings : Route
    data class Person(val id: Long) : Route
    data class Edit(val id: Long = 0, val number: String = "") : Route
    data class CallDetail(val number: String) : Route
    data class Chat(val number: String) : Route
}

object Nav {
    val stack = mutableStateListOf<Route>(Route.Keypad)
    var number by mutableStateOf("")
    var pick by mutableStateOf<String?>(null)
    var search = false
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

private val tabs by lazy {
    listOf<Triple<Route, String, ImageVector>>(
        Triple(Route.Keypad, "Keypad", Glyphs.dialpad),
        Triple(Route.Recents, "Recents", Glyphs.history),
        Triple(Route.Contacts, "Contacts", Glyphs.person),
    )
}

private fun depth(route: Route): Int = when (route) {
    Route.Keypad -> 0
    Route.Recents -> 1
    Route.Contacts -> 2
    else -> 3
}

@Composable
private fun Root() {
    // Checked on every start and resume: nothing opens until everything is allowed.
    val needs = requirements()
    if (!Prefs.bool("onboarded", false)) {
        Onboarding(needs)
        return
    }
    if (needs.any { !it.granted }) {
        GateScreen(needs)
        return
    }
    val route = Nav.stack.last()
    val tab = tabs.indexOfFirst { it.first == route }
    val motion = Prefs.int("motion", 100)
    BackHandler(Nav.stack.size > 1) { Nav.back() }
    Box(Modifier.fillMaxSize().background(LocalDialColors.current.backgroundBottom)) {
        AnimatedContent(
            targetState = route,
            transitionSpec = {
                val side = if (depth(targetState) >= depth(initialState)) 1 else -1
                if (motion == 0) EnterTransition.None togetherWith ExitTransition.None
                else (slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 520f)) { side * it / 5 } +
                    fadeIn(tween(160))) togetherWith
                    (slideOutHorizontally(tween(140)) { -side * it / 5 } + fadeOut(tween(90)))
            },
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
                Route.Recordings -> RecordingsScreen()
                is Route.Person -> PersonScreen(r.id)
                is Route.Edit -> EditScreen(r.id, r.number)
                is Route.CallDetail -> CallDetailScreen(r.number)
                is Route.Chat -> ChatScreen(r.number)
            }
        }
        if (tab >= 0) FloatingNav(tab, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun FloatingNav(index: Int, modifier: Modifier) {
    val c = LocalDialColors.current
    val width = 96.dp
    val x by animateDpAsState(width * index, spring(dampingRatio = 0.62f, stiffness = 450f), label = "pill")
    Box(
        modifier.navigationBarsPadding().padding(bottom = 8.dp)
            .shadow(16.dp, CircleShape).background(c.keyBottom, CircleShape)
            .border(1.dp, c.outline, CircleShape).padding(5.dp)
    ) {
        Box(Modifier.offset(x = x).size(width, 54.dp).background(c.highest, CircleShape))
        Row {
            tabs.forEachIndexed { i, (route, label, icon) ->
                Column(
                    Modifier.pressable({ Nav.tab(route) }).size(width, 54.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val tint = if (i == index) c.textPrimary else c.textSecondary
                    Icon(icon, label, Modifier.size(22.dp), tint = tint)
                    Text(label, color = tint, fontSize = 11.sp, lineHeight = 14.sp)
                }
            }
        }
    }
}