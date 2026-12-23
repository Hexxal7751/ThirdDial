package com.thirddial.app.features.keypad

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.R
import com.thirddial.app.core.components.pressable
import com.thirddial.app.core.theme.LocalDialColors
import java.util.Locale

private val keys = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)
private const val MAX_LENGTH = 40

@Composable
fun KeypadScreen() {
    val colors = LocalDialColors.current
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf("") }

    fun append(value: String) {
        if (number.length < MAX_LENGTH) number += value
    }

    val shown = remember(number) {
        PhoneNumberUtils.formatNumber(number, Locale.getDefault().country) ?: number
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(colors.backgroundTop, colors.backgroundBottom)
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            ToolbarIcon(Icons.Filled.Search, "Search") {
                context.toast("Search arrives in Milestone 2")
            }
            ToolbarIcon(Icons.Filled.MoreVert, "More options") {
                context.toast("Menu arrives in Milestone 2")
            }
        }

        Box(
            Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = shown,
                color = colors.textPrimary,
                fontSize = when {
                    number.length > 18 -> 26.sp
                    number.length > 12 -> 32.sp
                    else -> 40.sp
                },
                lineHeight = 48.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.StartEllipsis,
            )
        }

        keys.chunked(3).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                row.forEach { (digit, letters) ->
                    DialKey(
                        digit = digit,
                        letters = letters,
                        onClick = { append(digit) },
                        onLongClick = if (digit == "0") ({ append("+") }) else null,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            CallButton { dial(context, number) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (number.isNotEmpty()) {
                    Icon(
                        painter = painterResource(R.drawable.ic_backspace),
                        contentDescription = "Delete",
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .pressable(
                                onClick = { number = number.dropLast(1) },
                                onLongClick = { number = "" },
                            )
                            .padding(12.dp)
                            .size(28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = LocalDialColors.current.textPrimary,
        modifier = Modifier.pressable(onClick).padding(12.dp).size(24.dp),
    )
}

@Composable
private fun CallButton(onClick: () -> Unit) {
    val colors = LocalDialColors.current
    Box(
        Modifier
            .pressable(onClick)
            .size(76.dp)
            .shadow(8.dp, CircleShape, spotColor = colors.callEnd)
            .background(
                Brush.linearGradient(listOf(colors.callStart, colors.callEnd)),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Call, "Call", Modifier.size(34.dp), tint = Color.White)
    }
}

/** Milestone 1: hands the number to the phone's current dialer. */
private fun dial(context: Context, number: String) {
    if (number.isEmpty()) {
        context.toast("Enter a number first")
        return
    }
    val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
    runCatching { context.startActivity(intent) }
        .onFailure { context.toast("No phone app found") }
}

private fun Context.toast(message: String) =
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()