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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thirddial.app.core.components.pressable
import com.thirddial.app.core.theme.LocalDialColors

@Composable
fun DialKey(
    digit: String,
    letters: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = LocalDialColors.current
    Column(
        modifier = Modifier
            .pressable(onClick, onLongClick)
            .size(80.dp)
            .shadow(2.dp, CircleShape)
            .background(
                Brush.verticalGradient(listOf(colors.keyTop, colors.keyBottom)),
                CircleShape,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = digit,
            color = colors.textPrimary,
            fontSize = if (digit == "*") 38.sp else 32.sp,
            lineHeight = 36.sp,
        )
        if (letters.isNotEmpty()) {
            Text(
                text = letters,
                color = colors.textSecondary,
                fontSize = 11.sp,
                lineHeight = 12.sp,
                letterSpacing = 1.5.sp,
            )
        }
    }
}