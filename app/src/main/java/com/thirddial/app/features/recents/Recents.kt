package com.thirddial.app.features.recents

import android.provider.CallLog.Calls
import android.telecom.TelecomManager
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.*
import com.thirddial.app.data.*
import com.thirddial.app.telecom.Phone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun day(time: Long): String = when {
    DateUtils.isToday(time) -> "Today"
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(time))
}

private fun describe(e: LogEntry): String {
    val time = DateUtils.getRelativeTimeSpanString(e.date)
    val length = if (e.duration > 0) " • " + DateUtils.formatElapsedTime(e.duration) else ""
    val third = e.choice?.let { " • $it" }.orEmpty()
    return "${CallHistory.label(e.type)} • $time$length$third"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentsScreen() {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var filter by remember { mutableStateOf("All") }
    var tool by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Long?>(null) }
    val log = load(emptyList<LogEntry>()) { CallHistory.load(it) }
    LaunchedEffect(Unit) {
        runCatching { context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification() }
    }
    val days = remember(log, filter, query) {
        val groups = mutableListOf<MutableList<LogEntry>>()
        log.filter {
            val kind = when (filter) {
                "Missed" -> it.type == Calls.MISSED_TYPE
                "Incoming" -> it.type == Calls.INCOMING_TYPE
                "Outgoing" -> it.type == Calls.OUTGOING_TYPE
                "Third Option" -> it.choice != null
                else -> true
            }
            kind && (query.isBlank() || query in it.number || it.name?.contains(query, true) == true)
        }.forEach { e ->
            val last = groups.lastOrNull()?.first()
            if (last != null && numberKey(last.number) == numberKey(e.number) &&
                last.type == e.type && day(last.date) == day(e.date)
            ) groups.last().add(e) else groups.add(mutableListOf(e))
        }
        groups.groupBy { day(it.first().date) }.toList()
    }
    val state = rememberLazyListState()

    Page {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = state, contentPadding = PaddingValues(bottom = NavSpace + 16.dp)) {
                item { BigTitle("Third Dial", state) }
                item { TransitBar() }
                stickyHeader {
                    Column(
                        Modifier.fillMaxWidth().background(colors.backgroundBottom)
                            .animateContentSize(spring(dampingRatio = 0.7f))
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconBtn(Glyphs.filter, "Filter") { tool = if (tool == "filter") "" else "filter" }
                            IconBtn(Icons.Filled.Search, "Search") {
                                tool = if (tool == "search") "" else "search"
                                query = ""
                            }
                            Box {
                                IconBtn(Icons.Filled.MoreVert, "More options") { menu = true }
                                DropdownMenu(menu, { menu = false }) {
                                    listOf("Settings" to Route.Settings, "Blocked numbers" to Route.Blocked)
                                        .forEach { (title, route) ->
                                            DropdownMenuItem(text = { Text(title) }, onClick = { menu = false; Nav.go(route) })
                                        }
                                }
                            }
                        }
                        if (tool == "filter") {
                            Chips(listOf("All", "Missed", "Incoming", "Outgoing", "Third Option"), filter) { filter = it }
                        }
                        if (tool == "search") Input(query, "Search recents") { query = it }
                    }
                }
                if (days.isEmpty()) item { Empty("No calls here. No decisions either, binary or otherwise.") }
                days.forEach { (label, groups) ->
                    item(key = label) {
                        Text(
                            label, Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp),
                            color = colors.textSecondary, fontSize = 13.sp,
                        )
                    }
                    itemsIndexed(groups, key = { _, g -> g.first().id }) { i, group ->
                        val id = group.first().id
                        Box(Modifier.animateItem()) {
                            RecentRow(group, i == 0, i == groups.lastIndex, open == id) {
                                open = if (open == id) null else id
                            }
                        }
                    }
                }
            }
            ToTop(state)
        }
    }
}

@Composable
private fun RecentRow(group: List<LogEntry>, first: Boolean, last: Boolean, open: Boolean, toggle: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    val e = group.first()
    val missed = e.type == Calls.MISSED_TYPE
    val (icon, tint, tag) = when (e.choice) {
        "SICNORP" -> Triple(Glyphs.pauseCircle, SicnorpAmber, "Sicnorp")
        "AC" -> Triple(Glyphs.bolt, AcIndigo, "Ac")
        "CLINE" -> Triple(Glyphs.voicemail, ClineTeal, "Cline")
        else -> when (e.type) {
            Calls.OUTGOING_TYPE -> Triple(Glyphs.callMade, CallGreen, null)
            Calls.MISSED_TYPE -> Triple(Glyphs.callMissed, EndRed, null)
            Calls.BLOCKED_TYPE, Calls.REJECTED_TYPE -> Triple(Glyphs.block, MessageBlue, null)
            else -> Triple(Glyphs.callReceived, colors.textSecondary, null)
        }
    }
    val title = e.name ?: e.number.ifEmpty { "Private number" }
    SwipeRow(onRight = { Phone.call(context, e.number) }, onLeft = { Nav.go(Route.Chat(e.number)) }) {
        Column(
            Modifier.fillMaxWidth().clip(cardShape(first, last)).background(colors.card)
                .clickable(onClick = toggle)
                .animateContentSize(spring(dampingRatio = 0.65f, stiffness = 500f))
                .padding(horizontal = 18.dp)
        ) {
            Row(Modifier.padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(17.dp), tint = tint)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(
                        if (group.size > 1) "$title (${group.size})" else title,
                        fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (tag != null) Text(tag, color = tint, fontSize = 12.sp)
                }
                Text(
                    DateUtils.formatDateTime(context, e.date, DateUtils.FORMAT_SHOW_TIME),
                    color = if (missed) EndRed else colors.textSecondary, fontSize = 13.sp,
                )
            }
            if (open) {
                Text(e.number, color = colors.textSecondary, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RoundButton("Call", CallGreen, Icons.Filled.Call, 46.dp) { Phone.call(context, e.number) }
                    RoundButton("Message", MessageBlue, Glyphs.chat, 46.dp) { Nav.go(Route.Chat(e.number)) }
                    RoundButton("Details", colors.highest, Icons.Filled.Info, 46.dp, tint = colors.textPrimary) {
                        Nav.go(Route.CallDetail(e.number))
                    }
                }
            }
            if (!last) Box(Modifier.fillMaxWidth().padding(start = 30.dp).height(1.dp).background(colors.outline))
        }
    }
}

@Composable
fun CallDetailScreen(number: String) {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val entries = load(emptyList<LogEntry>(), number, rev) { c ->
        CallHistory.load(c).filter { numberKey(it.number) == numberKey(number) }
    }
    val person = load<Contact?>(null, number) { ContactsRepo.lookup(it, number) }
    val blocked = Blocked.isBlocked(context, number)

    Page("Call details") {
        Glass {
            Avatar(person?.name ?: number, person?.photo, 72.dp)
            Text(person?.name ?: number.ifEmpty { "Private number" }, fontSize = 22.sp)
            Text(number, color = LocalDialColors.current.textSecondary)
        }
        val view = if (person == null) "Add contact" else "View contact"
        Chips(listOf("Call", "Message", view, if (blocked) "Unblock" else "Block", "Delete log"), "") {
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
            items(entries) { Text(describe(it), Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) }
        }
    }
    if (confirm) {
        Confirm("Delete history?", "Remove these calls from the phone's call log.", { confirm = false }) {
            if (CallHistory.delete(context, entries.map { it.id })) rev++
        }
    }
}