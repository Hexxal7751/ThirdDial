package com.thirddial.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.thirddial.app.R
import com.thirddial.app.data.Prefs

val CallGreen = Color(0xFF13A862)
val EndRed = Color(0xFFD93E36)
val MessageBlue = Color(0xFF2FA4F2)
val AcceptGreen = Color(0xFF198754)
val DeclineRed = Color(0xFFDC3545)
val SicnorpAmber = Color(0xFFF59E0B)
val OnSicnorp = Color(0xFF1A0E00)
val AcIndigo = Color(0xFF4F46E5)
val ClineTeal = Color(0xFF0F766E)

@OptIn(ExperimentalTextApi::class)
private fun face(id: Int, weight: Int) = Font(
    id, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Headline = FontFamily(face(R.font.mona_sans, 400), face(R.font.mona_sans, 600), face(R.font.mona_sans, 700))
val Body = FontFamily(
    face(R.font.commissioner, 400), face(R.font.commissioner, 500),
    face(R.font.commissioner, 600), face(R.font.commissioner, 700),
)

private val type = Typography().run {
    copy(
        bodyLarge = TextStyle(fontFamily = Body, fontSize = 16.sp),
        bodyMedium = bodyMedium.copy(fontFamily = Body),
        titleMedium = titleMedium.copy(fontFamily = Body),
        labelLarge = labelLarge.copy(fontFamily = Body),
        labelSmall = labelSmall.copy(fontFamily = Body),
        headlineSmall = headlineSmall.copy(fontFamily = Headline),
    )
}

@Immutable
data class DialColors(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val keyTop: Color,
    val keyBottom: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val card: Color,
    val highest: Color,
    val outline: Color,
    val accent: Color = CallGreen,
    val callStart: Color = CallGreen,
    val callEnd: Color = CallGreen,
)

private val Light = DialColors(
    backgroundTop = Color(0xFFF0EDEF), backgroundBottom = Color(0xFFF0EDEF),
    keyTop = Color(0xFFFFFFFF), keyBottom = Color(0xFFF6F3F5),
    textPrimary = Color(0xFF1B1B1D), textSecondary = Color(0xFF5E6660),
    card = Color(0xFFFFFFFF), highest = Color(0xFFE5E1E4), outline = Color(0xFFDCD9DB),
)

private val Dark = DialColors(
    backgroundTop = Color(0xFF0E0E10), backgroundBottom = Color(0xFF0E0E10),
    keyTop = Color(0xFF2A2A2C), keyBottom = Color(0xFF201F21),
    textPrimary = Color(0xFFF3F0F2), textSecondary = Color(0xFFADAAAD),
    card = Color(0xFF1B1B1D), highest = Color(0xFF353437), outline = Color(0xFF303032),
)

private val darkAccents = listOf(Color(0xFF61DE86), Color(0xFFADC6FF), Color(0xFFB9A6FF), Color(0xFFFFB95F))
private val lightAccents = listOf(Color(0xFF006D34), Color(0xFF0058BE), Color(0xFF5B3CC4), Color(0xFF855300))

val LocalDialColors = staticCompositionLocalOf { Dark }

@Composable
fun isDark(): Boolean = when (Prefs.str("theme", "System")) {
    "Light" -> false
    "Dark" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun ThirdDialTheme(forceDark: Boolean = false, content: @Composable () -> Unit) {
    val dark = forceDark || isDark()
    val base = if (dark) Dark else Light
    val pick = Prefs.int("accent", 0).coerceIn(0, 3)
    val accent = if (dark) darkAccents[pick] else lightAccents[pick]
    val tint = Prefs.int("gradient", 60) / 100f
    val colors = base.copy(
        accent = accent,
        backgroundTop = lerp(base.backgroundBottom, accent, tint * 0.08f),
        card = if (Prefs.bool("glass")) base.card.copy(alpha = 0.92f) else base.card,
    )
    val scheme = if (dark) {
        darkColorScheme(
            primary = accent, surface = base.card, surfaceContainer = base.keyBottom,
            surfaceContainerHigh = base.keyTop, onSurface = base.textPrimary,
        )
    } else {
        lightColorScheme(
            primary = accent, surface = base.card, surfaceContainer = base.keyBottom,
            surfaceContainerHigh = base.keyTop, onSurface = base.textPrimary,
        )
    }
    val density = LocalDensity.current
    val scale = density.fontScale * Prefs.int("textScale", 100) / 100f
    MaterialTheme(colorScheme = scheme, typography = type) {
        CompositionLocalProvider(
            LocalDialColors provides colors,
            LocalContentColor provides colors.textPrimary,
            LocalDensity provides Density(density.density, scale),
            content = content,
        )
    }
}