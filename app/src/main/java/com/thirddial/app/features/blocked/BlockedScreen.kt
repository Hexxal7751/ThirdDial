package com.thirddial.app.features.blocked

import android.text.format.DateUtils
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.thirddial.app.Nav
import com.thirddial.app.core.components.*
import com.thirddial.app.core.theme.LocalDialColors
import com.thirddial.app.data.Blocked
import com.thirddial.app.data.BlockedEntry
import com.thirddial.app.data.numberKey

@Composable
fun BlockedScreen() {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<BlockedEntry?>(null) }
    var rev by remember { mutableIntStateOf(0) }
    val list = load(emptyList<BlockedEntry>(), rev) { Blocked.all(it) }
    val shown = list.filter { query.isBlank() || query in it.number || it.label.contains(query, true) }

    Page("Blocked numbers", onBack = { Nav.back() }) {
        Text(
            "Blocking rejects the call before it rings. Cline never blocks.",
            color = LocalDialColors.current.textSecondary, fontSize = 13.sp,
        )
        Glass {
            Input(number, "Number to block", type = KeyboardType.Phone) { number = it }
            Input(label, "Name or note (optional)") { label = it }
            Chips(listOf(if (editing == null) "Block" else "Save changes", "Cancel"), "") {
                if (it != "Cancel" && number.isNotBlank()) {
                    val old = editing
                    if (old != null && numberKey(old.number) != numberKey(number)) Blocked.remove(context, old.number)
                    Blocked.add(context, number, label)
                    rev++
                }
                editing = null
                number = ""
                label = ""
            }
        }
        Input(query, "Search blocked") { query = it }
        if (shown.isEmpty()) Empty("Nobody is blocked.")
        LazyColumn {
            items(shown) { e ->
                val since = if (e.since > 0) "blocked ${DateUtils.getRelativeTimeSpanString(e.since)}"
                else "blocked outside Third Dial"
                PersonRow(
                    e.label.ifEmpty { e.number }, "${e.number} • $since", null,
                    onClick = { editing = e; number = e.number; label = e.label },
                ) {
                    IconBtn(Icons.Filled.Close, "Unblock") {
                        Blocked.remove(context, e.number)
                        rev++
                    }
                }
            }
        }
    }
}