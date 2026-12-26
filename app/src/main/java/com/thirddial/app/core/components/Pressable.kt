package com.thirddial.app.core.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import com.thirddial.app.data.Prefs

/** Squishes on press, bounces back, and optionally flashes a highlight. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    highlight: Color = Color.Transparent,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = Prefs.int("motion", 100) / 100f
    val scale by animateFloatAsState(
        if (pressed) 1f - 0.14f * motion else 1f,
        spring(dampingRatio = 0.42f, stiffness = 900f), label = "press",
    )
    val glow by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 0 else 260), label = "glow")
    val view = LocalView.current
    val haptics = Prefs.bool("haptics")
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .drawBehind {
            if (glow > 0f && highlight != Color.Transparent) {
                drawRoundRect(highlight, alpha = glow, cornerRadius = CornerRadius(size.minDimension / 2))
            }
        }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            onLongClick = onLongClick,
            onClick = {
                if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            },
        )
}