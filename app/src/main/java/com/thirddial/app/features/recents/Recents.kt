package com.thirddial.app.features.recents

import android.provider.CallLog.Calls
import android.telecom.TelecomManager
import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.*
import com.thirddial.app.telecom.Phone

private fun describe(e: LogEntry): String {
    val arrow = when (e.type) {
        Calls.INCOMING_TYPE -> "↙"
        Calls.OUTGOING_TYPE -> "↗"
        else -> "✕"
    }
    val time = DateUtils.getRelativeTimeSpanString(e.date)
    val length = if (e.duration > 0) " • " + DateUtils.formatElapsedTime(e.duration) else ""
    val third = e.choice?.let { " • $it" }.orEmpty()
    return "$arrow ${CallHistory.label(e.type)} • $time$length$third"
}

@Composable
fun RecentsScreen() {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var filter by remember { mutableStateOf("All") }
    val log = load(emptyList<LogEntry>()) { CallHistory.load(it) }
    LaunchedEffect(Unit) {
        runCatching { context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification() }
    }
    val groups = mutableListOf<MutableList<LogEntry>>()
    log.filter {
        when (filter) {
            "Missed" -> it.type == Calls.MISSED_TYPE
            "Incoming" -> it.type == Calls.INCOMING_TYPE
            "Outgoing" -> it.type == Calls.OUTGOING_TYPE
            "Third Option" -> it.choice != null
            else -> true
        }
    }.forEach { e ->
        val last = groups.lastOrNull()?.first()
        if (last != null && numberKey(last.number) == numberKey(e.number) && last.type == e.type) {
            groups.last().add(e)
        } else {
            groups.add(mutableListOf(e))
        }
    }

    Page("Recents") {
        Chips(listOf("All", "Missed", "Incoming", "Outgoing", "Third Option"), filter) { filter = it }
        if (groups.isEmpty()) Empty("No calls here. No decisions either, binary or otherwise.")
        LazyColumn {
            items(groups) { group ->
                val e = group.first()
                val title = e.name ?: e.number.ifEmpty { "Private number" }
                PersonRow(
                    if (group.size > 1) "$title (${group.size})" else title,
                    describe(e), e.photo,
                    nameColor = if (e.type == Calls.MISSED_TYPE) Color(0xFFE04848) else Color.Unspecified,
                    onClick = { Nav.go(Route.CallDetail(e.number)) },
                ) {
                    IconBtn(Icons.Filled.Call, "Call back", colors.callEnd) { Phone.call(context, e.number) }
                }
            }
        }
    }
}

@Composable
fun CallDetailScreen(number: String) {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val entries = load(emptyList<LogEntry>(), rev) { c ->
        CallHistory.load(c).filter { numberKey(it.number) == numberKey(number) }
    }
    val person = load<Contact?>(null) { ContactsRepo.lookup(it, number) }
    val blocked = Blocked.isBlocked(context, number)

    Page("Call details", onBack = { Nav.back() }) {
        Glass {
            Avatar(person?.name ?: number, person?.photo, 72.dp)
            Text(person?.name ?: number.ifEmpty { "Private number" }, fontSize = 22.sp)
            Text(number, color = LocalDialColors.current.textSecondary)
        }
        val view = if (person == null) "Add contact" else "View contact"
        val block = if (blocked) "Unblock" else "Block"
        Chips(listOf("Call", "Message", view, block, "Delete log"), "") {
            when (it) {
                "Call" -> Phone.call(context, number)
                "Message" -> Nav.go(Route.Chat(number))
                view -> Nav.go(if (person == null) Route.Edit(number = number) else Route.Person(person.id))
                "Block" -> Blocked.add(context, number, person?.name.orEmpty())
                "Unblock" -> Blocked.remove(context, number)
                else -> confirm = true
            }
        }
        LazyColumn {
            items(entries) { Text(describe(it), Modifier.padding(vertical = 10.dp)) }
        }
    }
    if (confirm) {
        Confirm("Delete history?", "Remove these calls from the phone's call log.", { confirm = false }) {
            if (CallHistory.delete(context, entries.map { it.id })) rev++
        }
    }
}