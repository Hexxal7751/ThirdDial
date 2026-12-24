package com.thirddial.app.features.keypad

import android.provider.CallLog
import android.telecom.PhoneAccountHandle
import android.telephony.PhoneNumberUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.R
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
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
    val contacts = load(emptyList<Contact>()) { ContactsRepo.all(it) }
    val sims = load(emptyList<PhoneAccountHandle>()) { Phone.sims(it) }
    val found = remember(number, contacts) {
        if (number.length < 2) emptyList() else contacts.filter { matches(it, number) }.take(2)
    }
    fun append(value: String) {
        if (Nav.number.length < 40) Nav.number += value
    }

    Page {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconBtn(Icons.Filled.Search, "Search") { Nav.tab(Route.Contacts) }
            Box {
                IconBtn(Icons.Filled.MoreVert, "More options") { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    listOf(
                        "Messages" to Route.Messages,
                        "Blocked numbers" to Route.Blocked,
                        "Setup & permissions" to Route.Setup,
                    ).forEach { (title, route) ->
                        DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; Nav.go(route) })
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val key = minOf(maxWidth / 4f, maxHeight / 7.6f).coerceAtMost(82.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) ?: number,
                        fontSize = if (number.length > 14) 28.sp else 38.sp,
                        lineHeight = 46.sp, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.StartEllipsis,
                    )
                    found.forEach { contact ->
                        Text(
                            "${contact.name}  ${contact.numbers.firstOrNull().orEmpty()}",
                            Modifier.clickable { Nav.number = contact.numbers.firstOrNull().orEmpty() }.padding(3.dp),
                            color = colors.accent, fontSize = 13.sp, maxLines = 1,
                        )
                    }
                    if (number.length >= 3 && found.isEmpty()) {
                        Text(
                            "Add to contacts",
                            Modifier.clickable { Nav.go(Route.Edit(number = number)) }.padding(8.dp),
                            color = colors.accent, fontSize = 13.sp,
                        )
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
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { (digit, letters) ->
                            val long: (() -> Unit)? = when (digit) {
                                "0" -> ({ append("+") })
                                "1" -> ({ if (Nav.number.isEmpty()) Phone.call(context, "voicemail") })
                                else -> null
                            }
                            DialKey(digit, letters, key, onClick = { append(digit) }, onLongClick = long)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        IconBtn(Glyphs.message, "Message", colors.textSecondary) {
                            Nav.go(if (number.isEmpty()) Route.Messages else Route.Chat(number))
                        }
                    }
                    RoundButton("Call", colors.callEnd, Icons.Filled.Call, key, caption = false) {
                        if (number.isEmpty()) {
                            Nav.number = runCatching { CallLog.Calls.getLastOutgoingCall(context) }.getOrNull().orEmpty()
                        } else {
                            Phone.call(context, number)
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (number.isNotEmpty()) {
                            Icon(
                                painterResource(R.drawable.ic_backspace), "Delete",
                                Modifier.pressable(
                                    onClick = { Nav.number = Nav.number.dropLast(1) },
                                    onLongClick = { Nav.number = "" },
                                ).padding(12.dp).size(28.dp),
                                tint = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}