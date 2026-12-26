package com.thirddial.app.features.keypad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.Glyphs
import com.thirddial.app.core.components.pressable
import com.thirddial.app.core.theme.Headline
import com.thirddial.app.core.theme.LocalDialColors

@Composable
fun DialKey(
    digit: String,
    letters: String,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = LocalDialColors.current
    Column(
        modifier.pressable(onClick, onLongClick, colors.textPrimary.copy(alpha = 0.10f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            digit, color = colors.textPrimary, fontFamily = Headline,
            fontSize = if (digit == "*") 46.sp else 36.sp, lineHeight = 40.sp,
        )
        if (digit == "1") Icon(Glyphs.voicemail, null, Modifier.size(14.dp), tint = colors.textSecondary)
        else Text(letters, color = colors.textSecondary, fontSize = 12.sp, lineHeight = 14.sp)
    }
}