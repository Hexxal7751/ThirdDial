package com.thirddial.app.features.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.Contacts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.Route
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.*
import com.thirddial.app.data.*
import com.thirddial.app.telecom.Phone
import com.thirddial.app.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun frequentIds(c: Context): List<Long> {
    val ids = ContactsRepo.all(c).flatMap { p -> p.numbers.map { numberKey(it) to p.id } }.toMap()
    return CallHistory.load(c).mapNotNull { ids[numberKey(it.number)] }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).map { it.key }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, Modifier.padding(start = 18.dp, top = 14.dp, bottom = 6.dp),
        color = LocalDialColors.current.textSecondary, fontSize = 13.sp,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactsScreen() {
    val colors = LocalDialColors.current
    var searching by remember { mutableStateOf(Nav.search) }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf("All") }
    var menu by remember { mutableStateOf(false) }
    val pick = Nav.pick
    val contacts = load(emptyList<Contact>()) { ContactsRepo.all(it) }
    val groups = load(emptyMap<String, Set<Long>>()) { ContactsRepo.groups(it) }
    val starred = load(emptySet<Long>()) { c ->
        c.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID), "${Contacts.STARRED}=1") { it.getLong(0) }.toSet()
    }
    val frequentList = load(emptyList<Long>()) { frequentIds(it) }
    LaunchedEffect(Unit) { Nav.search = false }
    DisposableEffect(Unit) { onDispose { Nav.pick = null } }
    BackHandler(pick != null) { Nav.pick = null }

    val favourites = contacts.filter { it.id in starred }
    val frequent = frequentList.mapNotNull { id -> contacts.firstOrNull { it.id == id } }
    val flat = remember(contacts, groups, group, query) {
        contacts.filter { contact ->
            (group == "All" || contact.id in groups[group].orEmpty()) &&
                (contact.name.contains(query, true) ||
                    contact.numbers.any { query in it.filterNot(Char::isWhitespace) })
        }.groupBy { p -> p.name.first().uppercaseChar().let { if (it.isLetter()) it else '#' } }
            .flatMap { (letter, people) -> listOf<Any>(letter) + people }
    }
    fun openContact(id: Long) {
        if (pick != null) {
            Nav.pick = null
            Nav.go(Route.Edit(id, pick))
        } else {
            Nav.go(Route.Person(id))
        }
    }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val headerPx = with(LocalDensity.current) { 56.dp.roundToPx() }

    Page {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = state, contentPadding = PaddingValues(end = 16.dp, bottom = NavSpace + 16.dp)) {
                item { BigTitle("Contacts", state) }
                stickyHeader {
                    Column(Modifier.fillMaxWidth().background(colors.backgroundBottom)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconBtn(Icons.Filled.Add, "Add contact") { Nav.go(Route.Edit()) }
                            IconBtn(Icons.Filled.Search, "Search") { searching = !searching; query = "" }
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
                        if (searching) Input(query, "Search names or numbers") { query = it }
                    }
                }
                if (pick != null) item { Glass { Text("Tap a contact to add $pick") } }
                if (query.isEmpty() && favourites.isNotEmpty()) {
                    item { SectionLabel("★ Favourites") }
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(favourites) { p -> Favourite(p) { openContact(p.id) } }
                        }
                    }
                }
                if (query.isEmpty() && frequent.isNotEmpty()) {
                    item { SectionLabel("Frequently contacted") }
                    itemsIndexed(frequent) { i, p ->
                        ContactRow(p, i == 0, i == frequent.lastIndex) { openContact(p.id) }
                    }
                }
                if (groups.isNotEmpty()) item { Chips(listOf("All") + groups.keys, group) { group = it } }
                if (flat.isEmpty()) item { Empty("No contacts to show. Check contacts access in Setup.") }
                itemsIndexed(flat, key = { _, it -> if (it is Contact) it.id else "letter$it" }) { i, entry ->
                    if (entry is Contact) {
                        ContactRow(entry, flat.getOrNull(i - 1) !is Contact, flat.getOrNull(i + 1) !is Contact) {
                            openContact(entry.id)
                        }
                    } else {
                        SectionLabel("$entry")
                    }
                }
            }
            FastScroller(flat.filterIsInstance<Char>()) { letter ->
                val index = state.layoutInfo.totalItemsCount - flat.size + flat.indexOf(letter)
                scope.launch { state.scrollToItem(index, -headerPx) }
            }
            ToTop(state)
        }
    }
}

@Composable
private fun Favourite(person: Contact, onClick: () -> Unit) {
    Column(
        Modifier.pressable(onClick).size(112.dp, 144.dp).clip(RoundedCornerShape(24.dp))
            .background(pastel(person.name)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)) {
            Avatar(person.name, person.photo, 64.dp)
        }
        Text(
            person.name, Modifier.padding(top = 8.dp), color = Color(0xFF14141A),
            fontSize = 13.sp, maxLines = 2, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ContactRow(person: Contact, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    val number = person.numbers.firstOrNull()
    SwipeRow(
        onRight = { number?.let { Phone.call(context, it) } },
        onLeft = { number?.let { Nav.go(Route.Chat(it)) } },
    ) {
        Column(Modifier.fillMaxWidth().clip(cardShape(first, last)).background(colors.card)) {
            PersonRow(person.name, "", person.photo, modifier = Modifier.padding(horizontal = 16.dp), onClick = onClick)
            if (!last) {
                Box(Modifier.fillMaxWidth().padding(start = 70.dp, end = 18.dp).height(1.dp).background(colors.outline))
            }
        }
    }
}

@Composable
fun PersonScreen(id: Long) {
    val context = LocalContext.current
    val colors = LocalDialColors.current
    var confirm by remember { mutableStateOf(false) }
    var star by remember { mutableStateOf<Boolean?>(null) }
    val data = load<ContactData?>(null, id) { ContactsRepo.detail(it, id) }
    val stored = load(false, id) { c ->
        c.query(Contacts.CONTENT_URI, arrayOf(Contacts.STARRED), "${Contacts._ID}=?", arrayOf("$id")) {
            it.getInt(0) == 1
        }.firstOrNull() == true
    }
    val on = star ?: stored
    if (data == null) {
        Page("Contact") {}
        return
    }
    Page("Contact", actions = {
        IconBtn(Icons.Filled.Star, "Favourite", if (on) SicnorpAmber else colors.textSecondary) {
            val values = ContentValues().apply { put(Contacts.STARRED, if (on) 0 else 1) }
            runCatching {
                context.contentResolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), values, null, null)
            }.onSuccess { star = !on }
        }
        IconBtn(Icons.Filled.Edit, "Edit") { Nav.go(Route.Edit(id)) }
        IconBtn(Icons.Filled.Delete, "Delete") { confirm = true }
    }) {
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Drop(0) { Avatar(data.name.value, data.photo, 120.dp) }
            Text(data.name.value, fontSize = 28.sp, textAlign = TextAlign.Center)
            if (data.org.value.isNotEmpty()) Text(data.org.value, color = colors.textSecondary)
            data.phones.forEach { phone ->
                Glass(Modifier.padding(top = 10.dp)) {
                    Text(phone.value, fontSize = 20.sp)
                    val blocked = Blocked.isBlocked(context, phone.value)
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundButton("Call", CallGreen, Icons.Filled.Call, 52.dp) { Phone.call(context, phone.value) }
                        RoundButton("Message", MessageBlue, Glyphs.chat, 52.dp) { Nav.go(Route.Chat(phone.value)) }
                        RoundButton(
                            if (blocked) "Unblock" else "Block", if (blocked) EndRed else colors.highest,
                            Glyphs.block, 52.dp, tint = if (blocked) Color.White else colors.textPrimary,
                        ) {
                            if (blocked) Blocked.remove(context, phone.value)
                            else Blocked.add(context, phone.value, data.name.value)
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
private fun FieldRow(
    icon: ImageVector,
    label: String,
    value: String,
    type: KeyboardType = KeyboardType.Text,
    onRemove: (() -> Unit)? = null,
    onChange: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = LocalDialColors.current.textSecondary)
        TextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            placeholder = { Text(label) },
            keyboardOptions = KeyboardOptions(keyboardType = type),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
        )
        if (onRemove != null) IconBtn(Icons.Filled.Clear, "Remove", EndRed, onRemove)
    }
}

@Composable
private fun AddRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(onClick).padding(vertical = 14.dp)) {
        Icon(Icons.Filled.Add, null, Modifier.size(22.dp), tint = CallGreen)
        Text(label, Modifier.padding(start = 26.dp))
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
            val phones = data?.phones.orEmpty()
            form = data?.copy(
                phones = if (prefill.isNotBlank()) phones + Entry(null, prefill)
                else phones.ifEmpty { listOf(Entry(null, "")) }
            )
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = ContactsRepo.photoBytes(context, uri)
    }
    val save: () -> Unit = {
        val f = form
        if (f != null) {
            if (f.name.value.isBlank() && f.phones.all { it.value.isBlank() }) context.toast("Add a name or number")
            else if (ContactsRepo.save(context, original, f, photo)) Nav.back()
            else context.toast("Couldn't save. Check contacts access.")
        }
    }

    Page {
        val f = form ?: return@Page
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Drop(0) { Avatar(f.name.value.ifBlank { "+" }, f.photo, 110.dp) }
            Chips(listOf(if (photo == null) "Picture" else "Picture selected ✓"), "") {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            Glass {
                FieldRow(Icons.Filled.Person, "Name", f.name.value) { form = f.copy(name = f.name.copy(value = it)) }
                f.phones.forEachIndexed { i, phone ->
                    FieldRow(
                        Icons.Filled.Phone, "Phone", phone.value, KeyboardType.Phone,
                        onRemove = if (f.phones.size > 1) {
                            { form = f.copy(phones = f.phones.filterIndexed { j, _ -> j != i }) }
                        } else null,
                    ) { v -> form = f.copy(phones = f.phones.mapIndexed { j, e -> if (i == j) e.copy(value = v) else e }) }
                }
                AddRow("Add phone number") { form = f.copy(phones = f.phones + Entry(null, "")) }
                FieldRow(Glyphs.work, "Work info", f.org.value) { form = f.copy(org = f.org.copy(value = it)) }
            }
            Glass {
                f.emails.forEachIndexed { i, email ->
                    FieldRow(
                        Icons.Filled.Email, "Email", email.value, KeyboardType.Email,
                        onRemove = { form = f.copy(emails = f.emails.filterIndexed { j, _ -> j != i }) },
                    ) { v -> form = f.copy(emails = f.emails.mapIndexed { j, e -> if (i == j) e.copy(value = v) else e }) }
                }
                AddRow("Add email") { form = f.copy(emails = f.emails + Entry(null, "")) }
            }
            Glass {
                FieldRow(Icons.Filled.Create, "Notes", f.note.value) { form = f.copy(note = f.note.copy(value = it)) }
            }
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally).padding(10.dp).background(colors.keyTop, CircleShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Cancel", Modifier.pressable({ Nav.back() }).padding(horizontal = 32.dp, vertical = 14.dp), fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(1.dp, 20.dp).background(colors.textSecondary))
            Text("Save", Modifier.pressable(save).padding(horizontal = 32.dp, vertical = 14.dp), fontWeight = FontWeight.SemiBold)
        }
    }
}