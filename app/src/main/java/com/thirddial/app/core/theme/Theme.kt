package com.thirddial.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.thirddial.app.data.Prefs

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
    val accent: Color = Color(0xFF17A64A),
    val card: Color = Color.White,
)

private val Light = DialColors(
    Color(0xFFFFFFFF), Color(0xFFF1F4F5), Color(0xFFFFFFFF), Color(0xFFF3F5F6),
    Color(0xFF111315), Color(0xFF70767C), Color(0xFF3FCB6B), Color(0xFF17A64A),
)

private val Dark = DialColors(
    Color(0xFF1A1D20), Color(0xFF101214), Color(0xFF282C31), Color(0xFF1F2226),
    Color(0xFFF4F6F7), Color(0xFF969CA4), Color(0xFF38C465), Color(0xFF159643),
)

val accents = listOf(Color(0xFF17A64A), Color(0xFF3478F6), Color(0xFF7B5CFF), Color(0xFFD9772F))

val LocalDialColors = staticCompositionLocalOf { Light }

@Composable
fun isDark(): Boolean = when (Prefs.str("theme", "System")) {
    "Light" -> false
    "Dark" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun ThirdDialTheme(content: @Composable () -> Unit) {
    val dark = isDark()
    val base = if (dark) Dark else Light
    val accent = accents[Prefs.int("accent", 0).coerceIn(accents.indices)]
    val tint = Prefs.int("gradient", 60) / 100f
    val colors = base.copy(
        accent = accent,
        backgroundBottom = lerp(base.backgroundBottom, accent, tint * 0.14f),
        card = base.keyTop.copy(alpha = if (Prefs.bool("glass")) 0.72f else 1f),
    )
    val scheme = if (dark) {
        darkColorScheme(primary = accent, surface = base.keyTop, surfaceContainerHigh = base.keyTop)
    } else {
        lightColorScheme(primary = accent, surface = base.keyTop, surfaceContainerHigh = base.keyTop)
    }
    val density = LocalDensity.current
    val scale = density.fontScale * Prefs.int("textScale", 100) / 100f
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalDialColors provides colors,
            LocalContentColor provides colors.textPrimary,
            LocalDensity provides Density(density.density, scale),
            content = content,
        )
    }
}