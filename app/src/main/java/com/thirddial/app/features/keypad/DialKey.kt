package com.thirddial.app.features.keypad

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.pressable
import com.thirddial.app.core.theme.LocalDialColors

@Composable
fun DialKey(
    digit: String,
    letters: String,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = LocalDialColors.current
    val scale = if (digit == "*") 0.48f else 0.4f
    Column(
        modifier = Modifier
            .pressable(onClick, onLongClick)
            .size(size)
            .shadow(2.dp, CircleShape)
            .background(Brush.verticalGradient(listOf(colors.keyTop, colors.keyBottom)), CircleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            digit, color = colors.textPrimary,
            fontSize = (size.value * scale).sp, lineHeight = (size.value * 0.45f).sp,
        )
        if (letters.isNotEmpty()) {
            Text(letters, color = colors.textSecondary, fontSize = 10.sp, lineHeight = 11.sp, letterSpacing = 1.5.sp)
        }
    }
}