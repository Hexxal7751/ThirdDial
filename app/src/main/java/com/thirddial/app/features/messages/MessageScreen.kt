package com.thirddial.app.features.messages

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.thirddial.app.Nav
import com.thirddial.app.core.components.Chips
import com.thirddial.app.core.components.Empty
import com.thirddial.app.core.components.Page
import com.thirddial.app.toast

@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    Page("Messages", onBack = { Nav.back() }) {
        Empty("Third Dial doesn't read your SMS. Your messaging app handles that.")
        Chips(listOf("Open messaging app"), "") {
            val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure { context.toast("No SMS app found") }
        }
    }
}

@Composable
fun ChatScreen(number: String) {
    val context = LocalContext.current
    LaunchedEffect(number) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
        runCatching { context.startActivity(intent) }.onFailure { context.toast("No SMS app found") }
        Nav.back()
    }
}