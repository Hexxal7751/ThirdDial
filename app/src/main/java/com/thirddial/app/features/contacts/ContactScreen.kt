package com.thirddial.app.features.contacts

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
fun ContactsScreen() {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var query by rememberSaveable { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    val contacts = load(emptyList<Contact>()) { ContactsRepo.all(it) }
    val groups = load(emptyMap<String, Set<Long>>()) { ContactsRepo.groups(it) }
    val shown = contacts.filter { contact ->
        (group == "All" || contact.id in groups[group].orEmpty()) &&
            (contact.name.contains(query, true) ||
                contact.numbers.any { query in it.filterNot(Char::isWhitespace) })
    }

    Page("Contacts", actions = { IconBtn(Icons.Filled.Add, "Add contact") { Nav.go(Route.Edit()) } }) {
        Input(query, "Search names or numbers") { query = it }
        if (groups.isNotEmpty()) Chips(listOf("All") + groups.keys, group) { group = it }
        if (shown.isEmpty()) Empty("No contacts to show. Check contacts access in Setup.")
        LazyColumn {
            shown.groupBy { it.name.first().uppercaseChar() }.forEach { (letter, people) ->
                item { Text("$letter", Modifier.padding(start = 8.dp, top = 10.dp), color = colors.textSecondary) }
                items(people) { p ->
                    PersonRow(p.name, p.numbers.firstOrNull().orEmpty(), p.photo, onClick = { Nav.go(Route.Person(p.id)) }) {
                        p.numbers.firstOrNull()?.let { n ->
                            IconBtn(Glyphs.message, "Message") { Nav.go(Route.Chat(n)) }
                            IconBtn(Icons.Filled.Call, "Call", colors.callEnd) { Phone.call(context, n) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PersonScreen(id: Long) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val data = load<ContactData?>(null, id) { ContactsRepo.detail(it, id) }
    if (data == null) {
        Page("Contact", onBack = { Nav.back() }) {}
        return
    }
    Page("Contact", onBack = { Nav.back() }, actions = {
        IconBtn(Icons.Filled.Edit, "Edit") { Nav.go(Route.Edit(id)) }
        IconBtn(Icons.Filled.Delete, "Delete") { confirm = true }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(data.name.value, data.photo, 110.dp)
            Text(data.name.value, fontSize = 26.sp)
            if (data.org.value.isNotEmpty()) Text(data.org.value)
            data.phones.forEach { phone ->
                Glass(Modifier.padding(top = 10.dp)) {
                    Text(phone.value, fontSize = 18.sp)
                    val block = if (Blocked.isBlocked(context, phone.value)) "Unblock" else "Block"
                    Chips(listOf("Call", "Message", block), "") {
                        when (it) {
                            "Call" -> Phone.call(context, phone.value)
                            "Message" -> Nav.go(Route.Chat(phone.value))
                            "Block" -> Blocked.add(context, phone.value, data.name.value)
                            else -> Blocked.remove(context, phone.value)
                        }
                    }
                }
            }
            data.emails.forEach { email ->
                Glass(Modifier.padding(top = 10.dp), onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${email.value}")))
                    }
                }) { Text(email.value) }
            }
            if (data.note.value.isNotEmpty()) Glass(Modifier.padding(top = 10.dp)) { Text(data.note.value) }
        }
    }
    if (confirm) {
        Confirm("Delete contact?", "This removes ${data.name.value} from your contacts.", { confirm = false }) {
            if (ContactsRepo.delete(context, id, data.lookup)) Nav.back() else context.toast("Couldn't delete")
        }
    }
}

@Composable
fun EditScreen(id: Long, prefill: String) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var original by remember { mutableStateOf<ContactData?>(null) }
    var form by remember {
        mutableStateOf(if (id == 0L) ContactData(phones = listOf(Entry(null, prefill))) else null)
    }
    var photo by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(id) {
        if (id != 0L) {
            val data = withContext(Dispatchers.IO) { ContactsRepo.detail(context, id) }
            original = data
            form = data?.copy(phones = data.phones.ifEmpty { listOf(Entry(null, "")) })
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = ContactsRepo.photoBytes(context, uri)
    }

    Page(if (id == 0L) "New contact" else "Edit contact", onBack = { Nav.back() }) {
        val f = form ?: return@Page
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Chips(listOf(if (photo == null) "Choose photo" else "Photo selected ✓"), "") {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Input(f.name.value, "Name") { form = f.copy(name = f.name.copy(value = it)) }
            f.phones.forEachIndexed { i, phone ->
                Input(phone.value, "Phone", type = KeyboardType.Phone) { v ->
                    form = f.copy(phones = f.phones.mapIndexed { j, e -> if (i == j) e.copy(value = v) else e })
                }
            }
            f.emails.forEachIndexed { i, email ->
                Input(email.value, "Email", type = KeyboardType.Email) { v ->
                    form = f.copy(emails = f.emails.mapIndexed { j, e -> if (i == j) e.copy(value = v) else e })
                }
            }
            Chips(listOf("+ Phone", "+ Email"), "") {
                form = if (it == "+ Phone") f.copy(phones = f.phones + Entry(null, ""))
                else f.copy(emails = f.emails + Entry(null, ""))
            }
            Input(f.org.value, "Company") { form = f.copy(org = f.org.copy(value = it)) }
            Input(f.note.value, "Notes") { form = f.copy(note = f.note.copy(value = it)) }
            RoundButton("Save", colors.callEnd, Icons.Filled.Check) {
                if (f.name.value.isBlank() && f.phones.all { it.value.isBlank() }) {
                    context.toast("Add a name or number")
                } else if (ContactsRepo.save(context, original, f, photo)) {
                    Nav.back()
                } else {
                    context.toast("Couldn't save. Check contacts access.")
                }
            }
        }
    }
}