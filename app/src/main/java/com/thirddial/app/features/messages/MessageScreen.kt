package com.thirddial.app.features.messages

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.MainActivity
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.*
import com.thirddial.app.telecom.Phone
import com.thirddial.app.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var to by remember { mutableStateOf("") }
    val threads = load(emptyList<Message>()) { c -> SmsRepo.all(c).distinctBy { it.thread } }
    val people = load(emptyMap<String, Contact>()) { c ->
        ContactsRepo.all(c).flatMap { p -> p.numbers.map { numberKey(it) to p } }.toMap()
    }
    val allowed = context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    Page("Messages", onBack = { Nav.back() }) {
        Text("Carrier SMS only, not internet chat.", color = colors.textSecondary, fontSize = 12.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Input(to, "New: number or contact name", Modifier.weight(1f)) { to = it }
            IconBtn(Glyphs.message, "Start conversation") {
                val target = if (to.any { it.isLetter() }) {
                    people.values.firstOrNull { it.name.contains(to, true) }?.numbers?.firstOrNull()
                } else {
                    to
                }
                if (target.isNullOrBlank()) context.toast("No matching number") else Nav.go(Route.Chat(target))
            }
        }
        if (!allowed) Chips(listOf("Allow SMS access in Setup"), "") { Nav.go(Route.Setup) }
        LazyColumn {
            items(threads) { m ->
                val person = people[numberKey(m.address)]
                PersonRow(person?.name ?: m.address, m.body, person?.photo, onClick = { Nav.go(Route.Chat(m.address)) })
            }
        }
    }
}

@Composable
fun ChatScreen(number: String) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var text by rememberSaveable { mutableStateOf("") }
    var rev by remember { mutableIntStateOf(0) }
    val person = load<Contact?>(null) { ContactsRepo.lookup(it, number) }
    val messages = load(emptyList<Message>(), rev) { c ->
        SmsRepo.all(c).filter { numberKey(it.address) == numberKey(number) }
    }
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { rev++ }
        }
        runCatching { context.contentResolver.registerContentObserver(Telephony.Sms.CONTENT_URI, true, observer) }
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(messages.size) {
        val thread = messages.firstOrNull()?.thread ?: return@LaunchedEffect
        if (SmsRepo.isDefault(context)) withContext(Dispatchers.IO) { SmsRepo.markRead(context, thread) }
    }
    val canSend = context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    Page(
        person?.name ?: number,
        onBack = { Nav.back() },
        actions = { IconBtn(Icons.Filled.Call, "Call") { Phone.call(context, number) } },
    ) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true) {
            items(messages) { m ->
                val mine = m.type != Telephony.Sms.MESSAGE_TYPE_INBOX
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
                ) {
                    Text(
                        m.body,
                        Modifier.widthIn(max = 290.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (mine) colors.accent else colors.card)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        color = if (mine) Color.White else colors.textPrimary,
                    )
                    val status = when (m.type) {
                        Telephony.Sms.MESSAGE_TYPE_FAILED -> "Failed"
                        Telephony.Sms.MESSAGE_TYPE_OUTBOX -> "Sending…"
                        else -> ""
                    }
                    Text(
                        "${DateUtils.getRelativeTimeSpanString(m.date)} $status",
                        color = colors.textSecondary, fontSize = 11.sp,
                    )
                }
            }
        }
        if (canSend) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Input(text, "SMS", Modifier.weight(1f)) { text = it }
                IconBtn(Icons.AutoMirrored.Filled.Send, "Send", colors.accent) {
                    if (text.isNotBlank()) {
                        if (SmsRepo.send(context, number, text)) text = "" else context.toast("Couldn't send")
                    }
                }
            }
        } else {
            Chips(listOf("Use another SMS app", "Allow SMS"), "") {
                if (it == "Allow SMS") {
                    Nav.go(Route.Setup)
                } else {
                    val send = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                    val chooser = Intent.createChooser(send, "Send with").putExtra(
                        Intent.EXTRA_EXCLUDE_COMPONENTS,
                        arrayOf(ComponentName(context, MainActivity::class.java)),
                    )
                    runCatching { context.startActivity(chooser) }
                }
            }
        }
    }
}