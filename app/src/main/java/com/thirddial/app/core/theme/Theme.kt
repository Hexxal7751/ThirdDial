package com.thirddial.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DialColors(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val keyTop: Color,
    val keyBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val callStart: Color,
    val callEnd: Color,
)

private val Light = DialColors(
    backgroundTop = Color(0xFFFFFFFF),
    backgroundBottom = Color(0xFFEFF5F3),
    keyTop = Color(0xFFFFFFFF),
    keyBottom = Color(0xFFF3F5F6),
    textPrimary = Color(0xFF111315),
    textSecondary = Color(0xFF70767C),
    callStart = Color(0xFF3FCB6B),
    callEnd = Color(0xFF17A64A),
)

private val Dark = DialColors(
    backgroundTop = Color(0xFF1A1D20),
    backgroundBottom = Color(0xFF101214),
    keyTop = Color(0xFF282C31),
    keyBottom = Color(0xFF1F2226),
    textPrimary = Color(0xFFF4F6F7),
    textSecondary = Color(0xFF969CA4),
    callStart = Color(0xFF38C465),
    callEnd = Color(0xFF159643),
)

val LocalDialColors = staticCompositionLocalOf { Light }

@Composable
fun ThirdDialTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (dark) Dark else Light
    val scheme = if (dark) {
        darkColorScheme(primary = colors.callStart, background = colors.backgroundBottom)
    } else {
        lightColorScheme(primary = colors.callEnd, background = colors.backgroundBottom)
    }
    CompositionLocalProvider(LocalDialColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}