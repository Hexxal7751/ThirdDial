package com.thirddial.app.features.keypad

import android.provider.CallLog
import android.telecom.PhoneAccountHandle
import android.telephony.PhoneNumberUtils
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.R
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.CallGreen
import com.thirddial.app.core.theme.Headline
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.core.theme.SicnorpAmber
import com.thirddial.app.data.Contact
import com.thirddial.app.data.ContactsRepo
import com.thirddial.app.data.Prefs
import com.thirddial.app.telecom.Phone
import java.util.Locale

private val keys = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

private val hints = listOf(
    "Dial something. Or don't. Third option.",
    "No binary decisions detected.",
    "The keypad awaits your state of uncertainty.",
    "Two options were never enough.",
)

private const val T9 = "22233344455566677778889999"

private fun matches(contact: Contact, query: String): Boolean {
    val name = contact.name.lowercase().map { if (it in 'a'..'z') T9[it - 'a'] else ' ' }.joinToString("")
    return contact.numbers.any { query in it.filter(Char::isDigit) } ||
        name.split(' ').any { it.startsWith(query) }
}

@Composable
fun KeypadScreen() {
    val colors = LocalDialColors.current
    val context = LocalContext.current
    val number = Nav.number
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    val contacts = load(emptyList<Contact>()) { ContactsRepo.all(it) }
    val sims = load(emptyList<PhoneAccountHandle>()) { Phone.sims(it) }
    val found = remember(number, contacts) {
        if (number.length < 2) emptyList() else contacts.filter { matches(it, number) }.take(2)
    }
    val hint = remember { hints.random() }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(number) {
        if (number.isNotEmpty()) {
            pop.snapTo(1.09f)
            pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 1200f))
        }
    }
    val erase by animateFloatAsState(if (number.isEmpty()) 0f else 1f, spring(dampingRatio = 0.5f), label = "erase")
    BackHandler(sheet) { sheet = false }
    fun append(value: String) {
        if (Nav.number.length < 40) Nav.number += value
    }

    Box(Modifier.fillMaxSize()) {
        Page {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconBtn(Icons.Filled.Add, "Add to contacts") {
                    if (number.isEmpty()) Nav.go(Route.Edit()) else sheet = true
                }
                IconBtn(Icons.Filled.Search, "Search") {
                    Nav.search = true
                    Nav.tab(Route.Contacts)
                }
                Box {
                    IconBtn(Icons.Filled.MoreVert, "More options") { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        listOf(
                            "Settings" to Route.Settings, "Blocked numbers" to Route.Blocked,
                            "Messages" to Route.Messages, "Setup & permissions" to Route.Setup,
                        ).forEach { (title, route) ->
                            DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; Nav.go(route) })
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = NavSpace)) {
                val keyHeight = (maxHeight / 6.6f).coerceIn(40.dp, 84.dp)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(
                        Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (number.isEmpty()) {
                            Text(hint, color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                        } else {
                            Text(
                                PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) ?: number,
                                Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                                fontFamily = Headline,
                                fontSize = if (number.length <= 11) 44.sp else if (number.length <= 15) 36.sp else 28.sp,
                                lineHeight = 52.sp, maxLines = 1, softWrap = false,
                                overflow = TextOverflow.StartEllipsis,
                            )
                            when {
                                number == "333" -> Text(
                                    "Third option detected. Proceed with suspicion.",
                                    color = SicnorpAmber, fontSize = 13.sp,
                                )
                                found.isNotEmpty() -> found.forEach { contact ->
                                    val first = contact.numbers.firstOrNull().orEmpty()
                                    Text(
                                        "${contact.name}  $first",
                                        Modifier.clickable { Nav.number = first }.padding(3.dp),
                                        color = colors.accent, fontSize = 13.sp, maxLines = 1,
                                    )
                                }
                                number.length >= 3 -> Text(
                                    "Add to contacts",
                                    Modifier.clickable { sheet = true }.padding(8.dp),
                                    color = colors.accent, fontSize = 13.sp,
                                )
                            }
                        }
                    }
                    if (sims.size > 1) {
                        val sim = Prefs.int("sim", -1)
                        Chips(
                            listOf("Auto") + sims.indices.map { "SIM ${it + 1}" },
                            if (sim < 0) "Auto" else "SIM ${sim + 1}",
                        ) { Prefs.set("sim", it.removePrefix("SIM ").toIntOrNull()?.minus(1) ?: -1) }
                    }
                    keys.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (digit, letters) ->
                                val long: (() -> Unit)? = when (digit) {
                                    "0" -> ({ append("+") })
                                    "1" -> ({ if (Nav.number.isEmpty()) Phone.call(context, "voicemail") })
                                    else -> null
                                }
                                DialKey(digit, letters, Modifier.weight(1f).height(keyHeight), { append(digit) }, long)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            IconBtn(Glyphs.chat, "Message", CallGreen) {
                                Nav.go(if (number.isEmpty()) Route.Messages else Route.Chat(number))
                            }
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (number.isNotEmpty()) PulseRing(CallGreen, 72.dp)
                            RoundButton("Call", CallGreen, Icons.Filled.Call, 72.dp, caption = false) {
                                if (number.isEmpty()) {
                                    Nav.number = runCatching { CallLog.Calls.getLastOutgoingCall(context) }
                                        .getOrNull().orEmpty()
                                } else {
                                    Phone.call(context, number)
                                }
                            }
                        }
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_backspace), "Delete",
                                Modifier.graphicsLayer { scaleX = erase; scaleY = erase; alpha = erase.coerceIn(0f, 1f) }
                                    .pressable(
                                        onClick = { Nav.number = Nav.number.dropLast(1) },
                                        onLongClick = { Nav.number = "" },
                                    ).padding(12.dp).size(30.dp),
                                tint = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
        Sheet(sheet, "Add to Contacts", listOf("Create new contact", "Update existing contact"), { sheet = false }) {
            sheet = false
            if (it == "Create new contact") {
                Nav.go(Route.Edit(number = number))
            } else {
                Nav.pick = number
                Nav.tab(Route.Contacts)
            }
        }
    }
}